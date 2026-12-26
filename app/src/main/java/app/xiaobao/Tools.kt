package app.xiaobao

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** What the assistant can do besides talking. Gemini picks one, the tablet carries it out. */
object Tools {
    @Volatile var videos = ""; private set         // the last list, for "play number three"
    @Volatile var videosAt = 0L; private set
    /** The numbered list that was read out last: name and what to open. */
    private class Pick(val name: String, val link: String, val video: Boolean)
    @Volatile private var picks: List<Pick> = emptyList()
    private fun keep(list: List<Pick>, shown: List<String>) {
        picks = list; videos = list.mapIndexed { i, p -> "${i + 1} ${p.name}" }.joinToString("；"); videosAt = System.currentTimeMillis()
        // large on the screen as well, so that nobody has to remember the numbers
        Core.endTurn(); Core.say(false, shown.take(6).joinToString("\n")); Core.endTurn()
    }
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
        .put(f("tv_open_app", "在電視上打開 App", s("app", "netflix、youtube、appletv、disney")))
        .put(f("tv_find_films", "照條件找電影或影集：誰演的、誰導的、某人最好的片、老片、年代、題材、國家、得獎片、類似某部片的。你先想出最符合的 10 到 14 部，再用這個工具查台灣的 Netflix 和 Apple TV 哪些真的看得到，會回傳有編號的清單。他說換一批，就換另外 10 部再查",
            s("titles", "用分號隔開，每部寫成 台灣片名|英文或原文片名|年份，例如 阿甘正傳|Forrest Gump|1994；羅馬假期|Roman Holiday|1953"), s("app", "netflix、appletv；沒說就 any")))
        .put(f("tv_youtube_search", "在 YouTube 找影片、歌、老電影，拿到有編號的清單，電視也會打開搜尋畫面", s("query", "要找的內容；找老電影時寫中文片名、英文片名和演員，例如 摩登時代 Modern Times 卓別林"),
            s("length", "long 只要標題寫明是完整版的，找電影時用；any 不限"), need = 1))
        .put(f("tv_play_number", "播放剛才清單裡的第幾個，電影和 YouTube 都用這個", n("number", "編號")))
        .put(f("tv_pick_on_screen", "選電視畫面上看到的第幾個影片或圖片並播放。他明確說「電視上」「螢幕裡」「第幾行」時才用；一般說放第幾個，用 tv_play_number", n("number", "第幾個，由左到右、由上到下數；說的是第幾行第幾個時填 0"), n("row", "第幾行，沒說填 0"), n("place", "那一行的第幾個，沒說填 0"), need = 1))
        .put(f("tv_columns", "記住電視畫面一行有幾個", n("count", "一行幾個")))
        .put(f("tv_youtube_play", "在電視上直接播放一部 YouTube 影片", s("video_id", "影片代號")))
        .put(f("tv_netflix_profile", "電視出現 Netflix 的「誰在觀看」時，選第幾個使用者。他說用我的帳號、用某人的帳號、我是某某時用", n("number", "第幾個，從 1 算；照記住的名單換算")))
        .put(f("remember_profiles", "記住 Netflix 每個使用者的順序和名字", s("list", "完整名單，寫成 1 我；2 媽媽；3 Jay 這樣，沒提到的照舊名單保留")))
        .put(f("remember_taste", "記住他看片的喜好，例如不看恐怖片、不要某個國家的片、喜歡某位演員。以後找片都會照著", s("text", "一句簡短的喜好；clear 時留空白"), s("action", "add 記住、clear 全部忘掉")))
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

    // the same order again within seconds comes from the model, not from him: the TV would jump about or start the film anew
    private val lately = HashMap<String, Long>()
    private fun again(name: String, a: JSONObject): Boolean {
        val span = when (name) { "tv_key" -> 3_000L; "tv_play_number", "tv_play_show", "tv_open_app", "tv_netflix_profile", "tv_youtube_play", "tv_pick_on_screen" -> 8_000L; else -> return false }
        val k = name + a.keys().asSequence().toList().sorted().joinToString { it + "=" + a.opt(it) }; val now = android.os.SystemClock.elapsedRealtime()
        synchronized(lately) { val t = lately.put(k, now); return t != null && now - t < span }
    }

