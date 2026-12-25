package app.xiaobao

import android.content.Context
import android.util.Base64
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One conversation with Gemini over its realtime voice connection. */
class Live(private val c: Context, private val player: Player, private val onFail: (String) -> Unit) {
    private val p = Prefs(c)
    private val http = Core.http(c)
    private val pending = ArrayDeque<ByteArray>()     // what was said while still connecting
    @Volatile private var ws: WebSocket? = null
    @Volatile var ready = false; private set
    @Volatile private var closed = false
    @Volatile private var gen = 0
    @Volatile var lastUser = 0L; private set          // when the user's words last arrived
    @Volatile var lastModel = 0L; private set
    @Volatile var wantsEnd = false; private set
    private val tries = ArrayDeque<Pair<String, Boolean>>()
    private val t0 = System.currentTimeMillis()

    fun start() = Thread {
        try {
            val saved = p.model
            val list = if (saved.isNotBlank()) listOf(saved) else discover()
            if (list.isEmpty()) throw IllegalStateException("這組金鑰找不到即時語音模型")
            queue(list)
            next()
        } catch (e: Throwable) { fail(friendly(e.message ?: e.javaClass.simpleName)) }
    }.also { it.isDaemon = true }.start()

    private fun queue(list: List<String>) = list.take(3).forEach {
        if (p.search) tries.add(it to true)
        tries.add(it to false)
    }

