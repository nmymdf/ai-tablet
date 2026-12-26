package app.xiaobao

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import java.io.File
import kotlin.math.sqrt

/** Keeps running with the screen off, waits for the name, then carries the conversation. */
class EarService : Service() {
    companion object {
        const val TALK = "talk"; const val STOP = "stop"; const val MIC = "mic"; const val RELOAD = "reload"; const val TEST = "test"; const val HUSH = "hush"; const val TEACH = "teach"
        fun send(c: Context, cmd: String) { c.startService(Intent(c, EarService::class.java).setAction(cmd)) }
        const val QUIET_END = 20_000L
        const val QUIET_DARK = 30_000L     // with the screen off nobody sees that it is about to leave       // nobody speaks for this long: the conversation ends
        const val QUIET_TV = 5_000L
        const val MAX_WAIT_REPLY = 20_000L
        @Volatile var testWav: String? = null   // emulator test only
    }

    private lateinit var prefs: Prefs
    private lateinit var player: Player
    private val echo = Echo()
    private var cpu: PowerManager.WakeLock? = null
    private var bright: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    @Volatile private var run = false
    @Volatile private var want: String? = null
    @Volatile private var live: Live? = null
    @Volatile private var failText: String? = null
    private var loop: Thread? = null
    private var power: Power? = null
    private var timerAt = 0L
    private fun now0() = System.currentTimeMillis()

