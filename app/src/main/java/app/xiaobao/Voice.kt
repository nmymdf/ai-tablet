package app.xiaobao

import android.content.Context
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * The short fixed sentences, spoken once by Gemini and then kept on the tablet so that they come at once.
 * The conversation voice is asked first (same person, warm tone), then the reading voice; until then a soft bell.
 */
object Voice {
    val voices = listOf("輕柔" to "Achernar", "溫婉" to "Vindemiatrix", "溫暖" to "Sulafat", "清亮" to "Aoede", "男聲" to "Charon")
    private val lines = mapOf("here1" to "我在。", "here2" to "在。", "here3" to "我在呢。", "here4" to "嗯？", "sorry" to "連不上網路了，看一下螢幕。")
    private var turn = 0
    @Volatile private var busy = false
    @Volatile private var pause = 0L          // after a failure, do not ask again at once

    private fun file(c: Context, voice: String, id: String) = File(c.filesDir, "say3_${voice}_$id.pcm")

    fun has(c: Context) = file(c, Prefs(c).voice, "here1").exists()

    fun play(c: Context, player: Player, id: String) {
        // 我在 most often, the others in between, never the same twice in a row
        val order = if (id == "here") listOf("here1", "here2", "here1", "here3", "here1", "here4") else listOf(id)
        val f = order.indices.map { file(c, Prefs(c).voice, order[(turn + it) % order.size]) }.firstOrNull { it.exists() }
        if (id == "here") turn++
        if (f != null) { player.clip(f.readBytes()); if (id == "here" && lines.keys.any { !file(c, Prefs(c).voice, it).exists() }) prepare(c); return }
        val wav = c.resources.openRawResource(if (id == "here") R.raw.chime else R.raw.sorry).use { it.readBytes() }
        player.clip(wav.copyOfRange(44, wav.size))          // a soft bell until the voice is ready
        prepare(c)
    }

    fun prepare(c: Context, done: ((Boolean) -> Unit)? = null) {
        val p = Prefs(c)
        if (p.key.isBlank() || busy || (done == null && System.currentTimeMillis() < pause)) { done?.invoke(false); return }
        val voice = p.voice
        val todo = lines.filter { !file(c, voice, it.key).exists() }
        if (todo.isEmpty()) { done?.invoke(true); return }
        busy = true
        c.filesDir.listFiles()?.filter { it.name.startsWith("say_") }?.forEach { it.delete() }     // the old greeting
        Thread {
            var ok = true
            try {
                val chat = try { if (p.model.isNotBlank()) p.model else if (BuildConfig.HOOKS && p.ws.isNotBlank()) "test-live" else Live.models(c, p.key).firstOrNull() } catch (e: Throwable) { null }
                val left = if (chat == null) todo else {
                    try { live(c, p, chat, voice, todo.toList()) { id, b -> file(c, voice, id).writeBytes(trim(b)) } } catch (e: Throwable) { Core.log("語音（對話）：${e.message?.take(90)}") }
                    todo.filter { !file(c, voice, it.key).exists() }
                }
                if (left.isEmpty()) { Core.log("「我在」的新聲音準備好了"); return@Thread }
                val found = try { ttsModels(c, p.key) } catch (e: Throwable) { emptyList() }
                val models = (listOf(p.ttsModel) + found + "gemini-2.5-flash-preview-tts").filter { it.isNotBlank() }.distinct().take(5)
                for ((id, text) in left) {
                    var b: ByteArray? = null
                    for (m in models) {
                        try { b = tts(c, p.key, m, voice, text); p.ttsModel = m; break }
                        catch (e: Throwable) { Core.log("語音 $m 不行：${e.message?.take(90)}") }
                    }
                    if (b == null) { ok = false; break }
                    file(c, voice, id).writeBytes(trim(b))
                }
                Core.log(if (ok) "「我在」的新聲音準備好了" else "「我在」先用鈴聲代替")
            } catch (e: Throwable) { ok = false; Core.log("準備語音出錯：$e") }
            finally { busy = false; if (!ok) pause = System.currentTimeMillis() + 10 * 60_000; done?.invoke(ok) }
        }.also { it.isDaemon = true }.start()
    }

    private fun bare(t: String) = t.filter { it.isLetterOrDigit() }

