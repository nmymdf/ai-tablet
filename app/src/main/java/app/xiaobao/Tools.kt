package app.xiaobao

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** What the assistant can do besides talking. Gemini picks one, the tablet carries it out. */
object Tools {
    @Volatile var videos = ""; private set         // the last list, for "play number three"
    @Volatile var videosAt = 0L; private set
    private fun f(name: String, about: String, vararg a: Triple<String, String, String>, need: Int = a.size) =
        JSONObject().put("name", name).put("description", about).also { o ->
            if (a.isNotEmpty()) o.put("parameters", JSONObject().put("type", "OBJECT")
                .put("properties", JSONObject().also { p -> a.forEach { (n, t, d) -> p.put(n, JSONObject().put("type", t).put("description", d)) } })
                .put("required", JSONArray().also { r -> a.take(need).forEach { r.put(it.first) } }))
        }
    private fun s(n: String, d: String) = Triple(n, "STRING", d)
    private fun n(n: String, d: String) = Triple(n, "NUMBER", d)

    fun declare(): JSONArray = JSONArray()
        .put(f("get_weather", "查任何地方現在的天氣和未來七天預報", s("place", "地名"), n("latitude", "該地緯度"), n("longitude", "該地經度")))
        .put(f("get_news", "查即時新聞。問某個題目、人物、國家或事件時填 query；只要頭條時填 topic",
            s("topic", "top 綜合頭條、taiwan 台灣、us 美國、world 全球、business 財經、tech 科技、sports 體育、health 健康、entertainment 娛樂、science 科學"),
            s("query", "搜尋的關鍵字；問外國的事可以用英文關鍵字，結果更多"), need = 1))
        .put(f("search_web", "上網查任何會變動或你不確定的事：商品價錢、油價、店家、營業時間、活動、比賽結果、現任人物等", s("query", "搜尋關鍵字")))
        .put(f("read_page", "打開搜尋或新聞結果裡的網址，讀文章內容，用來講得更詳細", s("url", "結果裡給的網址")))
        .put(f("get_price", "查股票、指數、匯率、黃金、原油、加密貨幣的最新價格", s("symbol",
            "Yahoo 財經代號。台股上市 2330.TW、上櫃 6488.TWO、台股大盤 ^TWII、美股 NVDA、道瓊 ^DJI、那斯達克 ^IXIC、標普 ^GSPC、日經 ^N225、美元換台幣 TWD=X、日圓換台幣 JPYTWD=X、比特幣 BTC-USD、國際金價 GC=F、原油 CL=F。台灣的金價（銀樓、黃金存摺）用 GOLD_TW")))
        .put(f("tv_power", "開電視或關電視", s("state", "on 或 off")))
        .put(f("tv_volume", "調電視音量", s("action", "set 調到指定數字、up 大聲、down 小聲、mute 靜音或取消靜音"),
            n("value", "set 時是 0 到 100；up、down 時是幾格，沒說就 3"), need = 1))
        .put(f("tv_key", "按電視遙控器的鍵。可以一次連按好幾下，例如往右選第三個就按 right 兩下再按 ok", s("key",
            "up、down、left、right、ok、back 返回上一頁、home 電視主畫面、pause 暫停或繼續播放、next 下一部、previous 上一部、rewind 倒轉、forward 快轉"),
            n("times", "按幾下，沒說就 1；要捲到下一頁可以按 down 三下"), need = 1))
        .put(f("tv_open_app", "在電視上打開 App", s("app", "netflix、youtube、appletv")))
        .put(f("tv_youtube_search", "在電視的 YouTube 搜尋，同時拿到有編號的影片清單。使用者說要看第幾個時，再用 tv_youtube_play", s("query", "要找的影片或歌")))
        .put(f("tv_youtube_play", "在電視上直接播放一部 YouTube 影片", s("video_id", "tv_youtube_search 結果裡的影片代號")))
        .put(f("tv_play_show", "在電視的 Netflix 或 Apple TV 直接打開一部電影、影集。使用者說看某部片、放某部劇時用；要的是 YouTube 影片或歌才用 tv_youtube_search", s("title", "片名，用他說的語言"), s("app", "netflix、appletv；沒說就填 any")))
        .put(f("tv_skip_ad", "略過廣告、略過片頭、略過前情提要，或按下畫面上出現的「下一集」「繼續看」"))
        .put(f("tv_seek", "把正在播的影片往前或往後跳，或跳到某個時間", n("seconds", "秒數；往回跳用負數"), s("from", "now 從現在算；start 從開頭算，例如從頭播就是 0")))
        .put(f("tv_status", "查電視開著沒、音量多少、YouTube 正在播什麼、有沒有定時"))
        .put(f("tv_timer", "定時開關電視，例如三十分鐘後關電視、十一點半關電視、取消定時", s("action", "off 關、on 開、cancel 取消"), n("minutes", "幾分鐘以後；用時刻就填 0"), s("at", "24 小時制時刻，例如 23:30；沒有就空白"), need = 1))
        .put(f("change_voice", "換你自己說話的聲音。使用者說換一個聲音、換男生或女生的聲音、換溫暖一點的聲音時用", s("voice", "next 下一種；male 男生；female 女生；或直接填 輕柔、溫婉、溫暖、清亮、年輕、柔順、男生 穩重、男生 柔和、男生 活潑")))
        .put(f("get_battery", "查這台平板自己還有多少電、有沒有在充電"))
        .put(f("battery_reminder_ok", "使用者對充電或拔線的提醒說知道了、等一下再說、不要再提醒時用，會安靜 30 分鐘"))
        .put(f("screen", "開或關這台平板自己的螢幕（不是電視）", s("state", "on 或 off")))
        .put(f("end_conversation", "使用者表示聊完了，結束這次對話"))

