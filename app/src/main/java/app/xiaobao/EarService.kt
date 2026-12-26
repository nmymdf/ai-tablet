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
        const val TALK = "talk"; const val STOP = "stop"; const val MIC = "mic"; const val RELOAD = "reload"; const val TEST = "test"; const val HUSH = "hush"; const val TEACH = "teach"; const val PROBE = "probe"
        fun send(c: Context, cmd: String) { c.startService(Intent(c, EarService::class.java).setAction(cmd)) }
        const val QUIET_END = 20_000L
        const val QUIET_DARK = 30_000L     // with the screen off nobody sees that it is about to leave       // nobody speaks for this long: the conversation ends
        const val QUIET_TV = 8_000L
        const val MAX_WAIT_REPLY = 20_000L
        @Volatile var testWav: String? = null   // emulator test only
    }

    private lateinit var prefs: Prefs
    private lateinit var player: Player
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
        player = Player(); Names.load(this)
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
            TALK, STOP, RELOAD, TEST, HUSH, TEACH, PROBE -> want = i.action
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

    private var call = false                      // the microphone is set up as for a telephone call
    /** The way AI Call listens: the system takes the loudspeaker out and evens the voice. */
    private fun callMic() {
        if (call || BuildConfig.HOOKS) return
        call = true
        try {
            closeMic(); call = true
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16000 * 2 * 4))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); Core.log("通話麥克風打不開，用一般的"); openMic(); return }
            r.startRecording(); rec = r
            val aec = try { android.media.audiofx.AcousticEchoCanceler.isAvailable() && android.media.audiofx.AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } != null } catch (e: Throwable) { false }
            Core.log("通話麥克風打開，回音消除${if (aec) "有" else "沒有"}")
        } catch (e: Throwable) { Core.log("通話麥克風：$e"); openMic() }
    }

    private fun closeMic() {
        call = false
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
        val tv = Tv.get(this)

        var frames = 0; var worst = 0L
        var ears = Names.ears(); var greetAt = 0L

        // a voice from across the room is made as loud as one nearby before it is sent on
        var said = 0.0; var gain = 1.0
        fun clear(b: ShortArray): ByteArray {
            val e = rms(b)
            if (e > floor * 2.5 + 60) said = if (said == 0.0) e else said + (e - said) * (if (e > said) 0.4 else 0.05)
            val want = if (said > 0) (2600 / said).coerceIn(1.0, 8.0) else 3.0
            gain += (want - gain) * 0.5
            var top = 1; for (x in b) { val v = if (x < 0) -x.toInt() else x.toInt(); if (v > top) top = v }
            val k = minOf(gain, 30000.0 / top).coerceAtLeast(1.0)
            return if (k < 1.05) bytes(b) else bytes(ShortArray(b.size) { (b[it] * k).toInt().toShort() })
        }

        fun give(l: Live, b: ShortArray) {
            if (rms(b) > floor * 2 + 40) Core.voiceAt = System.currentTimeMillis()
            l.audio(clear(b))
        }

        fun loadModel() {
            ww?.release(); ww = null; Core.kwsReady = false; Core.changed()
            try {
                val t = SystemClock.elapsedRealtime()
                // the more it weighs, the better it hears - but only on a tablet that can keep up
                for (n in listOf(10, 6, 4, 2)) {
                    if (n > prefs.paths) continue
                    val w = WakeWord(this, prefs.sens, n); val x = resources.openRawResource(R.raw.selftest).use { wav(it.readBytes()) }
                    val s = SystemClock.elapsedRealtime(); var i = 0; while (i + frame <= x.size) { w.feed(floats(x.copyOfRange(i, i + frame))); i += frame }
                    val pct = (SystemClock.elapsedRealtime() - s) * 100 / (x.size / 16); w.restart()
                    Core.log("認名字：$n 條路線，用 $pct% 的力氣")
                    if (pct <= 45 || n == 2) { ww = w; prefs.paths = n; break }
                    w.release()
                }
                Core.kwsReady = ww != null
                Core.log("認名字的程式準備好了（${SystemClock.elapsedRealtime() - t} 毫秒）")
            } catch (e: Throwable) { Core.log("認名字的程式無法啟動：$e") }
        }

        fun finish(msg: String) {
            if (live != null) Core.log("你的聲音大小 ${said.toInt()}，放大 ${(gain * 10).toInt() / 10.0} 倍，房間雜音 ${floor.toInt()}")
            live?.close(); live = null; player.stop(); if (call) closeMic(); Core.doing = ""; Core.endedAt = System.currentTimeMillis(); Thread.sleep(120); held.clear(); pre.clear(); open = 0; ww?.restart()
            Core.st = if (prefs.mic) St.IDLE else St.OFF
            Core.log(msg)
            try { if (bright?.isHeld == true) bright?.release() } catch (e: Throwable) {}
            Core.changed()
        }

        fun wake(touch: Boolean, heard: String = "") {
            Core.en = !touch && heard == "BoBo"
            fromTouch = touch; woke = System.currentTimeMillis(); frames = 0; worst = 0L; said = 0.0; gain = 3.0; Core.voiceAt = 0L; heardAt = woke; decide = 5; loud = 0; held.clear(); failText = null
            Thread { tv.look() }.also { it.isDaemon = true }.start()      // ready before the command comes
            player.warmUp(); Yt.get(this).start()
            Core.note = ""; Core.clearMsgs(); Core.st = St.LISTEN
            Core.log(if (touch) "用手點開始說話" else if (Core.en) "聽到「Hi BoBo」，用英文" else "聽到「小寶小寶」")
            if (!Core.dark) { bright?.acquire(10 * 60_000L)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            if (prefs.key.isBlank()) { Core.note = "還沒有輸入 Gemini 金鑰，請到設定輸入"; finish("沒有金鑰"); return }
            live = Live(this, player) { m -> failText = m }.also { it.start() }
            Core.changed()
        }

        loadModel()
        while (run) {
            try {
                want?.let { w ->
                    want = null
                    when (w) {
                        RELOAD -> loadModel()
                        TEST -> { ww?.let { selfTest(it) }; closeMic() }
                        MIC -> { if (live != null) finish("結束對話"); Core.st = if (prefs.mic) St.IDLE else St.OFF
                                 Core.log(if (prefs.mic) "麥克風打開" else "麥克風關閉"); Core.changed() }
                        HUSH -> live?.let { l -> Core.log("點螢幕，先閉嘴聽你說"); l.hush()
                            heardAt = System.currentTimeMillis() + 8_000; Core.st = St.LISTEN; Core.changed() }
                        TEACH -> ears = Names.ears()
                        PROBE -> { if (live != null) finish("結束對話"); prefs.mic = true
                            if (openMic()) { val w = ww; var load = -1
                                if (w != null) { val x = ShortArray(48000) { ((it * 7919) % 2000 - 1000).toShort() }; val t = SystemClock.elapsedRealtime(); for (i in 0 until 30) w.feed(floats(x.copyOfRange(i * frame, i * frame + frame))); load = ((SystemClock.elapsedRealtime() - t) / 30).toInt(); w.restart() }
                                Probe.run(this, Probe.facts(this, load), ::read) } }
                        STOP -> if (live != null) finish("按了停止")
                        TALK -> if (live == null) { if (!prefs.mic) { prefs.mic = true }; wake(true) }
                    }
                }
                if (live == null && Names.word.isEmpty()) power?.check()
                if (now0() - timerAt > 2000) { timerAt = now0(); TvTimer.check(this) }
                if (!prefs.mic) { closeMic(); Core.st = St.OFF; Thread.sleep(150); continue }
                if (!openMic()) { Core.note = "麥克風打不開"; Core.log("麥克風打不開，3 秒後再試"); closeMic(); Thread.sleep(3000); continue }
                if (!read(buf)) { Core.log("麥克風中斷，重新打開"); closeMic(); Thread.sleep(300); continue }
                level = rms(buf)

                val l = live
                if (l == null) {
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
                    if (!player.busy) for ((w, e) in ears) if (e.feed(buf)) own = w
                    val now = SystemClock.elapsedRealtime()
                    busyMs += now - t
                    if (now - span > 10_000) { Core.load = (busyMs * 100 / (now - span)).toInt(); busyMs = 0; span = now; Core.changed() }
                    if (hit && ww?.word == "ok") { if (Power.alert.isNotEmpty() && System.currentTimeMillis() - Power.spokeAt < 60_000) Power.snooze() }
                    else if (hit || own.isNotEmpty()) { if (own.isNotEmpty()) Core.log(if (hit) "兩種方法都聽到了" else "認出你的聲音：$own"); wake(false, if (hit) ww!!.word else own) }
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
                frames++; val late = now - woke - frames * 100L       // is the tablet keeping up with what it hears?
                if (late > worst + 1000) { worst = late; Core.log("平板跟不上，慢了 ${late / 1000} 秒") }
                val speaking = level > maxOf(floor * 3, 250.0)

                if (decide > 0) {                 // did the user go straight on ("小寶小寶，明天會下雨嗎")?
                    held.addLast(buf.copyOf())
                    if (speaking) loud++
                    if (--decide == 0) {
                        if (loud >= 3 && !fromTouch) { while (held.isNotEmpty()) give(l, held.removeFirst()); heardAt = now }
                        else { held.clear(); Voice.play(this, player, "here"); greet = true; greetAt = now; callMic(); floor = minOf(floor, 200.0) }
                    }
                    continue
                }
                val talking = player.busy && !(greet && l.lastModel <= woke && now - greetAt > 1300);     // the greeting itself is short
                if (l.byeAt > 0 && now - l.byeAt > 700) { finish("退下"); Voice.play(this, player, "rest"); continue }
                if (!talking || l.lastModel > woke) greet = false
                val busy = talking || l.working
                if (busy && !call) { callMic(); floor = minOf(floor, 200.0) }
                // as on the telephone, he is heard all the time; only a tablet that hears itself covers its ears while it speaks
                if (if (greet) player.busy && now - greetAt < 900 else busy && !l.full) l.audio(ByteArray(frame * 2))
                else if (busy) l.audio(bytes(buf))
                else { floor = (if (level < floor) floor * 0.8 + level * 0.2 else floor * 0.997 + level * 0.003).coerceIn(5.0, 1500.0); give(l, buf) }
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
                if (someone && !busy && now - maxOf(l.lastUser, l.lastModel, l.lastTool, woke) < (if (l.tvMode) 25_000 else 180_000)) heardAt = maxOf(heardAt, now)
                if (!busy && l.wantsEnd) { finish("聊完了"); Voice.play(this, player, "rest") }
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
        closeMic(); ww?.release()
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