    /** Has the conversation voice say the sentences one by one, and keeps those that it said exactly. */
    private fun live(c: Context, p: Prefs, model: String, voice: String, all: List<Pair<String, String>>, keep: (String, ByteArray) -> Unit) {
        val out = ByteArrayOutputStream(); var n = 0; val said = StringBuilder(); val end = LinkedBlockingQueue<String>()
        val ws = Core.http(c).newWebSocket(Request.Builder().url(Live.url(p)).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) {
                w.send(JSONObject().put("setup", JSONObject().put("model", "models/$model")
                    .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                        .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                        "你是配音員。使用者給你一句話，你就用台灣國語、非常輕柔溫暖、帶著微笑、像在耳邊輕聲說話的語氣，把那句話一字不差地唸出來。只唸那句話，不要加任何字。"))))
                    .put("outputAudioTranscription", JSONObject())).toString())
            }
            private fun got(s: String) {
                try {
                    val o = JSONObject(s)
                    if (o.has("setupComplete")) ws(all[0].second)
                    val sc = o.optJSONObject("serverContent") ?: return
                    sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { a ->
                        for (i in 0 until a.length()) a.getJSONObject(i).optJSONObject("inlineData")?.optString("data")?.let { out.write(Base64.decode(it, Base64.DEFAULT)) }
                    }
                    sc.optJSONObject("outputTranscription")?.optString("text")?.let { said.append(it) }
                    if (sc.optBoolean("turnComplete")) {
                        val (id, text) = all[n]; val a = bare(said.toString()); val b = bare(text); val z = out.size()
                        // the transcript may come in simplified characters, so length and beginning are compared
                        val same = a.isEmpty() || (kotlin.math.abs(a.length - b.length) <= 1 && a.take(1) == b.take(1))
                        if (z > 7200 && z < 48000 * (if (b.length > 4) 7 else 4) && same) keep(id, out.toByteArray()) else Core.log("「$text」唸成「$said」，不用")
                        out.reset(); said.setLength(0); n++
                        if (n < all.size) ws(all[n].second) else end.offer("")
                    }
                } catch (e: Throwable) { end.offer("$e") }
            }
            private var me: WebSocket? = null
            private fun ws(t: String) { me?.send(JSONObject().put("realtimeInput", JSONObject().put("text", t)).toString()) }
            override fun onMessage(w: WebSocket, t: String) { me = w; got(t) }
            override fun onMessage(w: WebSocket, b: ByteString) { me = w; got(b.utf8()) }
            override fun onClosing(w: WebSocket, code: Int, reason: String) { w.close(1000, null); end.offer("$code $reason") }
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) { end.offer("${r?.code ?: ""} ${t.message}") }
        })
        val why = end.poll(45, TimeUnit.SECONDS) ?: "太久沒有回應"
        ws.close(1000, null)
        if (why.isNotEmpty()) throw IllegalStateException(why)
    }

    private const val API = "https://generativelanguage.googleapis.com/v1beta/models"

    private fun tts(c: Context, key: String, model: String, voice: String, text: String): ByteArray {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
        val h = Core.http(c).newBuilder().readTimeout(40, TimeUnit.SECONDS).build()
        h.newCall(Request.Builder().url("$API/$model:generateContent").header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute().use { r ->
            val s = r.body?.string() ?: ""
            if (!r.isSuccessful) throw IllegalStateException("${r.code} ${s.take(200)}")
            val parts = JSONObject(s).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            for (i in 0 until parts.length()) {
                val d = parts.getJSONObject(i).optJSONObject("inlineData")?.optString("data") ?: ""
                if (d.isNotBlank()) return Base64.decode(d, Base64.DEFAULT)
            }
            throw IllegalStateException("沒有聲音")
        }
    }

    private fun ttsModels(c: Context, key: String): List<String> {
        val h = Core.http(c).newBuilder().readTimeout(15, TimeUnit.SECONDS).build()
        val s = h.newCall(Request.Builder().url("$API?pageSize=200").header("x-goog-api-key", key).build()).execute().use { it.body?.string() ?: "" }
        val a = JSONObject(s).optJSONArray("models") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).getString("name").removePrefix("models/") }
            .filter { it.contains("tts") && !it.contains("live") }.sortedDescending()
    }

    /** Cuts the silence before and after, so the answer comes at once. */
    private fun trim(b: ByteArray): ByteArray {
        val n = b.size / 2
        fun v(i: Int) = abs(((b[i * 2].toInt() and 255) or (b[i * 2 + 1].toInt() shl 8)).toShort().toInt())
        var a = 0; while (a < n && v(a) < 260) a++
        var z = n - 1; while (z > a && v(z) < 160) z--
        a = maxOf(0, a - 720); z = minOf(n, z + 2400)
        return if (z > a) b.copyOfRange(a * 2, z * 2) else b
    }
}