    fun label(name: String) = if (name.startsWith("tv_")) "正在操作電視…" else "正在查資料…"

    fun run(c: Context, name: String, a: JSONObject): JSONObject {
        fun done(t: String) = JSONObject().put("result", t)
        val tv = Tv.get(c)
        return try {
            when (name) {
                "get_weather" -> Info(c).weather(a.optString("place"), a.getDouble("latitude"), a.getDouble("longitude"))
                "get_news" -> Info(c).news(a.optString("topic"), a.optString("query"))
                "search_web" -> Info(c).search(a.getString("query"))
                "read_page" -> Info(c).page(a.getString("url"))
                "get_price" -> Info(c).price(a.getString("symbol"))
                "tv_power" -> done(tv.power(a.optString("state") != "off"))
                "tv_volume" -> when (val k = a.optString("action")) {
                    "set" -> done(tv.volume(a.optDouble("value", 20.0).toInt()))
                    "mute" -> { tv.key(Tv.MUTE); done("好了") }
                    else -> { tv.key(if (k == "down") Tv.SOFT else Tv.LOUD, a.optDouble("value", 3.0).toInt()); done("好了") }
                }
                "tv_key" -> {
                    val k = mapOf("up" to Tv.UP, "down" to Tv.DOWN, "left" to Tv.LEFT, "right" to Tv.RIGHT, "ok" to Tv.OK, "back" to Tv.BACK, "home" to Tv.HOME,
                        "pause" to Tv.PAUSE, "next" to Tv.NEXT, "previous" to Tv.PREV, "rewind" to Tv.REW, "forward" to Tv.FWD)[a.optString("key")]
                        ?: throw IllegalStateException("沒有這個鍵")
                    tv.key(k, a.optDouble("times", 1.0).toInt()); done("好了")
                }
                "tv_play_show" -> { val x = Info(c).show(a.getString("title"), a.optString("app")); tv.open(x.link); Core.log("打開 ${x.app}：${x.name} ${x.link}"); done("已經在電視的 ${x.app} 打開《${x.name}》。只說片名就好") }
                "tv_seek" -> {
                    val sec = a.optDouble("seconds", 0.0); val start = a.optString("from") == "start"
                    if (Yt.get(c).seek(sec, start)) done("好了") else if (start) throw IllegalStateException("只有連接過的 YouTube 才能跳到指定時間")
                    else { tv.key(if (sec < 0) Tv.REW else Tv.FWD, Math.round(Math.abs(sec) / 10).toInt().coerceIn(1, 15)); done("好了") }
                }
                "tv_status" -> done(listOf(tv.status(), Yt.get(c).playing(), TvTimer.text(c)).filter { it.isNotBlank() }.joinToString("；"))
                "tv_timer" -> done(TvTimer.set(c, a.optString("action"), a.optDouble("minutes", 0.0), a.optString("at")))
                "tv_skip_ad" -> { if (!Yt.get(c).skip()) tv.key(Tv.OK); done("好了") }
                "tv_open_app" -> { tv.app(a.optString("app")); done("已經叫電視打開") }
                "tv_youtube_search" -> {
                    val q = a.getString("query")
                    tv.youtube(q)
                    fun list() = try { Info(c).videos(q) } catch (e: Throwable) { JSONArray() }
                    val v = list().let { if (it.length() > 0) it else list() }
                    if (v.length() > 0) { videos = v.toString(); videosAt = System.currentTimeMillis() }
                    JSONObject().put("result", "電視已打開 YouTube 搜尋").put("影片", v)
                        .put("說明", if (v.length() > 0) "簡短唸出前四個影片的編號和名稱，問要看第幾個；電視畫面上的順序可能和這份清單不同，播放時以這份清單為準" else "沒有清單，請使用者看電視，用 tv_key 幫忙選")
                }
                "get_battery" -> done("平板電量 " + Power.text())
                "battery_reminder_ok" -> done(if (Power.snooze()) "三十分鐘內不再提醒" else "現在沒有充電提醒")
                "screen" -> { val off = a.optString("state") == "off"; Core.onDark?.invoke(off); done(if (off) "螢幕關了" else "螢幕開了") }
                "tv_youtube_play" -> { tv.video(a.getString("video_id")); done("已經叫電視播放") }
                else -> done("ok")
            }
        } catch (e: Throwable) {
            Core.log("$name 失敗：${e.message}")
            JSONObject().put("error", e.message ?: "失敗")
        }
    }
}