    @Synchronized private fun next() {
        if (closed) return
        val (model, search) = tries.removeFirst()
        val g = ++gen
        ready = false
        val base = if (BuildConfig.HOOKS && p.ws.isNotBlank()) p.ws else
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        Core.log("連線 $model${if (search) "（可上網查）" else ""}")
        ws = http.newWebSocket(Request.Builder().url("$base?key=${p.key}").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (g == gen) webSocket.send(setup(model, search).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) { if (g == gen) handle(text, model, search) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { if (g == gen) handle(bytes.utf8(), model, search) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null); if (g == gen) broke("$code $reason")
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (g == gen) broke("${response?.code ?: ""} ${t.message ?: t.javaClass.simpleName}")
            }
        })
        Core.main.postDelayed({ if (g == gen && !ready && !closed) Thread { broke("timeout") }.start() }, 12_000)
    }

    @Synchronized private fun broke(why: String) {
        if (closed) return
        gen++
        try { ws?.cancel() } catch (e: Throwable) {}
        Core.log("連線中斷：$why")
        val low = why.lowercase()
        val hopeless = listOf("api key", "api_key", "unable to resolve", "timeout", "failed to connect", "certif", "trust anchor").any { low.contains(it) }
        if (!ready && !hopeless) {
            if (tries.isNotEmpty()) { next(); return }
            if (p.model.isNotBlank()) {               // the remembered model may have been retired
                p.model = ""
                try { queue(discover()) } catch (e: Throwable) {}
                if (tries.isNotEmpty()) { next(); return }
            }
        }
        fail(friendly(why))
    }

    private fun friendly(m: String): String {
        val low = m.lowercase()
        return when {
            low.contains("quota") || low.contains("exhausted") || low.contains("429") -> "今天的免費額度用完了，請明天再試"
            low.contains("api key") || low.contains("api_key") || low.contains("403") || low.contains("permission") -> "Gemini 金鑰不對，請到設定重新輸入"
            low.contains("certif") || low.contains("trust anchor") || low.contains("ssl") -> "安全連線失敗，請檢查平板的日期時間對不對"
            low.contains("resolve") || low.contains("connect") || low.contains("timeout") || low.contains("network") -> "連不上網路，請檢查 WiFi"
            else -> "連線失敗：$m"
        }
    }

    private fun fail(m: String) { if (!closed) { close(); onFail(m) } }

    private fun setup(model: String, search: Boolean): JSONObject {
        val now = SimpleDateFormat("yyyy年M月d日 EEEE HH:mm", Locale.TAIWAN).format(Date())
        val sys = """
            你叫「小寶」，是放在家裡平板上的語音助手，個性親切、有耐心。現在是 $now，使用者住在${p.place.ifBlank { "台灣" }}。
            用使用者說的語言回答：他說中文，你就用台灣習慣的國語和繁體中文；他說英文或要求練英文，你就全程用自然的英文。
            回答要口語、簡短，通常一到三句話，因為是用聽的。不要念出網址、符號或條列編號。他要你講詳細一點，再多講。
            不確定的事就說不確定，不要編造。天氣、新聞這類即時的事${if (search) "請先上網查再回答" else "你目前查不到，要老實說"}。
            看病、吃藥、法律、金錢的事，給一般資訊，並提醒他問專業的人。
            目前這個版本還不能控制電視。他要你開關電視或調音量時，告訴他下一版才有這個功能。
            他說「沒事了」「再見」「不用了」這類結束的話時，簡短道別，並呼叫 end_conversation。
        """.trimIndent()
        val tools = JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().put(
            JSONObject().put("name", "end_conversation").put("description", "使用者表示聊完了，結束這次對話"))))
        if (search) tools.put(JSONObject().put("googleSearch", JSONObject()))
        return JSONObject().put("setup", JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig",
                    JSONObject().put("voiceName", if (p.female) "Aoede" else "Puck")))))
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("tools", tools)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject()))
    }

    private fun handle(raw: String, model: String, search: Boolean) {
        val o = try { JSONObject(raw) } catch (e: Exception) { return }
        if (o.has("setupComplete")) {
            p.model = model; p.search = search
            Core.log("連線成功，花了 ${(System.currentTimeMillis() - t0) / 100 / 10.0} 秒")
            synchronized(pending) {
                while (pending.isNotEmpty()) push(pending.removeFirst())
                ready = true
            }
            return
        }
        o.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { a ->
            val out = JSONArray()
            for (i in 0 until a.length()) {
                val f = a.getJSONObject(i)
                if (f.optString("name") == "end_conversation") wantsEnd = true
                out.put(JSONObject().put("id", f.optString("id")).put("name", f.optString("name"))
                    .put("response", JSONObject().put("result", "ok")))
            }
            ws?.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", out)).toString())
        }
        val sc = o.optJSONObject("serverContent") ?: return
        if (sc.optBoolean("interrupted")) player.stop()
        sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
            lastUser = System.currentTimeMillis(); Core.say(true, it)
        }
        sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { a ->
            for (i in 0 until a.length()) {
                val d = a.getJSONObject(i).optJSONObject("inlineData")?.optString("data") ?: continue
                lastModel = System.currentTimeMillis()
                player.play(Base64.decode(d, Base64.DEFAULT))
            }
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { Core.say(false, it) }
        if (sc.optBoolean("turnComplete")) Core.endTurn()
    }

    private fun push(pcm: ByteArray) {
        ws?.send(JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject()
            .put("mimeType", "audio/pcm;rate=16000")
            .put("data", Base64.encodeToString(pcm, Base64.NO_WRAP)))).toString())
    }

    fun audio(pcm: ByteArray) {
        if (closed) return
        synchronized(pending) {
            if (ready) push(pcm) else { pending.add(pcm); while (pending.size > 300) pending.removeFirst() }
        }
    }

    fun close() {
        if (closed) return
        closed = true; gen++
        try { if (ws?.close(1000, "bye") != true) ws?.cancel() } catch (e: Throwable) {}
    }

    /** Models of this key that support realtime voice, best first. */
    private fun discover(): List<String> {
        if (BuildConfig.HOOKS && p.ws.isNotBlank()) return listOf("test-live")
        return models(c, p.key)
    }

    companion object {
        fun models(c: Context, key: String): List<String> {
            val http = Core.http(c).newBuilder().readTimeout(15, TimeUnit.SECONDS).build()
            val body = http.newCall(Request.Builder().header("x-goog-api-key", key)
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200").build()).execute().use { r ->
                val s = r.body?.string() ?: ""
                if (!r.isSuccessful) throw IllegalStateException(
                    (try { JSONObject(s).getJSONObject("error").getString("message") } catch (e: Exception) { "" }) + " ${r.code}")
                s
            }
            val a = JSONObject(body).optJSONArray("models") ?: return emptyList()
            val num = Regex("(\\d+(?:\\.\\d+)?)")
            val found = ArrayList<Pair<Double, String>>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val m = o.optJSONArray("supportedGenerationMethods") ?: continue
                if ((0 until m.length()).none { m.getString(it) == "bidiGenerateContent" }) continue
                val n = o.getString("name").removePrefix("models/")
                var s = num.find(n)?.value?.toDoubleOrNull() ?: 0.0
                if (n.contains("native-audio") || n.contains("live")) s += 100
                if (n.contains("preview") || n.contains("exp")) s -= 0.5
                if (n.contains("thinking") || n.contains("extended")) s -= 3
                if (n.contains("translate")) s -= 200
                found.add(s to n)
            }
            return found.sortedByDescending { it.first }.map { it.second }
        }
    }
}
