package app.xiaobao

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var prefs: Prefs
    private var page = "home"
    private var u = 1f                         // screen pixels per unit; the design is 1280 units wide
    private var shown = ""

    private val navy = Color.parseColor("#0B1730"); private val panel = Color.parseColor("#1C2D52")
    private val blue = Color.parseColor("#1F5FD0"); private val rust = Color.parseColor("#A8480F")
    private val green = Color.parseColor("#0C6B4A"); private val line = Color.parseColor("#5D76A8")
    private val gold = Color.parseColor("#F0C04A"); private val soft = Color.parseColor("#B9C8E6")
    private val red = Color.parseColor("#A3202B")

    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        root = FrameLayout(this)
        setContentView(root)
        root.addOnLayoutChangeListener { _, l, t, r, bt, ol, ot, or, ob ->
            if (r - l != or - ol || bt - t != ob - ot) root.post { u = minOf((r - l) / 1280f, (bt - t) / 800f); draw(true) }
        }
        try { Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000) } catch (e: Throwable) {}
        take(intent)
        prefs.quit = false
        startService(Intent(this, EarService::class.java))
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }

    private fun take(i: Intent) {
        i.getStringExtra("key")?.takeIf { it.isNotBlank() }?.let { prefs.key = it; prefs.model = ""; Core.log("收到電腦傳來的金鑰"); i.removeExtra("key"); Voice.prepare(this) }
        if (BuildConfig.HOOKS) {
            i.getStringExtra("ws")?.let { prefs.ws = it }
            i.getStringExtra("net")?.let { Net.fake = if (it == "real") "" else it; Net.renewedAt = 0 }
            if (i.getBooleanExtra("wifi", false)) Thread { Core.log("WIFI connected=${Net.connected(this)} answers=${Net.answers()}"); Core.log("WIFI renew=${Net.renew(this)}") }.start()
            i.getStringExtra("wav")?.let { EarService.testWav = it }
            i.getStringExtra("page")?.let { page = it; openTv(); if (u != 1f) draw(true) }
            i.getStringExtra("tool")?.let { n -> val a = i.getStringExtra("args") ?: "{}"
                Thread { Core.log("TOOL $n → " + Tools.run(this, n, org.json.JSONObject(a)).toString().take(700)) }.start() }
            if (i.getBooleanExtra("pick", false)) found.values.firstOrNull()?.let { pick(it) }
            i.getStringExtra("yt")?.let { prefs.yt = it }
            if (i.hasExtra("late")) Core.main.postDelayed({ Core.endTurn(); Core.say(false, "這是新的一句，你還在上面看，畫面不應該跳走。") }, 6000)
            i.getStringExtra("say")?.let { for (k in 1..it.toInt()) { Core.endTurn(); Core.say(k % 2 == 1, if (k % 2 == 1) "第 $k 句，明天會下雨嗎？" else "第 $k 句，明天多雲，下午可能有短暫陣雨，出門帶把傘比較安心，晚上就會停。") } }
            i.getStringExtra("digits")?.let { it.forEach { k -> digit(k) } }
            i.getStringExtra("code")?.let { it.forEach { k -> type(k) } }
            if (i.hasExtra("hour")) Power.testHour = i.getIntExtra("hour", -1)
            if (i.getBooleanExtra("quit", false)) { quit(); return }
            i.getStringExtra("cmd")?.let { EarService.send(this, it) }
            if (i.getBooleanExtra("tls", false)) Thread {
                try { Live.models(this, "bad-key"); Core.log("TLS unexpected") } catch (e: Throwable) { Core.log("TLS answer: ${e.javaClass.simpleName} ${e.message}") }
            }.start()
        }
    }

    override fun onResume() { super.onResume(); if (Core.dark) { Core.dark = false; Core.log("螢幕打開") }; Core.onChange = { draw(false) }; hideBars(); openTv(); draw(true) }
    override fun onPause() { super.onPause(); tv.stopFind() }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hideBars() }
    override fun onBackPressed() { if (page == "voice" || page == "yt") go("set") else if (page != "home" || live()) go("home") }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private val tv by lazy { Tv.get(this) }
    private val work = Executors.newSingleThreadExecutor()
    private val queued = AtomicInteger(0)
    private var tvNote = ""                    // what went wrong or what is going on, on the TV pages
    private val found = LinkedHashMap<String, Tv.Found>()
    private var pairing: Tv.Found? = null
    private var code = ""
    private var leftAt = 0L                    // when he left the conversation; it ends a moment later

    /** TV work happens in order, off the screen's own thread. */
    private fun tvDo(wait: String = "", done: () -> Unit = {}, f: () -> String) {
        if (queued.get() > 3) return
        queued.incrementAndGet(); tvNote = wait; draw(false)
        work.execute {
            var ok = true
            val s = try { f() } catch (e: Throwable) { ok = false; Core.log("電視：$e"); if (e is IllegalStateException) e.message ?: "" else "連不到電視" }
            queued.decrementAndGet()
            Core.main.post { tvNote = s; if (ok) done(); draw(false) }
        }
    }

    private fun openTv() {
        if (page != "tv" && page != "pad") return
        if (tv.paired) tvDo { tv.look(); "" }
        else if (pairing == null) {
            found.clear(); tvNote = ""
            tv.find { f -> Core.main.post {
                val old = found[f.ip]
                if (old == null || old.name.startsWith("電視（")) { found[f.ip] = f; draw(false) }
            } }
        }
    }

    private fun pick(f: Tv.Found) { tv.stopFind(); tvDo("正在連接「${f.name}」…", { pairing = f; code = "" }) { tv.pairStart(f); "" } }

    private fun type(k: Char) {
        if (pairing == null || code.length >= 6) return
        code += k; tvNote = ""; draw(false)
        if (code.length == 6) { val c = code; tvDo("檢查中…", { pairing = null; code = ""; tvDo { tv.look(); "連接成功" } }) {
            try { tv.pairFinish(c); "" } catch (e: Throwable) { Core.main.post { code = "" }; throw e } } }
    }
    private fun stopPair() { pairing = null; code = ""; tvNote = ""; work.execute { tv.pairStop() }; openTv(); draw(true) }

    private fun quit() {
        Core.log("完全關閉"); prefs.quit = true; Core.onChange = null
        stopService(Intent(this, EarService::class.java)); tv.stopFind()
        if (android.os.Build.VERSION.SDK_INT >= 21) finishAndRemoveTask() else finish()
        Core.main.postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 1200)
    }

    private fun live() = Core.st == St.LISTEN || Core.st == St.SPEAK
    private fun go(p: String) { if (live() && p != "chat") { EarService.send(this, EarService.STOP); leftAt = System.currentTimeMillis() }; page = p; Core.note = ""; tvNote = ""; if (p != "tv" && p != "pad") leaveTv() else openTv(); draw(true) }
    private fun leaveTv() { tv.stopFind(); if (pairing != null) { pairing = null; code = ""; work.execute { tv.pairStop() } } }

    // ---------------------------------------------------------------- pages

    /** Two taps on an empty place close the screen, two taps on the dark screen open it again. */
    private val taps by lazy { GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (System.currentTimeMillis() - hushAt < 1500) {} else if (Core.dark) Core.onDark?.invoke(false) else if (!button(root, e.rawX.toInt(), e.rawY.toInt())) Core.onDark?.invoke(true)
            return true
        }
    }) }
    private fun button(v: View, x: Int, y: Int): Boolean {
        val a = IntArray(2); v.getLocationOnScreen(a)
        if (x < a[0] || y < a[1] || x >= a[0] + v.width || y >= a[1] + v.height) return false
        return v.hasOnClickListeners() || (v is ViewGroup && (0 until v.childCount).any { button(v.getChildAt(it), x, y) })
    }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (Power.alert.isNotEmpty() && !live()) {              // a touch is an answer to the reminder, nothing else
            if (e.action == MotionEvent.ACTION_UP) { Power.snooze(); draw(true) }
            return true
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { downX = e.rawX; downY = e.rawY; downTalk = Core.st == St.SPEAK }
        else if (e.actionMasked == MotionEvent.ACTION_UP && downTalk && Math.hypot((e.rawX - downX).toDouble(), (e.rawY - downY).toDouble()) < 40 * u &&
            (Core.dark || !button(root, e.rawX.toInt(), e.rawY.toInt()))) hush()        // a touch, not a swipe
        val was = Core.dark
        taps.onTouchEvent(e)
        return if (was || Core.dark) true else super.dispatchTouchEvent(e)
    }
    private var downX = 0f; private var downY = 0f; private var downTalk = false
    private var hushAt = 0L                    // he may tap several times in a hurry: that is still one "stop"
    private fun hush() { hushAt = System.currentTimeMillis(); if (Core.st == St.SPEAK) EarService.send(this, EarService.HUSH) }
    private var dim = false
    private fun light() {
        if (dim == Core.dark) return
        dim = Core.dark
        window.attributes = window.attributes.apply { screenBrightness = if (dim) 0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; buttonBrightness = if (dim) 0f else -1f }
        shown = ""
    }

    private fun draw(force: Boolean) {
        light()
        if (Core.dark) { if (shown != "dark") { shown = "dark"; root.removeAllViews(); root.setBackgroundColor(Color.BLACK) }; return }
        if (!live()) leftAt = 0
        else if (page != "chat" && System.currentTimeMillis() - leftAt > 2000) page = "chat"      // and it stays there until he goes home
        val sig = if (alerting()) "a${Power.alert}${Power.pct}" else when (page) {
            "chat" -> "c${Core.note}${!live() && Core.msgs.isEmpty()}"
            "set" -> "s"
            "yt" -> "y$digits$tvNote"
            "voice" -> "v$pickEn$voiceNote${prefs.voice}${prefs.voiceEn}"
            "tv", "pad" -> "$page${tv.paired}${tv.linked}${tv.on}$tvNote${found.values.joinToString { it.name }}${pairing?.ip}$code"
            else -> "$page${Core.st}${Core.note}${Core.kwsReady}"
        }
        if (page == "tv" || page == "pad") tvLine?.let { val t = line(); if (it.text.toString() != t) it.text = t }     // without rebuilding the keys under a finger
        if (!force && sig == shown) { if (page == "chat" && !alerting()) talk(); return }      // new words only: nothing else moves
        shown = sig; chatBox = null
        if (BuildConfig.HOOKS && page == "chat") Core.main.post { android.util.Log.i("xiaobao", "REDRAW $sig") }
        if (root.width == 0) return
        root.removeAllViews()
        val v = if (alerting()) battery() else when (page) { "chat" -> chat(); "tv" -> if (tv.paired) remote() else if (pairing != null) codePad() else pickTv(); "pad" -> remote(true); "set" -> settings(); "voice" -> voices(); "yt" -> youtubeCode(); else -> home() }
        root.setBackgroundColor(if (alerting()) (if (Power.alert == "low") rust else green) else navy)
        root.addView(v, FrameLayout.LayoutParams((1280 * u).toInt(), (800 * u).toInt(), Gravity.CENTER))
    }

    private fun home(): View = wide {
        addView(row {
            addView(text(when { Core.note.isNotBlank() -> Core.note; Core.st == St.OFF -> "麥克風關著，喊我聽不到"
                !Core.kwsReady -> "小寶準備中…"; else -> "喊「Hi 小寶」，我就來" }, if (Core.note.isNotBlank()) 34 else 48, true).apply { maxLines = 2 },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(author(36), lp(-2, -2, l = 20))
        }, lp(-1, 76))
        addView(LinearLayout(this@MainActivity).apply {
            addView(card("聊天", "", blue, "chat") { go("chat") }, LinearLayout.LayoutParams(0, -1, 1f))
            addView(card("電視", if (prefs.tvPin.isBlank()) "點這裡連接電視" else "", rust, "tv") { go("tv") }, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(28) })
            addView(col {
                val off = Core.st == St.OFF
                fun side(t: String, bg: Int, edge: Int, first: Boolean = false, f: () -> Unit) = addView(text(t, 56, true).apply {
                    gravity = Gravity.CENTER; setLineSpacing(0f, 1f); background = press(bg, 32, edge); isClickable = true; contentDescription = t; setOnClickListener { f() }
                }, LinearLayout.LayoutParams(-1, 0, 1f).apply { if (!first) topMargin = px(20) })
                side("完全關閉", red, red, true) { askQuit() }
                side(if (off) "開麥克風" else "關麥克風", if (off) green else panel, if (off) green else line) { EarService.send(this@MainActivity, EarService.MIC) }
                side("關螢幕", panel, line) { Core.onDark?.invoke(true) }
                side("設定", panel, line) { go("set") }
            }, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(28) })
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(24) })
    }

    private fun askQuit() {
        AlertDialog.Builder(this).setTitle("要完全關閉小寶嗎？").setMessage("關了以後喊名字不會回應，螢幕熄了要按平板的開關鍵才會亮。\n要再用小寶，點「小寶」的圖示。")
            .setPositiveButton("完全關閉") { _, _ -> quit() }.setNegativeButton("取消", null).show().also { d ->
                d.findViewById<TextView>(android.R.id.message)?.textSize = 26f
                d.findViewById<TextView>(resources.getIdentifier("alertTitle", "id", "android"))?.textSize = 32f
                listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach { b -> d.getButton(b).textSize = 32f } }
    }

    private fun alerting() = Power.alert.isNotEmpty() && !live()
    private fun battery(): View = frame {
        val low = Power.alert == "low"
        addView(col {
            gravity = Gravity.CENTER
            addView(Icon(this@MainActivity, if (low) "low" else "full"), lp(180, 180))
            addView(text(if (low) "請幫我插電" else "可以拔線了", 130, true).apply { gravity = Gravity.CENTER }, lp(-1, -2))
            addView(text("現在 ${Power.pct}%", 60, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 10))
            addView(text("點一下螢幕，或說「知道了」，先安靜三十分鐘", 40, false).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 28))
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private var chatBox: LinearLayout? = null; private var chatScroll: ScrollView? = null
    private var chatSeen: List<Pair<Msg, TextView>> = emptyList()
    /** Lets the words grow in their own bubble; the rest of the screen stands still. */
    private fun talk() {
        status()
        val box = chatBox ?: return; val now = Core.msgs.toList()
        if (now.isEmpty()) stay(true)
        while (chatSeen.isNotEmpty() && chatSeen.first().first !== now.firstOrNull()) { box.removeView(chatSeen.first().second); chatSeen = chatSeen.drop(1) }
        var changed = false
        now.forEachIndexed { i, m ->
            val old = chatSeen.getOrNull(i)
            if (old != null) { if (old.second.text.toString() != m.text) { old.second.text = m.text; changed = true } }
            else {
                val v = text(m.text, 40, true).apply {
                    setPadding(px(36), px(20), px(36), px(20)); maxWidth = px(1000)
                    background = shape(if (m.mine) blue else panel, 28)
                }
                box.addView(v, lp(-2, -2, t = 24).apply { gravity = if (m.mine) Gravity.END else Gravity.START })
                chatSeen = chatSeen + (m to v); changed = true
            }
        }
        if (rest()) changed = true
        if (changed && follow) chatScroll?.let { s -> s.post { val y = (s.getChildAt(0)?.height ?: 0) - s.height; if (y > s.scrollY) s.scrollTo(0, y) } }
    }

    /** Below the last words while nobody is listening: how to go on. True when it has just appeared. */
    private var hint: TextView? = null
    private fun rest(): Boolean {
        val v = hint ?: return false
        val t = when (Core.st) { St.IDLE -> "喊「Hi 小寶」，或點左上角，再繼續聊"; St.OFF -> "麥克風關著，點左上角就會打開"; else -> "" }
        if (v.text.toString() == t) return false
        v.text = t; v.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
        return t.isNotEmpty()
    }

    /** What is going on, and what a touch on it does. Changes in place. */
    private var pill: TextView? = null; private var pillAt = 0L
    private fun status() {
        val v = pill ?: return
        val t = when (Core.st) { St.LISTEN -> "正在聽"; St.SPEAK -> Core.doing.ifBlank { "按一下就停" }; else -> "點我說話" }
        if (v.text.toString() == t) return
        v.text = t; v.contentDescription = t; pillAt = System.currentTimeMillis()
        v.background = when (Core.st) { St.LISTEN -> press(green, 24, green); St.SPEAK -> press(panel, 24, gold); else -> press(blue, 24, blue) }
    }
    private fun pillTouched() {
        val now = System.currentTimeMillis()
        if (Core.st == St.SPEAK) hush()
        else if (!live()) EarService.send(this, EarService.TALK)
        else if (now - hushAt > 1500 && now - pillAt > 800) EarService.send(this, EarService.STOP)      // it said "stop" a moment ago: that is what he meant
    }

    /** Follows the newest words, unless he has gone up to read. */
    private var follow = true; private var newest: View? = null
    private fun stay(b: Boolean) { follow = b; newest?.visibility = if (b) View.GONE else View.VISIBLE }
    private inner class Talk : ScrollView(this@MainActivity) {
        override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) {
            super.onScrollChanged(l, t, ol, ot)
            val below = (getChildAt(0)?.height ?: 0) - height - t
            if (below < px(40)) { if (!follow) stay(true) } else if (t < ot && follow) stay(false)
        }
    }

    private fun chat(): View = wide {
        fun small(t: String, f: () -> Unit) = outline(t, panel, line, 38, 0) { f() }
        addView(row {
            pill = outline("", blue, blue, 38, 0) { pillTouched() }
            addView(pill, lp(270, -1))
            addView(small("回主畫面") { go("home") }, lp(200, -1, l = 20))
            addView(small("關螢幕") { Core.onDark?.invoke(true) }, lp(200, -1, l = 20))
            addView(author(36).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, -2, 1f))
        }, lp(-1, 92))
        val sc = Talk().apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        sc.addView(col {
            if (Core.note.isNotBlank()) addView(text(Core.note, 44, true).apply { gravity = Gravity.CENTER; setTextColor(gold) }, lp(-1, -2, t = 40))
            if (Core.msgs.isEmpty() && Core.note.isBlank() && !live()) addView(text("想問什麼都可以，中文、英文都行", 40, false).apply { gravity = Gravity.CENTER; setTextColor(soft) }, lp(-1, -2, t = 220))
            addView(col { chatBox = this; chatSeen = emptyList() }, lp(-1, -2))
            hint = text("", 38, true).apply { gravity = Gravity.CENTER; setTextColor(gold); visibility = View.GONE; setPadding(0, 0, 0, px(12)) }
            addView(hint, lp(-1, -2, t = 36))
        }, FrameLayout.LayoutParams(-1, -2))
        addView(FrameLayout(this@MainActivity).apply {
            addView(sc, FrameLayout.LayoutParams(-1, -1))
            newest = text("↓ 回到最新", 40, true).apply {
                gravity = Gravity.CENTER; setLineSpacing(0f, 1f); setTextColor(navy); background = press(gold, 46); visibility = View.GONE; isClickable = true
                setOnClickListener { stay(true); sc.scrollTo(0, maxOf(0, (sc.getChildAt(0)?.height ?: 0) - sc.height)) }
            }
            addView(newest, FrameLayout.LayoutParams(px(290), px(92), Gravity.END or Gravity.BOTTOM))
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(8) })
        chatScroll = sc; stay(true); talk()
    }

    /** The remote control: talking on the left, the most used keys on the right. */
    private var tvLine: TextView? = null
    private fun line(): String = tvNote.ifBlank {
        listOf(if (tv.linked && tv.on) "電視開著" + (if (tv.percent >= 0) "　音量 ${tv.percent}" else "") else "或喊「Hi 小寶，音量二十」", TvTimer.text(this)).filter { it.isNotBlank() }.joinToString("\n") }
    private fun remote(arrows: Boolean = false): View = frame {
        addView(if (arrows) header("方向鍵", "回遙控器") { go("tv") } else header(prefs.tvName.ifBlank { "電視" }.take(16)), lp(-1, 72))
        addView(LinearLayout(this@MainActivity).apply {
            addView(col {
                gravity = Gravity.CENTER; background = press(rust, 36); isClickable = true; contentDescription = "按一下說話"
                setOnClickListener { EarService.send(this@MainActivity, EarService.TALK) }
                addView(Icon(this@MainActivity, "mic"), lp(170, 170))
                addView(text("按一下說話", 64, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 24))
                tvLine = text(line(), 34, tvNote.isNotBlank()).apply { gravity = Gravity.CENTER; setPadding(px(20), 0, px(20), 0) }
                addView(tvLine, lp(-1, 130, t = 20))
            }, lp(440, -1))
            fun k(t: String, c: Int) = Key(t) { tvDo { tv.key(c); "" } }
            fun app(t: String, n: String) = Key(t) { tvDo("正在打開 $t…") { tv.app(n); "" } }
            val soft = k("小聲", Tv.SOFT).also { it.hold = true }; val loud = k("大聲", Tv.LOUD).also { it.hold = true }
            addView(grid(3, if (arrows) listOf(k("返回", Tv.BACK), k("上", Tv.UP).also { it.hold = true }, k("電視主頁", Tv.HOME), k("左", Tv.LEFT).also { it.hold = true }, k("Enter", Tv.OK).also { it.color = blue },
                k("右", Tv.RIGHT).also { it.hold = true }, soft, k("下", Tv.DOWN).also { it.hold = true }, loud, k("倒轉", Tv.REW), k("暫停", Tv.PAUSE), k("快轉", Tv.FWD)) else listOf(app("Netflix", "netflix"), app("YouTube", "youtube"), app("Apple TV", "appletv"), soft, k("暫停", Tv.PAUSE), loud,
                k("返回", Tv.BACK), k("Enter", Tv.OK).also { it.color = blue }, Key("方向鍵") { go("pad") },
                Key("略過廣告") { tvDo { if (!Yt.get(this@MainActivity).skip()) tv.key(Tv.OK); "" } }, k("靜音", Tv.MUTE), Key("關電視") { tvDo("正在關電視…") { tv.off() } }), 40),
                LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(32) })
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(28); bottomMargin = px(28) })
    }

    private fun pickTv(): View = frame {
        addView(header("連接電視"), lp(-1, 72))
        addView(col {
            gravity = Gravity.CENTER
            val l = found.values.toList()
            if (l.isEmpty()) {
                addView(Icon(this@MainActivity, "tv"), lp(170, 170))
                addView(text("正在找電視…", 64, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 24))
                addView(text("請先把電視打開，並確認和平板用同一個 WiFi", 40, false).apply { gravity = Gravity.CENTER; setTextColor(soft) }, lp(-1, -2, t = 20))
            } else {
                addView(text(if (tvNote.isBlank()) "找到了，請點你的電視" else tvNote, 48, true).apply { gravity = Gravity.CENTER; if (tvNote.isNotBlank()) setTextColor(gold) }, lp(-1, -2, b = 20))
                l.take(4).forEach { f ->
                    addView(text(f.name, 44, true).apply { gravity = Gravity.CENTER; maxLines = 1; background = press(rust, 28); isClickable = true; setOnClickListener { pick(f) } }, lp(-1, 96, t = 20))
                }
            }
            if (l.isEmpty() || tvNote.isNotBlank()) addView(outline("重新找", navy, line, 36, 56) { go("tv") }, lp(-2, 84, t = 32))
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun codePad(): View = frame {
        addView(header("連接電視", "取消") { stopPair() }, lp(-1, 72))
        addView(LinearLayout(this@MainActivity).apply {
            addView(col {
                gravity = Gravity.CENTER
                addView(text("看電視畫面，\n輸入上面的六個字", 44, true).apply { gravity = Gravity.CENTER }, lp(-1, -2))
                addView(row {
                    gravity = Gravity.CENTER
                    for (i in 0 until 6) addView(text(code.getOrNull(i)?.toString() ?: "", 56, true).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1f); background = shape(panel, 14, if (i == code.length) gold else line) },
                        lp(66, 96, l = if (i > 0) 10 else 0))
                }, lp(-1, -2, t = 40))
                addView(text(tvNote.ifBlank { " " }, 34, true).apply { gravity = Gravity.CENTER; setTextColor(gold) }, lp(-1, 90, t = 28))
                addView(outline("清除重打", navy, line, 36, 48) { code = ""; tvNote = ""; draw(true) }, lp(-2, 84, t = 8))
            }, lp(480, -1))
            addView(grid(4, "123A456B789C0DEF".map { k -> Key(k.toString()) { type(k) } }, 60), LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(32) })
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(28); bottomMargin = px(28) })
    }

    private var digits = ""
    private fun youtubeCode(): View = frame {
        addView(header("連接 YouTube", "回設定") { go("set") }, lp(-1, 72))
        addView(LinearLayout(this@MainActivity).apply {
            addView(col {
                gravity = Gravity.CENTER
                addView(text("在電視的 YouTube：\n設定 → 以電視代碼連結\n把 12 個數字打進來", 40, true).apply { gravity = Gravity.CENTER }, lp(-1, -2))
                addView(text(digits.padEnd(12, '–').chunked(4).joinToString("  "), 52, true).apply { gravity = Gravity.CENTER; maxLines = 1; background = shape(panel, 14, gold) }, lp(-1, 110, t = 40))
                addView(text(tvNote.ifBlank { " " }, 34, true).apply { gravity = Gravity.CENTER; setTextColor(gold) }, lp(-1, 90, t = 28))
            }, lp(560, -1))
            addView(grid(3, "123456789".map { k -> Key(k.toString()) { digit(k) } } + listOf(Key("清除") { digits = ""; tvNote = ""; draw(true) }, Key("0") { digit('0') },
                Key("退一格") { digits = digits.dropLast(1); draw(true) }), 52), LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(32) })
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(28); bottomMargin = px(28) })
    }
    private fun digit(k: Char) {
        if (digits.length >= 12) return
        digits += k; tvNote = ""; draw(false)
        if (digits.length == 12) { val c = digits; tvDo("連接中…", { go("set") }) {
            try { Yt.get(this).pair(c); "" } catch (e: Throwable) { Core.main.post { digits = "" }; throw e } } }
    }

    private class Key(val label: String, val act: () -> Unit) { var hold = false; var color = 0 }

    private fun grid(cols: Int, keys: List<Key>, size: Int) = col {
        keys.chunked(cols).forEachIndexed { y, r ->
            addView(LinearLayout(this@MainActivity).apply {
                r.forEachIndexed { x, k ->
                    addView(text(k.label, size, true).apply {
                        gravity = Gravity.CENTER; setLineSpacing(0f, 1f); background = press(if (k.color != 0) k.color else panel, 28); isClickable = true
                        setOnClickListener { k.act() }
                        if (k.hold) repeatWhileHeld(k.act)
                    }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (x > 0) leftMargin = px(20) })
                }
            }, LinearLayout.LayoutParams(-1, 0, 1f).apply { if (y > 0) topMargin = px(20) })
        }
    }

    /** Holding the volume keys keeps going, like a real remote. */
    private fun View.repeatWhileHeld(f: () -> Unit) {
        val again = object : Runnable { override fun run() { f(); Core.main.postDelayed(this, 220) } }
        setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) Core.main.postDelayed(again, 500)
            else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) Core.main.removeCallbacks(again)
            false
        }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { Core.main.removeCallbacks(again) }
        })
    }

    /** Lets the chosen voice introduce itself. */
    private var sample: Player? = null
    private var pickEn = false
    private var voiceNote = ""
    private fun voices(): View = frame {
        addView(header("挑聲音", "回設定") { go("set") }, lp(-1, 72))
        addView(row {
            gravity = Gravity.CENTER
            choice(listOf("小寶（中文）" to false, "BoBo（英文）" to true), pickEn) { pickEn = it; voiceNote = "" }
        }, lp(-1, 76, t = 24))
        addView(text(voiceNote.ifBlank { "點一個，就唸給你聽" }, 34, false).apply { gravity = Gravity.CENTER; setTextColor(if (voiceNote.isBlank()) soft else gold) }, lp(-1, 44, t = 16))
        val now = if (pickEn) prefs.voiceEn else prefs.voice
        addView(grid(3, Voice.voices.map { (t, v) -> Key(t) { if (pickEn) prefs.voiceEn = v else prefs.voice = v; voiceNote = "${t}　準備中，大約十秒後唸給你聽"; draw(true); hear() }.also { if (v == now) it.color = blue } }, 44),
            LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(16); bottomMargin = px(24) })
    }
    private fun hear() {
        val en = pickEn
        Voice.prepare(this) { Core.main.post {
            sample?.close()
            voiceNote = ""; draw(true)
            if (page == "voice" && !live()) sample = Player().also { Voice.play(this, it, "here", en); val s = it; Core.main.postDelayed({ s.close() }, 7000) }
        } }
    }

    private fun settings(): View = frame {
        addView(header("設定"), lp(-1, 72))
        val sc = ScrollView(this@MainActivity)
        sc.addView(col {
            fun item(t: String, body: LinearLayout.() -> Unit) = addView(row {
                setPadding(0, px(12), 0, px(12)); gravity = Gravity.CENTER_VERTICAL
                addView(text(t, 38, true), lp(330, -2)); body()
            }, lp(-1, -2))
            item("Gemini 金鑰") {
                addView(text(if (prefs.key.isBlank()) "還沒輸入" else "已輸入（結尾 ${prefs.key.takeLast(4)}）", 36, false).apply { setTextColor(if (prefs.key.isBlank()) gold else soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline(if (prefs.key.isBlank()) "輸入" else "更換") { ask("Gemini 金鑰", "", true) { if (it.isNotBlank()) { prefs.key = it; prefs.model = ""; Voice.prepare(this@MainActivity) } } }, lp(-2, 72))
            }
            item("聲音") {
                addView(text("小寶：${Voice.name(prefs.voice)}　BoBo：${Voice.name(prefs.voiceEn)}", 34, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("挑聲音") { go("voice") }, lp(-2, 72))
            }
            item("電視") {
                addView(text(if (tv.paired) prefs.tvName.ifBlank { "已連接" } else "還沒連接", 36, false).apply { setTextColor(soft); maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline(if (tv.paired) "重新連接" else "連接") {
                    if (!tv.paired) go("tv") else AlertDialog.Builder(this@MainActivity).setTitle("要重新連接電視嗎？").setMessage("現在的連接會取消，要再輸入一次電視上的配對碼。")
                        .setPositiveButton("重新連接") { _, _ -> tv.forget(); go("tv") }.setNegativeButton("取消", null).show().also { d ->
                            listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach { b -> d.getButton(b).textSize = 24f } }
                }, lp(-2, 72))
            }
            item("YouTube 廣告") {
                val y = Yt.get(this@MainActivity)
                if (y.paired) choice(listOf("自動略過" to 1, "不要" to 0), prefs.ytAds) { prefs.ytAds = it }
                else addView(text("可以自動按「略過」", 32, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                if (y.paired) addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
                addView(outline(if (y.paired) "重新連接" else "連接") { digits = ""; tvNote = ""; go("yt") }, lp(-2, 72))
            }
            if (TvTimer.text(this@MainActivity).isNotBlank()) item("電視定時") {
                addView(text(TvTimer.text(this@MainActivity), 36, false).apply { setTextColor(gold) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("取消定時") { TvTimer.set(this@MainActivity, "cancel", 0.0, ""); draw(true) }, lp(-2, 72))
            }
            item("關電視的方式") { choice(listOf("第一種" to "power", "第二種" to "sleep", "第三種" to "tv"), prefs.tvOff) { prefs.tvOff = it } }
            item("聽名字靈敏度") { choice(listOf("低" to "low", "中" to "mid", "高" to "high"), prefs.sens) { prefs.sens = it; EarService.send(this@MainActivity, EarService.RELOAD) } }
            item("住的地方") {
                addView(text(prefs.place, 36, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("修改") { ask("住的地方（問天氣用）", prefs.place, false) { prefs.place = it.ifBlank { "台灣" } } }, lp(-2, 72))
            }
            item("看片喜好") {
                addView(text(prefs.taste.ifBlank { "可以跟小寶說「我不看恐怖片」" }, 34, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                if (prefs.taste.isNotBlank()) addView(outline("清除") { prefs.taste = ""; draw(true) }, lp(-2, 72, l = 20))
            }
            item("Netflix 帳號") {
                addView(text(prefs.profiles.ifBlank { "跟小寶說「第一個是我」" }, 34, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                choice(listOf("橫排" to false, "直排" to true), prefs.profilesDown) { prefs.profilesDown = it }
            }
            item("充電提醒") { choice(listOf("關" to 0, "5 分鐘" to 5, "10 分鐘" to 10, "30 分鐘" to 30), prefs.battEvery) { prefs.battEvery = it } }
            item("提醒什麼") { choice(listOf("插電和拔線" to true, "只提醒插電" to false), prefs.battFull) { prefs.battFull = it } }
            item("自我檢查") {
                val r = text("測這台平板聽不聽得懂名字", 32, false).apply { setTextColor(soft) }
                addView(r, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("開始檢查") {
                    Core.note = ""; r.text = "檢查中，請等幾秒…"; EarService.send(this@MainActivity, EarService.TEST)
                    val w = object : Runnable { var n = 0; override fun run() { if (Core.note.isNotBlank()) { r.text = Core.note; Core.note = "" } else if (n++ < 60) Core.main.postDelayed(this, 500) else r.text = "麥克風要先打開" } }
                    Core.main.postDelayed(w, 500)
                }, lp(-2, 72))
            }
            item("完全關閉") {
                addView(text("不聽、不耗電，點圖示再打開", 32, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("完全關閉小寶", red) { askQuit() }, lp(-2, 72))
            }
            addView(text("最近的紀錄（有問題時拍給 Claude 看）", 34, true), lp(-1, -2, t = 24))
            addView(text("聽名字用了 ${Core.load}% 的力氣\n" + synchronized(Core.logs) { Core.logs.toList().takeLast(25).reversed().joinToString("\n") }, 28, false).apply { setTextColor(soft) }, lp(-1, -2, t = 8))
        }, FrameLayout.LayoutParams(-1, -2))
        addView(sc, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(16); bottomMargin = px(16) })
    }

    // ---------------------------------------------------------------- pieces

    private fun px(n: Int) = (n * u).toInt()
    private fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0, b: Int = 0) =
        LinearLayout.LayoutParams(if (w > 0) px(w) else w, if (h > 0) px(h) else h).apply { leftMargin = px(l); topMargin = px(t); bottomMargin = px(b) }

    private fun col(f: LinearLayout.() -> Unit) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; f() }
    private fun row(f: LinearLayout.() -> Unit) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; f() }

    private fun author(size: Int) = text("作者：ArchieKUO　v${BuildConfig.VERSION_NAME}", size, true).apply {
        gravity = Gravity.CENTER; setTextColor(gold); setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC); paint.textSkewX = -0.2f; maxLines = 1; setPadding(0, 0, px(8), 0)
    }
    /** The two main screens carry the author at the top, so that the bottom is free. */
    private fun wide(f: LinearLayout.() -> Unit) = col { setPadding(px(48), px(32), px(48), px(36)); f() }
    private fun frame(f: LinearLayout.() -> Unit) = col {
        setPadding(px(48), px(40), px(48), px(28)); f()
        addView(author(26), lp(-1, 36))
    }

    private fun header(t: String, back: String = "回主畫面", to: () -> Unit = { go("home") }) = FrameLayout(this).apply {
        addView(outline(back, navy) { to() }, FrameLayout.LayoutParams(px(200), -1, Gravity.START))
        addView(text(t, 48, true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-2, -1, Gravity.CENTER))
    }

    private fun text(s: String, size: Int, bold: Boolean) = TextView(this).apply {
        text = s; setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; includeFontPadding = false; setLineSpacing(0f, 1.2f)
    }

    private fun shape(c: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply { setColor(c); cornerRadius = r * u; if (stroke != 0) setStroke(maxOf(2, px(2)), stroke) }
    private fun press(c: Int, r: Int, stroke: Int = 0) = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape(c, r, stroke), null)

    private fun outline(t: String, bg: Int = navy, stroke: Int = line, size: Int = 32, pad: Int = 32, f: () -> Unit) = text(t, size, true).apply {
        gravity = Gravity.CENTER; setLineSpacing(0f, 1f); setPadding(px(pad), 0, px(pad), 0); background = press(bg, 20, stroke); isClickable = true; setOnClickListener { f() }
    }

    private fun card(t: String, sub: String, c: Int, icon: String, f: () -> Unit) = col {
        gravity = Gravity.CENTER; background = press(c, 36); isClickable = true; contentDescription = t; setOnClickListener { f() }
        addView(Icon(this@MainActivity, icon), lp(170, 170))
        addView(text(t, 84, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 24))
        if (sub.isNotBlank()) addView(text(sub, 34, false).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 20))
    }

    private fun <T> LinearLayout.choice(o: List<Pair<String, T>>, now: T, f: (T) -> Unit) = o.forEachIndexed { n, (t, v) ->
        addView(outline(t, if (v == now) blue else navy, if (v == now) Color.WHITE else line, 36, 38) { f(v); draw(true) }, lp(-2, 76, l = if (n > 0) 16 else 0))
    }

    private fun ask(title: String, now: String, secret: Boolean, ok: (String) -> Unit) {
        val e = EditText(this).apply {
            setText(now); textSize = 26f; setSingleLine()
            inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS else InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
        }
        val d = AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton("確定") { _, _ -> ok(e.text.toString().trim()); hideBars(); draw(true) }.setNegativeButton("取消") { _, _ -> hideBars() }.create()
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        d.show(); e.requestFocus()
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach { d.getButton(it).textSize = 24f }
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(e, 0)
    }
}

/** The three line icons of the design, drawn on a 24-unit grid. */
class Icon(c: Context, private val kind: String) : View(c) {
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }      // Android 5 draws scaled shapes blurred on the GPU
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    override fun onDraw(k: Canvas) {
        val s = minOf(width, height) / 24f
        k.save(); k.scale(s, s); p.strokeWidth = 1.6f
        fun l(a: Float, b: Float, c: Float, d: Float) = k.drawLine(a, b, c, d, p)
        when (kind) {
            "mic" -> { k.drawRoundRect(RectF(9f, 2.5f, 15f, 13.5f), 3f, 3f, p); k.drawArc(RectF(5.5f, 4.5f, 18.5f, 17.5f), 0f, 180f, false, p); l(12f, 17.5f, 12f, 21f); l(8.5f, 21f, 15.5f, 21f) }
            "low", "full" -> { k.drawRoundRect(RectF(1.5f, 7f, 20f, 17f), 1.5f, 1.5f, p); l(22.5f, 10.5f, 22.5f, 13.5f)
                p.style = Paint.Style.FILL; k.drawRect(4f, 9.5f, if (kind == "low") 6.5f else 16.5f, 14.5f, p); p.style = Paint.Style.STROKE }
            "tv" -> { k.drawRoundRect(RectF(2f, 4f, 22f, 17f), 1.5f, 1.5f, p); l(12f, 17f, 12f, 21f); l(8f, 21f, 16f, 21f) }
            else -> { val q = android.graphics.Path().apply { moveTo(4f, 4f); lineTo(20f, 4f); quadTo(21.5f, 4f, 21.5f, 5.5f); lineTo(21.5f, 15.5f); quadTo(21.5f, 17f, 20f, 17f); lineTo(13f, 17f); lineTo(8f, 21f); lineTo(8f, 17f); lineTo(4f, 17f); quadTo(2.5f, 17f, 2.5f, 15.5f); lineTo(2.5f, 5.5f); quadTo(2.5f, 4f, 4f, 4f); close() }
                k.drawPath(q, p); l(8f, 9f, 8f, 12f); l(12f, 8f, 12f, 13f); l(16f, 9f, 16f, 12f) }
        }
        k.restore()
    }
}
