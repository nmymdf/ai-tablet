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
    val voices = listOf("輕柔" to "Achernar", "溫婉" to "Vindemiatrix", "溫暖" to "Sulafat", "清亮" to "Aoede",
        "年輕" to "Leda", "柔順" to "Despina", "導航" to "Erinome", "俐落" to "Kore", "開朗" to "Zephyr")
    /** Clear and brisk, like a car navigator. */
    fun brisk(v: String) = v in setOf("Erinome", "Kore", "Zephyr")

    /** "Another voice" takes the next one; a name takes that one. */
    fun change(c: Context, which: String, en: Boolean): String {
        val p = Prefs(c); val now = if (en) p.voiceEn else p.voice
        val i = voices.indexOfFirst { it.second == now }
        val n = voices.indexOfFirst { which.contains(it.first) }.takeIf { it >= 0 } ?: (i + 1) % voices.size
        if (en) p.voiceEn = voices[n].second else p.voice = voices[n].second
        Core.log("換聲音：${voices[n].first}"); prepare(c)
        return voices[n].first
    }
    fun name(v: String) = voices.firstOrNull { it.second == v }?.first ?: v
    private val lines = mapOf("here1" to "我在！", "here3" to "我在呢！", "ack1" to "嗯，好了。", "ack2" to "完成。", "ack3" to "收到。", "sorry" to "連不上網路了，看一下螢幕。",
        "low" to "我快沒電了，幫我插個電吧。", "low10" to "電只剩一點點了，快幫我插電。", "full" to "電充得差不多了，可以拔線囉。")
    private val linesEn = mapOf("here1" to "I'm here!", "here3" to "I'm listening!", "ack1" to "Done.", "ack2" to "Got it.", "ack3" to "All set.", "sorry" to "I can't reach the internet right now.")
    private var turn = 0
    @Volatile private var busy = false
    @Volatile private var pause = 0L          // after a failure, do not ask again at once

    private fun file(c: Context, en: Boolean, id: String) = Prefs(c).let { File(c.filesDir, if (en) "say5_en_${it.voiceEn}_$id.pcm" else "say5_${it.voice}_$id.pcm") }
    private fun lines(en: Boolean) = if (en) linesEn else lines
    private fun missing(c: Context, en: Boolean) = lines(en).filter { !file(c, en, it.key).exists() }

    fun play(c: Context, player: Player, id: String, en: Boolean = Core.en) {
        if (id == "here" && Prefs(c).bell) { val w = c.resources.openRawResource(R.raw.chime).use { it.readBytes() }; player.clip(w.copyOfRange(44, w.size)); return }
        if (id == "rest") { player.clip(c.resources.openRawResource(R.raw.rest).use { it.readBytes() }.let { it.copyOfRange(44, it.size) }); return }
        // 我在 most often, the others in between, never the same twice in a row
        val order = if (id == "here") listOf("here1", "here1", "here3") else if (id == "ack") listOf("ack1", "ack2", "ack3") else listOf(id)
        val f = order.indices.map { file(c, en, order[(turn + it) % order.size]) }.firstOrNull { it.exists() }
        if (id == "here" || id == "ack") turn++
        if (f == null && id == "ack") return
        if (f != null) { player.clip(f.readBytes()); if (id == "here" && missing(c, en).isNotEmpty()) prepare(c); return }
        val wav = c.resources.openRawResource(if (id == "sorry") R.raw.sorry else R.raw.chime).use { it.readBytes() }
        player.clip(wav.copyOfRange(44, wav.size))          // a soft bell until the voice is ready
        prepare(c)
    }

    /** Says the greeting anew, because the last one did not sound nice. */
    fun again(c: Context, en: Boolean) { listOf("here1", "here3").forEach { file(c, en, it).delete() }; pause = 0L }
    fun prepare(c: Context, done: ((Boolean) -> Unit)? = null) {
        val p = Prefs(c)
        if (p.key.isBlank() || busy || (done == null && System.currentTimeMillis() < pause)) { done?.invoke(false); return }
        if (missing(c, false).isEmpty() && missing(c, true).isEmpty()) { done?.invoke(true); return }
        busy = true
        c.filesDir.listFiles()?.filter { it.name.startsWith("say_") || it.name.startsWith("say3_") || it.name.startsWith("say4_") }?.forEach { it.delete() }     // the old greeting
        Thread {
            var ok = true
            try {
                val chat = try { if (p.model.isNotBlank()) p.model else if (BuildConfig.HOOKS && p.ws.isNotBlank()) "test-live" else Live.models(c, p.key).firstOrNull() } catch (e: Throwable) { null }
                for (en in listOf(false, true)) {
                    val voice = if (en) p.voiceEn else p.voice
                    if (chat != null && missing(c, en).isNotEmpty())
                        try { live(c, p, chat, voice, en, missing(c, en).toList()) { id, b -> file(c, en, id).writeBytes(trim(b)) } } catch (e: Throwable) { Core.log("語音（對話）：${e.message?.take(90)}") }
                    val left = missing(c, en)
                    if (left.isEmpty()) continue
                    if (left.size < 3 && left.keys.all { it.startsWith("here") || it.startsWith("ack") } && !left.containsKey("here1")) continue         // enough to alternate with
                    val found = try { ttsModels(c, p.key) } catch (e: Throwable) { emptyList() }
                    val models = (listOf(p.ttsModel) + found + "gemini-2.5-flash-preview-tts").filter { it.isNotBlank() }.distinct().take(5)
                    for ((id, text) in left) {
                        var b: ByteArray? = null
                        for (m in models) {
                            try { b = tts(c, p.key, m, voice, text); p.ttsModel = m; break }
                            catch (e: Throwable) { Core.log("語音 $m 不行：${e.message?.take(90)}") }
                        }
                        if (b == null) { ok = false; break }
                        file(c, en, id).writeBytes(trim(b))
                    }
                }
                Core.log(if (ok) "「我在」的新聲音準備好了" else "「我在」先用鈴聲代替")
            } catch (e: Throwable) { ok = false; Core.log("準備語音出錯：$e") }
            finally { busy = false; if (!ok || missing(c, false).isNotEmpty() || missing(c, true).isNotEmpty()) pause = System.currentTimeMillis() + 10 * 60_000; done?.invoke(ok) }
        }.also { it.isDaemon = true }.start()
    }

    private fun bare(t: String) = t.filter { it.isLetterOrDigit() }

    /** Has the conversation voice say the sentences one by one, and keeps those that it said exactly. */
    private fun live(c: Context, p: Prefs, model: String, voice: String, en: Boolean, all: List<Pair<String, String>>, keep: (String, ByteArray) -> Unit) {
        val out = ByteArrayOutputStream(); var n = 0; val said = StringBuilder(); val end = LinkedBlockingQueue<String>()
        val ws = Core.http(c).newWebSocket(Request.Builder().url(Live.url(p)).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) {
                w.send(JSONObject().put("setup", JSONObject().put("model", "models/$model")
                    .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                        .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", if (en)
                        "You are a voice actor. The user gives you one line. Say exactly that line in natural American English, bright, friendly and cheerful, like answering a family member in the next room. Normal loudness, never a whisper. Never add a word, never answer it." else
                        "你是配音員。使用者給你一句話，你就用台灣國語，把那句話一字不差地唸出來。語氣自然、明亮、親切，像家人在隔壁房間輕快地應一聲；正常音量，不要氣音，不要壓低聲音，不要拖長。只唸那句話，不要加任何字。"))))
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
                        val same = a.isEmpty() || (kotlin.math.abs(a.length - b.length) <= (if (en) 4 else 1) && a.take(1).equals(b.take(1), true))
                        if (z > 7200 && z < 48000 * (if (b.length > 6) 7 else 4) && same) keep(id, out.toByteArray()) else Core.log("「$text」唸成「$said」，不用")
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

    /** Keeps only the spoken part: no silence, no stray sound before or after it, and soft edges so that nothing crackles. */
    private fun trim(raw: ByteArray): ByteArray {
        val b = if (raw.size > 44 && raw[0] == 'R'.code.toByte() && raw[1] == 'I'.code.toByte()) raw.copyOfRange(44, raw.size) else raw
        val x = ShortArray(b.size / 2) { ((b[it * 2].toInt() and 255) or (b[it * 2 + 1].toInt() shl 8)).toShort() }
        val f = 240                                                   // 10 ms
        val e = DoubleArray(x.size / f) { i -> var s = 0.0; for (j in i * f until i * f + f) s += x[j].toDouble() * x[j]; kotlin.math.sqrt(s / f) }
        if (e.isEmpty()) return b
        val on = maxOf(60.0, e.maxOrNull()!! * 0.05)
        // stretches of sound; pauses under 0.3 s belong to the sentence
        val parts = ArrayList<IntArray>()
        for (i in e.indices) if (e[i] > on) { if (parts.isEmpty() || i - parts.last()[1] > 30) parts.add(intArrayOf(i, i)) else parts.last()[1] = i }
        // a click is short or weak beside the speech
        fun power(q: IntArray): Double { var s = 0.0; for (i in q[0]..q[1]) s += e[i]; return s }
        val best = parts.maxOfOrNull { power(it) } ?: return b
        val good = parts.filter { it[1] - it[0] >= 6 && power(it) > best * 0.15 }
        if (good.isEmpty()) return b
        val a = maxOf(0, (good.first()[0] - 4) * f); val z = minOf(x.size, (good.last()[1] + 9) * f)
        val y = x.copyOfRange(a, z)
        val up = minOf(480, y.size / 4); val down = minOf(1440, y.size / 4)
        for (i in 0 until up) y[i] = (y[i] * i / up).toShort()
        for (i in 0 until down) y[y.size - 1 - i] = (y[y.size - 1 - i] * i / down).toShort()
        return ByteArray(y.size * 2) { (y[it / 2].toInt() shr (8 * (it and 1))).toByte() }
    }
}
