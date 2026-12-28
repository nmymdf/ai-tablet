package app.xiaobao

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class St { OFF, IDLE, LISTEN, SPEAK }

class Msg(val mine: Boolean, var text: String)

/** Shared state between the listening service and the screen. */
object Core {
    @Volatile var st = St.IDLE
    val msgs = ArrayList<Msg>()          // main thread only; memory only, never saved
    val logs = ArrayDeque<String>()
    @Volatile var note = ""              // short error shown in big letters
    @Volatile var doing = ""             // shown while something is being looked up or done
    @Volatile var load = 0               // % of one CPU core used by name listening
    @Volatile var kwsReady = false
    var onChange: (() -> Unit)? = null
    /** The user closed the screen: everything goes on by voice alone until they open it. */
    @Volatile var dark = false
    /** Called as BoBo: this conversation is in English. */
    @Volatile var en = false
    @Volatile var onDark: ((Boolean) -> Unit)? = null
    val main = Handler(Looper.getMainLooper())

    fun changed() = main.post { onChange?.invoke() }

    /** The same lines in a file on the tablet, because the system soon washes its own log away. Only the installer copies it. */
    @Volatile var book: File? = null
    private val pen = java.util.concurrent.Executors.newSingleThreadExecutor()
    fun log(s: String) {
        Log.i("xiaobao", s)
        book?.let { f -> pen.execute { try {
            if (f.length() > 300_000) { val old = File(f.path + ".old"); old.delete(); f.renameTo(old) }
            f.appendText(SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date()) + "  " + s + "\n") } catch (e: Throwable) {} } }
        synchronized(logs) {
            logs.addLast(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + "  " + s)
            while (logs.size > 200) logs.removeFirst()
        }
        changed()
    }

    private var newTurn = true
    fun endTurn() = main.post { newTurn = true }
    fun say(mine: Boolean, t: String) = main.post {
        val last = msgs.lastOrNull()
        if (last != null && last.mine == mine && !newTurn) last.text += t
        else msgs.add(Msg(mine, t.trimStart()))
        newTurn = false
        while (msgs.size > 100) msgs.removeAt(0)
        onChange?.invoke()
    }
    /** The previous talk, kept in memory for a few minutes so that "tell me more" works after calling again. */
    @Volatile var recent = ""; private set
    @Volatile var endedAt = 0L
    fun carry() { endedAt = System.currentTimeMillis(); main.post { gather() } }
    private fun gather() { recent = msgs.takeLast(8).joinToString("\n") { (if (it.mine) "他：" else "你：") + it.text.take(300) } }
    fun clearMsgs() = main.post {
        gather()
        msgs.clear(); newTurn = true; onChange?.invoke() }

    @Volatile private var client: OkHttpClient? = null

    /** Old Android lacks Google's newer root certificates, so they are bundled. */
    fun http(c: Context): OkHttpClient = client ?: synchronized(this) {
        client ?: run {
            val certs = HandshakeCertificates.Builder().addPlatformTrustedCertificates()
            c.resources.openRawResource(R.raw.roots).use { s ->
                CertificateFactory.getInstance("X.509").generateCertificates(s)
                    .forEach { certs.addTrustedCertificate(it as X509Certificate) }
            }
            val h = certs.build()
            OkHttpClient.Builder()
                .sslSocketFactory(h.sslSocketFactory(), h.trustManager)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build().also { client = it }
        }
    }
}

class Prefs(c: Context) {
    private val p = c.applicationContext.getSharedPreferences("x", Context.MODE_PRIVATE)
    var key: String get() = p.getString("key", "")!!; set(v) { p.edit().putString("key", v.trim()).commit() }
    private fun s(k: String, v: String) { p.edit().putString(k, v).commit() }
    private fun g(k: String) = p.getString(k, "")!!
    var voice: String get() = p.getString("voice13", if (p.getString("voice", "") == "Charon") "Charon" else "Achernar")!!; set(v) = s("voice13", v)
    var ttsModel: String get() = g("tts"); set(v) = s("tts", v)
    var tvIp: String get() = g("tvIp"); set(v) = s("tvIp", v)
    var tvName: String get() = g("tvName"); set(v) = s("tvName", v)
    var tvPin: String get() = g("tvPin"); set(v) = s("tvPin", v)
    /** English keeps the voice that Archie liked from the start. */
    var voiceEn: String get() = p.getString("voiceEn", if (p.getString("voice", "") == "Charon") "Charon" else "Aoede")!!; set(v) = s("voiceEn", v)
    var quit: Boolean get() = p.getBoolean("quit", false); set(v) { p.edit().putBoolean("quit", v).commit() }
    var yt: String get() = g("yt"); set(v) = s("yt", v)                    // emulator test only
    var ytScreen: String get() = g("ytScreen"); set(v) = s("ytScreen", v)
    var ytId: String get() = g("ytId"); set(v) = s("ytId", v)
    /** 0 leave the advertisements alone, 1 skip them */
    var ytAds: Int get() = p.getInt("ytAds", 1); set(v) { p.edit().putInt("ytAds", v).apply() }
    /** How many pictures stand side by side on the TV. */
    var columns: Int get() = p.getInt("columns", 4); set(v) { p.edit().putInt("columns", v.coerceIn(1, 8)).apply() }
    /** Netflix profiles: "1 我；2 媽媽" */
    var profiles: String get() = g("profiles"); set(v) = s("profiles", v)
    var profilesDown: Boolean get() = p.getBoolean("profilesDown", false); set(v) { p.edit().putBoolean("profilesDown", v).apply() }
    /** What he likes and does not like to watch, in his own words. */
    var taste: String get() = g("taste"); set(v) = s("taste", v)
    /** "time in ms:on" or "time in ms:off" */
    var tvTimer: String get() = g("tvTimer"); set(v) = s("tvTimer", v)
    /** The model that refused the finer settings. */
    var plain: String get() = g("plain"); set(v) = s("plain", v)
    /** Minutes between charging reminders; 0 is off. */
    var battEvery: Int get() = p.getInt("battEvery", 5); set(v) { p.edit().putInt("battEvery", v).apply() }
    var battFull: Boolean get() = p.getBoolean("battFull", true); set(v) { p.edit().putBoolean("battFull", v).apply() }
    var tvOff: String get() = g("tvOff").ifBlank { "power" }; set(v) = s("tvOff", v)
    var tvMac: String get() = g("tvMac"); set(v) = s("tvMac", v)
    var sens: String get() = p.getString("sens", "mid")!!; set(v) { p.edit().putString("sens", v).apply() }
    var place: String get() = p.getString("place", "台灣")!!; set(v) { p.edit().putString("place", v.trim()).apply() }
    var mic: Boolean get() = p.getBoolean("mic", true); set(v) { p.edit().putBoolean("mic", v).apply() }
    var model: String get() = p.getString("model", "")!!; set(v) { p.edit().putString("model", v).apply() }
    /** The quickest way for the name detector on this tablet: i or f (whole numbers or fractions) and how many cores. */
    var kwsMode: String get() = g("kwsMode").substringBefore("@").ifBlank { "i1" }; set(v) = s("kwsMode", v + "@" + BuildConfig.VERSION_NAME)
    val kwsTried: Boolean get() = g("kwsMode").endsWith("@" + BuildConfig.VERSION_NAME)
    /** Used by the emulator test only. */
    var ws: String get() = p.getString("ws", "")!!; set(v) { p.edit().putString("ws", v).commit() }
}
