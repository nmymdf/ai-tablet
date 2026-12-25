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
import android.view.Gravity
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
        startService(Intent(this, EarService::class.java))
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }

    private fun take(i: Intent) {
        i.getStringExtra("key")?.takeIf { it.isNotBlank() }?.let { prefs.key = it; prefs.model = ""; prefs.search = true; Core.log("收到電腦傳來的金鑰"); i.removeExtra("key") }
        if (BuildConfig.HOOKS) {
            i.getStringExtra("ws")?.let { prefs.ws = it }
            i.getStringExtra("wav")?.let { EarService.testWav = it }
            i.getStringExtra("page")?.let { page = it; if (u != 1f) draw(true) }
            i.getStringExtra("cmd")?.let { EarService.send(this, it) }
            if (i.getBooleanExtra("tls", false)) Thread {
                try { Live.models(this, "bad-key"); Core.log("TLS unexpected") } catch (e: Throwable) { Core.log("TLS answer: ${e.javaClass.simpleName} ${e.message}") }
            }.start()
        }
    }

    override fun onResume() { super.onResume(); Core.onChange = { draw(false) }; hideBars(); draw(true) }
    override fun onPause() { super.onPause() }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hideBars() }
    override fun onBackPressed() { if (page != "home" || live()) go("home") }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun live() = Core.st == St.LISTEN || Core.st == St.SPEAK
    private fun go(p: String) { if (live() && p != "chat") EarService.send(this, EarService.STOP); page = p; Core.note = ""; draw(true) }

    // ---------------------------------------------------------------- pages

    private fun draw(force: Boolean) {
        if (live() && page != "chat") page = "chat"
        val sig = when (page) {
            "chat" -> "c${Core.st}${Core.note}${Core.msgs.size}${Core.msgs.lastOrNull()?.text}"
            "set" -> "s"
            else -> "$page${Core.st}${Core.note}${Core.kwsReady}"
        }
        if (!force && sig == shown) return
        shown = sig
        if (root.width == 0) return
        root.removeAllViews()
        val v = when (page) { "chat" -> if (Core.st == St.LISTEN && Core.msgs.isEmpty()) here() else chat(); "tv" -> tv(); "set" -> settings(); else -> home() }
        root.setBackgroundColor(if (Core.st == St.LISTEN) green else navy)
        root.addView(v, FrameLayout.LayoutParams((1280 * u).toInt(), (800 * u).toInt(), Gravity.CENTER))
    }

    private fun home(): View = frame {
        addView(row {
            addView(text(when { Core.note.isNotBlank() -> Core.note; Core.st == St.OFF -> "麥克風關著，喊我聽不到"
                !Core.kwsReady -> "小寶準備中…"; else -> "喊「小寶小寶」，我就來" }, if (Core.note.isNotBlank()) 36 else 48, true).apply { maxLines = 2 },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(outline(if (Core.st == St.OFF) "開麥克風" else "關麥克風", if (Core.st == St.OFF) rust else navy) { EarService.send(this@MainActivity, EarService.MIC) }, lp(-2, 72, l = 20))
            addView(outline("設定") { go("set") }, lp(-2, 72, l = 20))
        }, lp(-1, 72))
        addView(row {
            addView(card("聊天", "跟 AI 說話", blue, "chat") { go("chat") }, LinearLayout.LayoutParams(0, -1, 1f))
            addView(card("電視", "下一版開放", rust, "tv") { go("tv") }, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(32) })
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(28); bottomMargin = px(28) })
    }

    private fun here(): View = frame {
        addView(col {
            gravity = Gravity.CENTER
            addView(Icon(this@MainActivity, "mic"), lp(180, 180))
            addView(text("我在", 150, true).apply { gravity = Gravity.CENTER }, lp(-1, -2))
            addView(text("正在聽，請說", 52, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 10))
            addView(outline("停止", green, Color.WHITE, 40, 64) { EarService.send(this@MainActivity, EarService.STOP) }, lp(-2, 96, t = 36))
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun chat(): View = frame {
        addView(header("聊天"), lp(-1, 72))
        val sc = ScrollView(this@MainActivity).apply { isVerticalScrollBarEnabled = false }
        sc.addView(col {
            if (Core.note.isNotBlank()) addView(text(Core.note, 44, true).apply { gravity = Gravity.CENTER; setTextColor(gold) }, lp(-1, -2, t = 40))
            if (Core.msgs.isEmpty() && Core.note.isBlank()) addView(text("想問什麼都可以，中文、英文都行", 40, false).apply { gravity = Gravity.CENTER; setTextColor(soft) }, lp(-1, -2, t = 150))
            Core.msgs.takeLast(8).forEach { m ->
                addView(text(m.text, 40, true).apply {
                    setPadding(px(36), px(20), px(36), px(20)); maxWidth = px(1000)
                    background = shape(if (m.mine) blue else panel, 28)
                }, lp(-2, -2, t = 24).apply { gravity = if (m.mine) Gravity.END else Gravity.START })
            }
        }, FrameLayout.LayoutParams(-1, -2))
        addView(sc, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(16); bottomMargin = px(24) })
        sc.post { sc.fullScroll(View.FOCUS_DOWN) }
        val t = when (Core.st) { St.LISTEN -> "正在聽，請說（點這裡停止）"; St.SPEAK -> "小寶在說話（點這裡停止）"; else -> "喊「小寶小寶」，或點這裡說話" }
        addView(row {
            gravity = Gravity.CENTER
            background = press(if (Core.st == St.LISTEN) Color.parseColor("#094F37") else if (Core.st == St.SPEAK) panel else blue, 36)
            isClickable = true; contentDescription = t
            setOnClickListener { EarService.send(this@MainActivity, if (live()) EarService.STOP else EarService.TALK) }
            addView(Icon(this@MainActivity, "mic"), lp(60, 60))
            addView(text(t, 44, true), lp(-2, -2, l = 24))
        }, lp(-1, 112, b = 20))
    }

    private fun tv(): View = frame {
        addView(header("電視"), lp(-1, 72))
        addView(col {
            gravity = Gravity.CENTER
            addView(Icon(this@MainActivity, "tv"), lp(170, 170))
            addView(text("電視控制下一版開放", 64, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 20))
            addView(text("這一版先測「喊名字」和「聊天」", 40, false).apply { gravity = Gravity.CENTER; setTextColor(soft) }, lp(-1, -2, t = 16))
        }, LinearLayout.LayoutParams(-1, 0, 1f))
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
                addView(outline(if (prefs.key.isBlank()) "輸入" else "更換") { ask("Gemini 金鑰", "", true) { if (it.isNotBlank()) { prefs.key = it; prefs.model = ""; prefs.search = true } } }, lp(-2, 72))
            }
            item("聲音") { choice(listOf("女聲" to true, "男聲" to false), prefs.female) { prefs.female = it } }
            item("聽名字靈敏度") { choice(listOf("低" to "low", "中" to "mid", "高" to "high"), prefs.sens) { prefs.sens = it; EarService.send(this@MainActivity, EarService.RELOAD) } }
            item("住的地方") {
                addView(text(prefs.place, 36, false).apply { setTextColor(soft) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("修改") { ask("住的地方（問天氣用）", prefs.place, false) { prefs.place = it.ifBlank { "台灣" } } }, lp(-2, 72))
            }
            item("自我檢查") {
                val r = text("測這台平板聽不聽得懂名字", 32, false).apply { setTextColor(soft) }
                addView(r, LinearLayout.LayoutParams(0, -2, 1f))
                addView(outline("開始檢查") {
                    Core.note = ""; r.text = "檢查中，請等幾秒…"; EarService.send(this@MainActivity, EarService.TEST)
                    val w = object : Runnable { var n = 0; override fun run() { if (Core.note.isNotBlank()) { r.text = Core.note; Core.note = "" } else if (n++ < 60) Core.main.postDelayed(this, 500) else r.text = "麥克風要先打開" } }
                    Core.main.postDelayed(w, 500)
                }, lp(-2, 72))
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

    private fun frame(f: LinearLayout.() -> Unit) = col {
        setPadding(px(48), px(40), px(48), px(28)); f()
        addView(text("作者：ArchieKUO　　v${BuildConfig.VERSION_NAME}", 26, true).apply {
            gravity = Gravity.CENTER; setTextColor(gold); setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC); paint.textSkewX = -0.2f
        }, lp(-1, 36))
    }

    private fun header(t: String) = FrameLayout(this).apply {
        addView(outline("回主畫面", if (Core.st == St.LISTEN) green else navy) { go("home") }, FrameLayout.LayoutParams(px(200), -1, Gravity.START))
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
        addView(text(t, 88, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 24))
        addView(text(sub, 34, false).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 20))
    }

    private fun <T> LinearLayout.choice(o: List<Pair<String, T>>, now: T, f: (T) -> Unit) = o.forEach { (t, v) ->
        addView(outline(t, if (v == now) blue else navy, if (v == now) Color.WHITE else line, 36, 44) { f(v); draw(true) }, lp(-2, 76, l = if (childCount > 1) 16 else 0))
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
            "tv" -> { k.drawRoundRect(RectF(2f, 4f, 22f, 17f), 1.5f, 1.5f, p); l(12f, 17f, 12f, 21f); l(8f, 21f, 16f, 21f) }
            else -> { val q = android.graphics.Path().apply { moveTo(4f, 4f); lineTo(20f, 4f); quadTo(21.5f, 4f, 21.5f, 5.5f); lineTo(21.5f, 15.5f); quadTo(21.5f, 17f, 20f, 17f); lineTo(13f, 17f); lineTo(8f, 21f); lineTo(8f, 17f); lineTo(4f, 17f); quadTo(2.5f, 17f, 2.5f, 15.5f); lineTo(2.5f, 5.5f); quadTo(2.5f, 4f, 4f, 4f); close() }
                k.drawPath(q, p); l(8f, 9f, 8f, 12f); l(12f, 8f, 12f, 13f); l(16f, 9f, 16f, 12f) }
        }
        k.restore()
    }
}