    fun run(c: Context, name: String, a: JSONObject): JSONObject {
        if (again(name, a)) { Core.log("$name 剛做過，不重複"); return JSONObject().put("result", "這個剛剛已經做好了，不要再呼叫，也不用再說") }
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
                "tv_play_show" -> {
                    val t = a.getString("title"); val app = a.optString("app")
                    val f = try { Info(c).films(listOf(t), app).firstOrNull() } catch (e: Throwable) { Core.log("片單資料庫：${e.message}"); null }
                    val x = try { Info(c).show(t, app) } catch (e: Throwable) { if (f == null) throw e; null }
                    // the search knows the page by its Taiwanese name, the database knows whether it costs anything
                    val link = x?.link ?: f!!.link; val name = x?.name ?: f!!.name; val where = x?.app ?: f!!.app
                    tv.open(link); Core.log("打開 $where：$name $link")
                    done("已經在電視的 $where 打開《$name》${if (f != null && f.app == where && f.cost.startsWith("要付錢")) "，這部${f.cost}，請提醒他" else ""}。只說片名就好")
                }
                "tv_find_films" -> {
                    val want = a.getString("titles").split("；", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }
                    val got = Info(c).films(want, a.optString("app")).sortedBy { it.cost.startsWith("要付錢") }
                    if (got.isEmpty()) return done("這些在台灣的 Netflix 和 Apple TV 都看不到。可以換別的片名再查一次；老片可以問他要不要改用 YouTube 找完整版")
                    keep(got.map { Pick(it.name, it.link, false) }, got.mapIndexed { i, x -> "${i + 1}　${x.name}（${x.year}）${x.app}${if (x.cost.startsWith("要付錢")) "，" + x.cost.removePrefix("要付錢，") else ""}" })
                    JSONObject().put("清單", JSONArray().also { l -> got.forEachIndexed { i, x -> l.put(JSONObject().put("編號", i + 1).put("片名", x.name).put("年份", x.year).put("在哪", x.app).put("費用", x.cost).put("評分", x.score)) } })
                        .put("說明", "只唸前四部的編號和片名，要付錢的說一聲多少錢，然後問要看第幾部。清單已經顯示在平板上")
                }
                "tv_play_number" -> {
                    val i = a.optDouble("number", 0.0).toInt()
                    val x = picks.getOrNull(i - 1) ?: throw IllegalStateException(if (picks.isEmpty()) "現在沒有清單，要先找片" else "清單只有 ${picks.size} 個")
                    if (x.video) tv.video(x.link) else tv.open(x.link)
                    Core.log("播放第 $i 個：${x.name}"); done("好了")
                }
                "tv_pick_on_screen" -> {
                    val w = Prefs(c).columns; val i = a.optDouble("number", 0.0).toInt(); val r = a.optDouble("row", 0.0).toInt(); val k = a.optDouble("place", 0.0).toInt()
                    val at = if (r > 0) (r - 1) to (maxOf(1, k) - 1) else if (i > 0) (i - 1) / w to (i - 1) % w else throw IllegalStateException("沒有說第幾個")
                    if (at.first > 20 || at.second > 20) throw IllegalStateException("太後面了，請先往下捲")
                    Core.log("選電視上第 ${at.first + 1} 行第 ${at.second + 1} 個"); tv.pick(at.first, at.second); done("好了")
                }
                "tv_columns" -> { Prefs(c).columns = a.optDouble("count", 4.0).toInt(); done("記住了，一行 ${Prefs(c).columns} 個") }
                "tv_netflix_profile" -> {
                    val i = a.optDouble("number", 0.0).toInt()
                    if (i !in 1..8) throw IllegalStateException("還不知道是第幾個，請問他")
                    tv.profile(i); done("好了")
                }
                "remember_profiles" -> { Prefs(c).profiles = a.getString("list").trim().take(200); Core.log("Netflix 使用者：${Prefs(c).profiles}"); done("記住了") }
                "remember_taste" -> {
                    val p = Prefs(c); val t = a.optString("text").trim().take(60)
                    if (a.optString("action") == "clear") { p.taste = ""; done("都忘掉了") }
                    else { if (t.isNotEmpty() && !p.taste.contains(t)) p.taste = (p.taste.split("；").filter { it.isNotBlank() } + t).takeLast(12).joinToString("；"); Core.log("看片喜好：${p.taste}"); done("記住了") }
                }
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
                    val q = a.getString("query"); val long = a.optString("length") == "long"
                    val shown = try { tv.youtube(if (long) "$q 完整版" else q); true } catch (e: Throwable) { Core.log("電視：${e.message}"); false }
                    val v = Info(c).videos(q, long).let { if (it.length() > 0) it else Info(c).videos(q, long) }
                    val l = (0 until v.length()).map { v.getJSONObject(it) }
                    if (l.isNotEmpty()) keep(l.map { Pick(it.getString("名稱"), it.getString("影片代號"), true) }, l.mapIndexed { i, x -> "${i + 1}　${x.getString("名稱").take(30)}" })
                    JSONObject().put("result", if (shown) "電視已打開 YouTube 搜尋" else "電視現在連不到，只有清單").put("影片", v)
                        .put("說明", if (l.isNotEmpty()) "簡短唸出前四個的編號和名稱，問要看第幾個。順序以這份清單為準，不是電視畫面" + if (long) "。標題寫的是完整版，但長度沒辦法確認，提醒一句" else ""
                            else if (long) "沒有找到完整版，照實說；電視上已經打開搜尋，可以請他自己看看" else "沒有清單，請使用者看電視，用 tv_key 幫忙選")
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
