package app.xiaobao

import android.content.Context
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Is linked to YouTube on the TV with the TV code, like a phone. YouTube then tells when an advertisement may be skipped,
 * and this presses "skip" at that moment. Advertisements that cannot be skipped play to the end.
 */
class Yt private constructor(private val c: Context) {
    companion object {
        @Volatile private var one: Yt? = null
        fun get(c: Context): Yt = one ?: synchronized(this) { one ?: Yt(c.applicationContext).also { one = it } }
        private const val NAME = "小寶"
    }

    private val p = Prefs(c)
    private val http = Core.http(c)
    private val quick = http.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
    private val base: String get() = if (BuildConfig.HOOKS && p.yt.isNotBlank()) p.yt else "https://www.youtube.com/api/lounge"
    @Volatile private var token = ""
    @Volatile private var sid = ""
    @Volatile private var gs = ""
    @Volatile private var last = 0
    private var offset = 1
    private var skipAt = 0L
    @Volatile private var run = false
    val paired: Boolean get() = p.ytScreen.isNotBlank()
    val linked: Boolean get() = sid.isNotEmpty() && gs.isNotEmpty()

    private fun form(vararg f: Pair<String, String>) = FormBody.Builder().also { b -> f.forEach { b.add(it.first, it.second) } }.build()
    private fun post(path: String, vararg f: Pair<String, String>): JSONObject =
        quick.newCall(Request.Builder().url("$base/$path").post(form(*f)).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("YouTube 回應 ${r.code}")
            JSONObject(r.body?.string() ?: "")
        }

    fun pair(code: String) {
        val s = try { post("pairing/get_screen", "pairing_code" to code.filter { it.isDigit() }).getJSONObject("screen") }
            catch (e: IllegalStateException) { throw IllegalStateException("代碼不對或過期了，請看電視上的新代碼") }
        token = s.getString("loungeToken"); p.ytScreen = s.getString("screenId")
        Core.log("YouTube 連接成功：${s.optString("name")}")
        start()
    }
    fun forget() { p.ytScreen = ""; token = ""; sid = ""; gs = "" }

    @Synchronized fun start() {
        if (run || !paired) return
        run = true
        Thread {
            while (run && paired) {
                try {
                    if (token.isEmpty()) token = post("pairing/get_lounge_token_batch", "screen_ids" to p.ytScreen).getJSONArray("screens").getJSONObject(0).getString("loungeToken")
                    val s = post("pairing/get_screen_availability", "lounge_token" to token).optJSONArray("screens")
                    if (s != null && s.length() > 0 && s.getJSONObject(0).optString("status") == "online") { connect(); listen() }
                } catch (e: Throwable) { token = ""; if (e !is java.io.IOException) Core.log("YouTube：${e.message}") }
                sid = ""; gs = ""
                var n = 0; while (run && paired && n++ < (if (BuildConfig.HOOKS) 3 else 40)) Thread.sleep(1000)
            }
            run = false
        }.also { it.isDaemon = true }.start()
    }
    fun stop() { run = false }

    private fun connect() {
        if (p.ytId.isBlank()) p.ytId = UUID.randomUUID().toString()
        val u = "$base/bc/bind?RID=1&VER=8&CVER=1&auth_failure_option=send_error"
        quick.newCall(Request.Builder().url(u).post(form("app" to "web", "mdx-version" to "3", "name" to NAME, "id" to p.ytId, "device" to "REMOTE_CONTROL",
            "capabilities" to "que,dsdtr,atp,vsp", "magnaKey" to "cloudPairedDevice", "ui" to "false", "theme" to "cl", "loungeIdToken" to token,
            "deviceContext" to "user_agent=dunno&window_width_points=&window_height_points=&os_name=android&ms=")).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("連線 ${r.code}")
            offset = 1; read(r)
        }
        if (!linked) throw IllegalStateException("沒有接上")
        Core.log("YouTube 接上了，廣告可以略過時會自動按")
    }

    private fun url() = "$base/bc/bind".toHttpUrl().newBuilder().addQueryParameter("name", NAME).addQueryParameter("loungeIdToken", token)
        .addQueryParameter("SID", sid).addQueryParameter("AID", "$last").addQueryParameter("gsessionid", gs).addQueryParameter("device", "REMOTE_CONTROL")
        .addQueryParameter("app", "youtube-desktop").addQueryParameter("VER", "8").addQueryParameter("v", "2")

    private fun listen() {
        while (run && linked) {
            http.newCall(Request.Builder().url(url().addQueryParameter("RID", "rpc").addQueryParameter("CI", "0").addQueryParameter("TYPE", "xmlhttp").build()).build()).execute().use { r ->
                if (!r.isSuccessful) { sid = ""; if (r.code == 401) token = ""; return }
                read(r)
            }
        }
    }

    /** The answer is a row of "length, then a JSON list"; a list may be spread over several lines. */
    private fun read(r: Response) {
        val src = r.body?.source() ?: return
        val b = StringBuilder()
        while (run || !linked) {
            val l = src.readUtf8Line() ?: break
            if (b.isEmpty() && l.trim().toIntOrNull() != null) continue
            b.append(l)
            val a = try { JSONArray(b.toString()) } catch (e: Exception) { if (b.length > 500_000) return; continue }
            b.setLength(0)
            for (i in 0 until a.length()) { val e = a.getJSONArray(i); last = e.getInt(0); event(e.getJSONArray(1)) }
        }
    }

    private fun event(e: JSONArray) {
        when (e.optString(0)) {
            "c" -> sid = e.getString(1)
            "S" -> gs = e.getString(1)
            "adPlaying", "onAdStateChange" -> if (p.ytSkip && e.optJSONObject(1)?.optString("isSkipEnabled") == "true") skip()
            "loungeScreenDisconnected" -> { sid = ""; gs = ""; token = ""; Core.log("電視的 YouTube 關了") }
        }
    }

    /** Presses "skip" on the advertisement; true when YouTube took the order. */
    fun skip(): Boolean {
        if (!linked) return false
        synchronized(this) { if (System.currentTimeMillis() - skipAt < 1500) return true; skipAt = System.currentTimeMillis() }
        val n = synchronized(this) { offset++ }
        return try {
            quick.newCall(Request.Builder().url(url().addQueryParameter("RID", "${n + 1}").build())
                .post(form("count" to "1", "ofs" to "$n", "req0__sc" to "skipAd")).build()).execute().use { r -> Core.log("略過廣告${if (r.isSuccessful) "" else "失敗 ${r.code}"}"); r.isSuccessful }
        } catch (e: Throwable) { Core.log("略過廣告失敗：${e.message}"); false }
    }
}