    override fun onBind(i: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        player = Player(echo); Names.load(this)
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xiaobao:ear").also { it.acquire() }
        bright = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE, "xiaobao:screen").also { it.setReferenceCounted(false) }
        wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "xiaobao").also { it.acquire() }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
        startForeground(1, Notification.Builder(this).setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("小寶").setContentText("喊「Hi 小寶」，我就來").setContentIntent(open).build())
        power = Power(this, player) { bright?.acquire(20_000L); startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
        Core.onDark = { off ->
            Core.dark = off; Core.log(if (off) "螢幕關閉，只用聲音" else "螢幕打開"); Core.changed()
            if (off) { try { if (bright?.isHeld == true) bright?.release() } catch (e: Throwable) {} }
            else { bright?.acquire(60_000L)
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
        }
        run = true
        if (!prefs.quit) Yt.get(this).start()
        if (!prefs.quit) Voice.prepare(this)
        loop = Thread({ main() }, "ear").also { it.start() }
        if (BuildConfig.HOOKS) Thread {           // shows in the test log whether the device really stays awake
            while (run) { Core.log("beat up=${SystemClock.uptimeMillis() / 1000} real=${SystemClock.elapsedRealtime() / 1000} cpu=${cpu?.isHeld}"); Thread.sleep(3000) }
        }.start()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (prefs.quit) { stopSelf(); return START_NOT_STICKY }
        when (i?.action) {
            TALK, STOP, RELOAD, TEST, HUSH, TEACH -> want = i.action
            MIC -> { prefs.mic = !prefs.mic; want = MIC }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        run = false; Yt.get(this).stop(); power?.close(); live?.close(); player.close()
        try { cpu?.release() } catch (e: Throwable) {}
        try { if (bright?.isHeld == true) bright?.release() } catch (e: Throwable) {}
        try { wifi?.release() } catch (e: Throwable) {}
        super.onDestroy()
    }

    // ---------------------------------------------------------------- microphone

    private val frame = 1600                      // 100 ms at 16 kHz
    private var rec: AudioRecord? = null
    private var file: ShortArray? = null
    private var filePos = 0
    private var fileNext = 0L

    private fun openMic(): Boolean {
        if (BuildConfig.HOOKS) return true
        if (rec != null) return true
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16000 * 2 * 4))
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        r.startRecording()
        rec = r
        return true
    }

    private var back = -1L                       // test only
    private fun closeMic() {
        try { rec?.stop() } catch (e: Throwable) {}
        try { rec?.release() } catch (e: Throwable) {}
        rec = null
    }

    private fun read(b: ShortArray): Boolean {
        if (BuildConfig.HOOKS) {                  // the emulator has no microphone: play a file into the app instead
            testWav?.let { f -> testWav = null; file = wav(File(f).readBytes()); filePos = 0 }
            val now = SystemClock.elapsedRealtime()
            if (fileNext < now - 2000) fileNext = now
            if (fileNext > now) Thread.sleep(fileNext - now)
            fileNext += 100
            for (i in b.indices) b[i] = file?.getOrNull(filePos++) ?: 0
            // its own voice comes back into the microphone, louder than the person
            val p = player.pos(); if (p < 0 || live == null) back = -1 else { back = if (back < 0 || Math.abs(p - back) > 4000) p else back + b.size; val a = back - b.size - 2400; for (i in b.indices) b[i] = (b[i] + echo.ago(a + i) * 9000 + echo.ago(a + i - 300) * 3000).toInt().coerceIn(-32768, 32767).toShort() }
            return true
        }
        var n = 0
        while (n < b.size) {
            val g = rec?.read(b, n, b.size - n) ?: return false
            if (g <= 0) return false
            n += g
        }
        return true
    }

    private fun wav(b: ByteArray) = ShortArray((b.size - 44) / 2) {
        ((b[44 + it * 2].toInt() and 255) or (b[45 + it * 2].toInt() shl 8)).toShort()
    }

    private fun rms(b: ShortArray): Double { var s = 0.0; for (x in b) s += x.toDouble() * x; return sqrt(s / b.size) }
    private fun floats(b: ShortArray) = FloatArray(b.size) { b[it] / 32768f }
    private fun bytes(b: ShortArray) = ByteArray(b.size * 2) { (b[it / 2].toInt() shr (8 * (it and 1))).toByte() }

    // ---------------------------------------------------------------- main loop

    private fun main() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var ww: WakeWord? = null
        val buf = ShortArray(frame)
        val pre = ArrayDeque<ShortArray>()        // last second, in memory only, so the start of the name is not cut off
        var floor = 100.0
        var open = 0                              // frames left with the detector switched on
        var busyMs = 0L; var span = SystemClock.elapsedRealtime()
        var woke = 0L; var heardAt = 0L; var decide = 0; var loud = 0; var fromTouch = false
        val held = ArrayDeque<ShortArray>()
        var greet = false                         // saying "I'm here": the screen stays green
        var level = 0.0
        // "louder" and "softer" are understood by the tablet itself: what is said waits here for a moment first
        var vol: WakeWord? = null
        val turn = ArrayDeque<ShortArray>(); var voiced = 0; var quiet = 0; var cmd = ""; var through = false
        val tv = Tv.get(this)

        // what is heard while it speaks, without its own voice
        val clean = ShortArray(frame); val barge = Barge(); val said = ArrayDeque<ShortArray>()
        var after = false                         // he has just stopped it: one word was only meant to stop it
        var ears = Names.ears(); var bye = false; var told = 0

        fun give(l: Live, b: ShortArray) {
            val d = vol
            if (d == null) { while (turn.isNotEmpty()) l.audio(bytes(turn.removeFirst())); l.audio(bytes(b)); return }
            val sound = rms(b) > floor * 2 + 40
            if (d.feed(floats(b)) && !player.busy && (d.word == "bye" || (tv.linked && tv.on && (d.word == "loud" || d.word == "soft")) || (after && d.word == "stop"))) cmd = d.word
            if (sound) quiet = 0 else quiet++
            if (through) { l.audio(bytes(b)); if (quiet >= 6) { through = false; cmd = "" }; return }
            if (turn.isEmpty() && !sound && cmd.isEmpty()) { l.audio(bytes(b)); return }
            turn.addLast(b.copyOf()); if (sound) voiced++
            val over = turn.size > 24
            if (!over && quiet < 5) return
            if (!over && cmd == "bye" && voiced in 2..16) { Core.log("平板自己聽懂：退下"); bye = true }
            else if (!over && after && (cmd == "stop" || voiced <= 6)) { Core.log("停下來了，等你說"); heardAt = System.currentTimeMillis() }
            else if (!over && (cmd == "loud" || cmd == "soft") && voiced <= 18) {
                val up = cmd == "loud"
                Core.log("平板自己聽懂：${if (up) "大聲" else "小聲"}一點"); Core.endTurn(); Core.say(true, if (up) "大聲一點" else "小聲一點"); Core.endTurn()
                Thread { try { tv.key(if (up) Tv.LOUD else Tv.SOFT, 3) } catch (e: Throwable) { Core.log("電視：${e.message}") } }.start()
                l.didTv(); heardAt = System.currentTimeMillis()
            } else { turn.forEach { l.audio(bytes(it)) }; through = over }
            turn.clear(); voiced = 0; cmd = ""; after = false
        }

        fun loadModel() {
            ww?.release(); ww = null; Core.kwsReady = false; Core.changed()
            try {
                val t = SystemClock.elapsedRealtime()
                ww = WakeWord(this, prefs.sens); Core.kwsReady = true
                Core.log("認名字的程式準備好了（${SystemClock.elapsedRealtime() - t} 毫秒）")
            } catch (e: Throwable) { Core.log("認名字的程式無法啟動：$e") }
        }

        fun finish(msg: String) {
            live?.close(); live = null; player.hold = false; player.duck(false); player.stop(); bye = false; Thread { tv.unhush() }.start(); Core.doing = ""; Core.endedAt = System.currentTimeMillis(); Thread.sleep(120); held.clear(); pre.clear(); open = 0; ww?.restart()
            Core.st = if (prefs.mic) St.IDLE else St.OFF
            Core.log(msg)
            try { if (bright?.isHeld == true) bright?.release() } catch (e: Throwable) {}
            Core.changed()
        }

        fun wake(touch: Boolean, heard: String = "") {
            Core.en = !touch && heard == "BoBo"
            fromTouch = touch; woke = System.currentTimeMillis(); heardAt = woke; decide = 5; loud = 0; held.clear(); failText = null
            turn.clear(); voiced = 0; quiet = 0; cmd = ""; through = false
            after = false; bye = false; vol?.restart(); said.clear(); barge.reset(); player.hold = true
            Thread { if (touch) tv.look() else tv.hush() }.also { it.isDaemon = true }.start()      // ready before the command comes
            player.warmUp(); Yt.get(this).start()
            Core.note = ""; Core.clearMsgs(); Core.st = St.LISTEN
            Core.log(if (touch) "用手點開始說話" else if (Core.en) "聽到「Hi BoBo」，用英文" else "聽到「小寶小寶」")
            if (!Core.dark) { bright?.acquire(10 * 60_000L)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            if (prefs.key.isBlank()) { Core.note = "還沒有輸入 Gemini 金鑰，請到設定輸入"; finish("沒有金鑰"); return }
            live = Live(this, player) { m -> failText = m }.also { it.start() }
            Core.changed()
        }

        /** Stops talking at once and listens. */
        fun hush(l: Live, why: String) {
            Core.log("聽到叫停（$why），先閉嘴聽你說"); l.hush(); player.duck(false); barge.reset()
            turn.clear(); voiced = 0; quiet = 0; cmd = ""; through = false; after = true
            // what he said while it was still talking belongs to it
            said.forEach { turn.addLast(it); if (rms(it) > floor * 2 + 40) voiced++ }; said.clear()
            if (turn.isEmpty()) { turn.addLast(ShortArray(frame)); after = false }
            heardAt = System.currentTimeMillis() + 8_000; Core.st = St.LISTEN; Core.changed()       // time to think of what to say
        }

        loadModel()
        try { vol = WakeWord(this, "vol") } catch (e: Throwable) { Core.log("大聲小聲指令無法啟動：$e") }
        while (run) {
            try {
                want?.let { w ->
                    want = null
                    when (w) {
                        RELOAD -> loadModel()
                        TEST -> { ww?.let { selfTest(it) }; closeMic() }
                        MIC -> { if (live != null) finish("結束對話"); Core.st = if (prefs.mic) St.IDLE else St.OFF
                                 Core.log(if (prefs.mic) "麥克風打開" else "麥克風關閉"); Core.changed() }
                        HUSH -> live?.let { said.clear(); hush(it, "點螢幕"); after = false; turn.clear() }
                        TEACH -> ears = Names.ears()
                        STOP -> if (live != null) finish("按了停止")
                        TALK -> if (live == null) { if (!prefs.mic) { prefs.mic = true }; wake(true) }
                    }
                }
                if (live == null && Names.word.isEmpty()) power?.check()
                player.awake = Power.plugged && prefs.mic
                if (now0() - timerAt > 2000) { timerAt = now0(); TvTimer.check(this) }
                if (!prefs.mic) { closeMic(); Core.st = St.OFF; Thread.sleep(150); continue }
                if (!openMic()) { Core.note = "麥克風打不開"; Core.log("麥克風打不開，3 秒後再試"); closeMic(); Thread.sleep(3000); continue }
                if (!read(buf)) { Core.log("麥克風中斷，重新打開"); closeMic(); Thread.sleep(300); continue }
                level = rms(buf)

                val l = live
                if (l == null) {
                    echo.skip(frame)
                    if (Core.st != St.IDLE) { Core.st = St.IDLE; Core.changed() }
                    // the room's quiet level: falls fast, rises slowly
                    floor = if (level < floor) floor * 0.8 + level * 0.2 else floor * 0.995 + level * 0.005
                    floor = floor.coerceIn(5.0, 1500.0)
                    if (Names.word.isNotEmpty()) {    // being taught how he says the name
                        if (Names.hear(this, buf, level > floor * 2 + 40)) { ears = Names.ears(); Voice.play(this, player, "ack", false) }
                        continue
                    }
                    val was = open
                    if (level > floor * 1.6 + 15) open = 15 else if (open > 0) open--
                    val d = ww
                    var hit = false
                    val t = SystemClock.elapsedRealtime()
                    if (open > 0 && d != null) {
                        if (was == 0) { while (pre.isNotEmpty()) hit = d.feed(floats(pre.removeFirst())) || hit }
                        hit = d.feed(floats(buf)) || hit
                    } else { pre.addLast(buf.copyOf()); while (pre.size > 10) pre.removeFirst() }
                    var own = ""                          // the way this family says it
                    for ((w, e) in ears) if (e.feed(buf)) own = w
                    val now = SystemClock.elapsedRealtime()
                    busyMs += now - t
                    if (now - span > 10_000) { Core.load = (busyMs * 100 / (now - span)).toInt(); busyMs = 0; span = now; Core.changed() }
                    if (hit && ww?.word == "ok") { if (Power.alert.isNotEmpty() && System.currentTimeMillis() - Power.spokeAt < 60_000) Power.snooze() }
                    else if (hit || own.isNotEmpty()) { if (own.isNotEmpty()) Core.log(if (hit) "兩種方法都聽到了" else "認出你的聲音：$own"); val w = if (hit) ww!!.word else own; ww?.restart(); wake(false, w) }
                    continue
                }

                // ---- in a conversation
                val bad = failText
                if (bad != null) {
                    failText = null; Core.note = bad; finish("對話中止：$bad")
                    Voice.play(this, player, "sorry")
                    continue
                }
                if (l.newVoice.isNotEmpty()) {
                    val v = l.newVoice; l.close(); Core.carry()
                    live = Live(this, player, if (Core.en) "(You have just switched to a new voice. In one short sentence, say the new voice is on and ask if he likes it.)"
                        else "（你剛換成「$v」的聲音。用一句很短的話說換好了，問他喜不喜歡。）") { m -> failText = m }.also { it.start() }
                    heardAt = System.currentTimeMillis() + 5_000
                    continue
                }
                val now = System.currentTimeMillis()
                val speaking = level > maxOf(floor * 3, 250.0)

                if (decide > 0) {                 // did the user go straight on ("小寶小寶，明天會下雨嗎")?
                    held.addLast(buf.copyOf())
                    if (speaking) loud++
                    if (--decide == 0) {
                        if (loud >= 3 && !fromTouch) { while (held.isNotEmpty()) give(l, held.removeFirst()); heardAt = now }
                        else { held.clear(); Voice.play(this, player, "here"); greet = true }
                    }
                    continue
                }
                val talking = player.busy; if (!talking || l.lastModel > woke) greet = false
                val busy = (talking && !greet) || l.working
                echo.clean(buf, clean, player.pos())
                if (l.byeAt > 0 && now - l.byeAt > 700) bye = true
                // while it speaks, silence is sent on; the tablet itself finds out whether somebody wants to say something
                if (busy) {
                    l.audio(ByteArray(frame * 2))
                    said.addLast(clean.copyOf()); while (said.size > 14) said.removeFirst()
                    val b = barge.step(talking && echo.ready(), echo.other, echo.level, floor.toFloat(), echo.settled())
                    if (b == Barge.LOWER) player.duck(true) else if (b == Barge.BACK) player.duck(false)
                    if (talking && ++told % 30 == 0) Core.log("回音：麥克風 ${level.toInt()}，扣掉後 ${rms(clean).toInt()}${if (echo.ready()) "" else "（還在學）"}")
                    val d = vol; val k = if (d != null && d.feed(floats(clean))) d.word else ""
                    if (k == "bye" && !l.saysBye() && (!talking || (echo.ready() && echo.other > 1.4f))) bye = true
                    else if (b == Barge.STOP) { hush(l, "聽到你出聲"); continue }
                    else if ((k == "stop" || (k == "wait" && !Core.en)) && (echo.ready() || !l.saysStop())) { hush(l, k); continue }
                } else {
                    said.clear(); barge.reset()
                    if (level < floor) floor = (floor * 0.8 + level * 0.2).coerceAtLeast(5.0)      // the TV has become quiet
                    give(l, if (!talking) buf else if (echo.locked) clean else ShortArray(frame))
                }
                if (bye) { finish("退下"); Core.note = ""; Voice.play(this, player, "rest"); continue }
                val s = if (busy && !greet) St.SPEAK else St.LISTEN
                if (Core.st != s) { Core.st = s; Core.changed() }
                if (busy) heardAt = maxOf(heardAt, now)
                // after a TV command only a short pause: the TV itself is talking now
                val asked = maxOf(l.lastUser, l.lastTool)
                val waiting = asked > l.lastModel && now - asked < (if (l.tvMode && l.lastTool < l.lastUser) QUIET_TV else MAX_WAIT_REPLY)
                val lastTalk = if (l.tvMode) heardAt else maxOf(heardAt, l.lastUser)
                // still talking, but the words have not come back yet: hold on (a noisy TV can only do this for a while)
                // however long he talks, he is listened to until he stops; only endless sound without a single word (a TV) is given up
                val someone = level > floor * 1.8 + 30
                if (someone && !busy && !talking && now - maxOf(l.lastUser, l.lastModel, l.lastTool, woke) < (if (l.tvMode) 25_000 else 180_000)) heardAt = maxOf(heardAt, now)
                if (!busy && !talking && l.wantsEnd) { finish("聊完了"); Voice.play(this, player, "rest") }
                else if (!busy && !waiting && now - lastTalk > (if (l.tvMode) QUIET_TV else if (Core.dark) QUIET_DARK else QUIET_END)) {
                    finish("沒人說話，回去等名字"); if (Core.dark) Voice.play(this, player, "rest")
                }
                else if (now - woke > 10 * 60_000 && now - heardAt > 3_000) finish("聊了十分鐘，先休息")
            } catch (e: Throwable) {
                Core.log("聽的程式出錯：$e")
                try { finish("重新開始") } catch (x: Throwable) {}
                closeMic(); Thread.sleep(1000)
            }
        }
        closeMic(); ww?.release(); vol?.release()
    }

    /** Plays a bundled recording of the name through the detector: proves it works and measures this tablet's speed. */
    private fun selfTest(w: WakeWord) {
        val x = resources.openRawResource(R.raw.selftest).use { wav(it.readBytes()) }
        w.restart()
        val t = SystemClock.elapsedRealtime()
        var hit = false; var i = 0
        while (i + frame <= x.size) { hit = w.feed(floats(x.copyOfRange(i, i + frame))) || hit; i += frame }
        val ms = SystemClock.elapsedRealtime() - t
        w.restart()
        val pct = ms * 100 / (x.size / 16)
        Core.note = (if (hit) "檢查通過：聽得懂小寶小寶" else "檢查沒過：聽不出小寶小寶") +
            "\n這台平板用了 $pct% 的力氣，" + (if (pct < 50) "很夠用" else if (pct < 90) "勉強夠用" else "跟不上")
        Core.log("自我檢查 hit=$hit load=$pct%")
    }
}
