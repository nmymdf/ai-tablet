package app.xiaobao

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Live information from free public sources (Google Search inside Gemini is not part of the free plan). */
class Info(c: Context) {
    private companion object {
        /** Ordinary cookies, forgotten when the app closes. */
        val jar = object : CookieJar {
            private val all = HashMap<String, Cookie>()
            @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { cookies.forEach { all[it.domain + "|" + it.name] = it }; if (all.size > 200) all.clear() }
            @Synchronized override fun loadForRequest(url: HttpUrl) = all.values.filter { it.expiresAt > System.currentTimeMillis() && it.matches(url) }
        }
    }
    private val http = Core.http(c).newBuilder().readTimeout(9, TimeUnit.SECONDS).callTimeout(14, TimeUnit.SECONDS)
        .cookieJar(jar).build()
    private val ua = "XiaoBao/${BuildConfig.VERSION_NAME} (personal home assistant; Android tablet)"

    private fun get(url: String, ref: String? = null, again: Boolean = true): String {
        val b = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "zh-TW,zh;q=0.9,en;q=0.7")
        if (ref != null) b.header("Referer", ref)
        val call = try { http.newCall(b.build()).execute() } catch (e: java.io.IOException) { if (!again) throw e; Thread.sleep(300); return get(url, ref, false) }
        call.use { r ->
            if (r.code >= 500 && again) { r.close(); Thread.sleep(600); return get(url, ref, false) }     // a hiccup on their side
            if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
            return r.body?.string() ?: ""
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun plain(s: String) = Regex("&#(\\d{1,7});").replace(s) { m -> try { String(Character.toChars(m.groupValues[1].toInt())) } catch (e: Throwable) { " " } }.replace(Regex("<!\\[CDATA\\[|\\]\\]>"), "").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("(?s)<[^>]*>"), " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
        .replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
    private fun tag(x: String, t: String) = Regex("(?s)<$t[^>]*>(.*?)</$t>").find(x)?.groupValues?.get(1) ?: ""
    private fun items(xml: String) = Regex("(?s)<item>(.*?)</item>").findAll(xml).map { it.groupValues[1] }
    private fun round2(d: Double) = Math.round(d * 100) / 100.0

    fun weather(place: String, lat: Double, lon: Double): JSONObject {
        val d = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&timezone=auto&forecast_days=7" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,precipitation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"))
        fun w(k: Int) = when (k) {
            0 -> "晴"; 1 -> "大致晴朗"; 2 -> "多雲時晴"; 3 -> "陰"; 45, 48 -> "起霧"; in 51..57 -> "毛毛雨"; 61, 80 -> "小雨"
            63, 81 -> "中雨"; 65, 66, 67, 82 -> "大雨"; in 71..77, 85, 86 -> "下雪"; in 95..99 -> "雷雨"; else -> "不明"
        }
        val n = d.getJSONObject("current"); val a = d.getJSONObject("daily")
        val days = JSONArray()
        for (i in 0 until a.getJSONArray("time").length()) days.put(JSONObject()
            .put("日期", a.getJSONArray("time").getString(i)).put("天氣", w(a.getJSONArray("weather_code").getInt(i)))
            .put("最高", a.getJSONArray("temperature_2m_max").get(i)).put("最低", a.getJSONArray("temperature_2m_min").get(i))
            .put("降雨機率", a.getJSONArray("precipitation_probability_max").get(i)))
        return JSONObject().put("地點", place).put("時間", n.getString("time")).put("現在", JSONObject()
            .put("天氣", w(n.getInt("weather_code"))).put("溫度", n.get("temperature_2m")).put("體感", n.get("apparent_temperature"))
            .put("濕度", n.get("relative_humidity_2m"))).put("未來幾天", days)
    }

    /** Headlines of a section, or news about anything when a query is given. */
    fun news(topic: String, query: String): JSONObject {
        val zh = "hl=zh-TW&gl=TW&ceid=TW:zh-Hant"; val us = "hl=en-US&gl=US&ceid=US:en"
        val base = "https://news.google.com/rss"
        val sec = mapOf("world" to "WORLD", "taiwan" to "NATION", "business" to "BUSINESS", "tech" to "TECHNOLOGY",
            "sports" to "SPORTS", "health" to "HEALTH", "entertainment" to "ENTERTAINMENT", "science" to "SCIENCE")
        val out = JSONArray()
        fun google(url: String, n: Int) = try {
            items(get(url)).take(n).forEach {
                out.put(JSONObject().put("標題", plain(tag(it, "title"))).put("時間", tag(it, "pubDate")).put("來源", plain(tag(it, "source"))))
            }
        } catch (e: Throwable) { Core.log("Google 新聞：${e.message}") }
        if (query.isNotBlank()) {
            try { items(get("https://www.bing.com/news/search?q=${enc(query)}&format=rss&setlang=zh-tw&cc=tw")).take(6).forEach { out.put(bing(it)) } }
            catch (e: Throwable) { Core.log("Bing 新聞：${e.message}") }
            google("$base/search?q=${enc("$query when:7d")}&${if (query.none { it.code > 0x2E80 }) us else zh}", 8)
        } else when (topic) {
            "us" -> google("$base?$us", 10)
            "world" -> { google("$base/headlines/section/topic/WORLD?$zh", 7); google("$base/headlines/section/topic/WORLD?$us", 5) }
            else -> google(sec[topic]?.let { "$base/headlines/section/topic/$it?$zh" } ?: "$base?$zh", 10)
        }
        if (out.length() == 0 && query.isBlank()) {              // Google is busy: the same kind of news from Bing
            val w = mapOf("world" to "國際新聞", "us" to "美國", "taiwan" to "台灣", "business" to "財經", "tech" to "科技", "sports" to "體育", "health" to "健康",
                "entertainment" to "娛樂", "science" to "科學")[topic] ?: "台灣 頭條"
            try { items(get("https://www.bing.com/news/search?q=${enc(w)}&format=rss&setlang=zh-tw&cc=tw")).take(10).forEach { out.put(bing(it)) } }
            catch (e: Throwable) { Core.log("Bing 新聞：${e.message}") }
        }
        if (out.length() == 0) throw IllegalStateException("新聞來源現在沒有回應")
        return JSONObject().put("新聞", out)
    }

    private fun bing(x: String): JSONObject {
        var link = plain(tag(x, "link"))
        Regex("[?&]url=([^&]+)").find(link)?.let { link = URLDecoder.decode(it.groupValues[1], "UTF-8") }
        return JSONObject().put("標題", plain(tag(x, "title"))).put("摘要", plain(tag(x, "description")).take(300))
            .put("時間", tag(x, "pubDate")).put("網址", link)
    }

    /** Web results from Yahoo Taiwan (Bing's machine-readable results turned out to be unrelated to the question). */
    fun search(q: String): JSONObject {
        val out = JSONArray()
        try {
            get("https://tw.search.yahoo.com/search?p=${enc(q)}").split("class=\"compTitle").drop(1).forEach { x ->
                val u = Regex("/RU=([^/\"]+)/RK").find(x)?.groupValues?.get(1)?.let { URLDecoder.decode(it, "UTF-8") } ?: return@forEach
                val h = Regex("(?s)<h3[^>]*>(.*?)</h3>").find(x)?.groupValues?.get(1) ?: return@forEach
                val t = h.replace(Regex("(?s)<span class=\"d-ib p-abs.*?</span></span>"), "")
                val d = Regex("(?s)class=\"compText[^>]*>(.*?)</div>").find(x)?.groupValues?.get(1) ?: ""
                if (out.length() < 8 && t.isNotBlank() && !u.contains("yahoo.com/search")) out.put(JSONObject().put("標題", plain(t)).put("摘要", plain(d).take(400)).put("網址", u))
            }
        } catch (e: Throwable) { Core.log("搜尋：${e.message}") }
        val n = try { news("", q).getJSONArray("新聞") } catch (e: Throwable) { JSONArray() }
        if (out.length() == 0 && n.length() == 0) throw IllegalStateException("搜尋現在沒有回應")
        val some = JSONArray(); for (i in 0 until minOf(if (out.length() > 0) 4 else 10, n.length())) some.put(n.get(i))
        return JSONObject().put("網頁", out).put("相關新聞", some)
    }

    /** YouTube videos about something, numbered so that one can be picked by voice. */
    private val whole = Regex("(?i)full (movie|film|length)|complete (movie|film)|完整|全片|全集|正片")
    private val piece = Regex("(?i)trailer|teaser|clip|scene|part[ -]?\\d|soundtrack|review|explained|podcast|documentary|behind the|預告|片段|花絮|解說|解说|影評|影评|介紹|介绍|几分钟|分鐘看|分钟看|录音剪辑|錄音剪輯|原聲|原声")
    fun videos(q: String, long: Boolean = false): JSONArray {
        val out = JSONArray(); val seen = HashSet<String>()
        for (w in if (long) listOf("$q full movie youtube", "$q 完整版 電影 youtube", "$q 完整電影") else listOf(q)) {
            if (out.length() >= 4) break
            try {
                get("https://tw.video.search.yahoo.com/search/video?p=${enc(w)}").split("data-referenceurl=\"").drop(1).forEach { x ->
                    val id = Regex("^https?://(?:www\\.)?youtube\\.com/watch\\?v=([\\w-]{11})").find(x)?.groupValues?.get(1) ?: return@forEach
                    val t = Regex("alt=\"([^\"]+)\"").find(x)?.groupValues?.get(1) ?: return@forEach
                    // Yahoo shows 1:08:44 as 08:44, so the length says nothing; the title has to claim the whole film
                    if (long && (!whole.containsMatchIn(plain(t)) || piece.containsMatchIn(plain(t)))) return@forEach
                    // and it has to be about what was asked: a name of two characters or a word of four letters in common
                    if (long && !related(q, plain(t))) return@forEach
                    if (out.length() < 12 && seen.add(id)) out.put(JSONObject().put("編號", out.length() + 1).put("名稱", plain(t).filter { !it.isSurrogate() }.take(80))
                        .put("影片代號", id))
                }
            } catch (e: Throwable) { Core.log("影片清單：${e.message}") }
        }
        return out
    }

    private fun related(q: String, t: String): Boolean {
        val low = t.lowercase()
        val plainWords = setOf("movie", "film", "full", "電影", "影片", "完整", "老片", "經典", "默片")
        return Regex("[a-z]{4,}").findAll(q.lowercase()).any { it.value !in plainWords && low.contains(it.value) } ||
            Regex("[\\u4e00-\\u9fff]{2,}").findAll(q).any { w -> w.value.zipWithNext { a, b -> "$a$b" }.any { it !in plainWords && low.contains(it) } }
    }

    /** What a film or series costs, and where it can be seen in Taiwan. */
    class Film(val name: String, val year: Int, val app: String, val cost: String, val score: String, val link: String, val title: String = "")

    /**
     * Looks up many titles with one question at JustWatch (which allows private use). Each wanted title is "name|original name|year".
     * Only what Netflix or Apple TV really offers in Taiwan comes back.
     */
    /** The same name, not a spin-off with a longer one. The database writes simplified characters, so there only the length can be compared. */
    fun same(a: String, b: String): Boolean { val x = a.lowercase().filter { it.isLetterOrDigit() }; val y = b.lowercase().filter { it.isLetterOrDigit() }
        return x == y || (x.length == y.length && x.length >= 2 && x.any { it.code > 0x2E80 } && y.any { it.code > 0x2E80 }) }
    fun films(want: List<String>, app: String): List<Film> {
        class W(val name: String, val orig: String, val year: Int)
        val ws = want.map { w -> val p = w.split("|").map { it.trim() }
            W(p[0], p.drop(1).firstOrNull { it.isNotEmpty() && it.toIntOrNull() == null } ?: p[0], p.mapNotNull { it.toIntOrNull() }.lastOrNull { it in 1880..2100 } ?: 0) }.filter { it.name.isNotEmpty() }.take(14)
        if (ws.isEmpty()) return emptyList()
        val vars = JSONObject().put("c", "TW").put("l", "zh-TW"); ws.forEachIndexed { i, w -> vars.put("q$i", w.orig) }
        val query = "query S(\$c: Country!, \$l: Language!, ${ws.indices.joinToString(", ") { "\$q$it: String!" }}) { " +
            ws.indices.joinToString(" ") { "t$it: popularTitles(country: \$c, first: 4, filter: {searchQuery: \$q$it, includeTitlesWithoutUrl: true}) { ...T }" } + " } " +
            "fragment T on PopularTitlesConnection { edges { node { objectType content(country: \$c, language: \$l) { title originalReleaseYear scoring { imdbScore } } " +
            "offers(country: \$c, platform: WEB) { monetizationType retailPrice(language: \$l) standardWebURL package { technicalName } } } } }"
        val body = JSONObject().put("query", query).put("variables", vars).toString()
        val data = http.newCall(Request.Builder().url("https://apis.justwatch.com/graphql").header("User-Agent", ua)
            .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("片單資料庫 ${r.code}")
            JSONObject(r.body?.string() ?: "").getJSONObject("data")
        }
        val out = ArrayList<Film>()
        ws.forEachIndexed { i, w ->
            val e = data.optJSONObject("t$i")?.optJSONArray("edges") ?: return@forEachIndexed
            val nodes = (0 until e.length()).map { e.getJSONObject(it).getJSONObject("node") }
            fun year(n: JSONObject) = n.getJSONObject("content").optInt("originalReleaseYear")
            // the year tells the original from its remakes
            val n = (if (w.year > 0) nodes.firstOrNull { Math.abs(year(it) - w.year) <= 1 } else nodes.firstOrNull { same(it.getJSONObject("content").optString("title"), w.name) } ?: nodes.firstOrNull()) ?: return@forEachIndexed
            val o = n.optJSONArray("offers") ?: return@forEachIndexed
            val offers = (0 until o.length()).map { o.getJSONObject(it) }
            fun of(p: String) = offers.filter { it.getJSONObject("package").optString("technicalName") == p }
            fun price(x: JSONObject) = Regex("[\\d,.]+").find(x.optString("retailPrice"))?.value?.replace(",", "")?.toDoubleOrNull()?.toInt()
            val score = n.getJSONObject("content").optJSONObject("scoring")?.optDouble("imdbScore", 0.0)?.takeIf { it > 0 }?.toString() ?: ""
            fun add(a: String, cost: String, x: JSONObject) { out.add(Film(w.name, year(n), a, cost, score, x.optString("standardWebURL").substringBefore("?"), n.getJSONObject("content").optString("title"))) }
            val net = of("netflix").firstOrNull { it.optString("monetizationType") != "ADS" } ?: of("netflix").firstOrNull()
            val plus = of("appletvplus").firstOrNull()
            val shop = of("itunes")
            val rent = shop.filter { it.optString("monetizationType") == "RENT" }.minByOrNull { price(it) ?: 9999 }
            val buy = shop.filter { it.optString("monetizationType") == "BUY" }.minByOrNull { price(it) ?: 9999 }
            if (app != "appletv" && net != null) add("Netflix", "訂閱就能看", net)
            else if (app != "netflix" && plus != null) add("Apple TV", "Apple TV+ 訂閱就能看", plus)
            else if (app != "netflix" && rent != null) add("Apple TV", "要付錢，租 ${price(rent) ?: "?"} 元", rent)
            else if (app != "netflix" && buy != null) add("Apple TV", "要付錢，只能買，${price(buy) ?: "?"} 元", buy)
        }
        return out
    }

    class Show(val name: String, val link: String, val app: String)
    /** The page of a film or series on Netflix or Apple TV, so that the TV can open it at once. */
    fun show(title: String, app: String): Show {
        fun bare(x: String) = x.lowercase().filter { it.isLetterOrDigit() }
        fun look(net: Boolean): Show? {
            val found = ArrayList<Show>()
            get("https://tw.search.yahoo.com/search?p=" + enc(if (net) "$title netflix netflix.com/title" else "$title Apple TV tv.apple.com")).split("class=\"compTitle").drop(1).forEach { x ->
                val u = Regex("/RU=([^/\"]+)/RK").find(x)?.groupValues?.get(1)?.let { URLDecoder.decode(it, "UTF-8") } ?: return@forEach
                val h = plain((Regex("(?s)<h3[^>]*>(.*?)</h3>").find(x)?.groupValues?.get(1) ?: "").replace(Regex("(?s)<span class=\"d-ib p-abs.*?</span></span>"), ""))
                val link = if (net) Regex("https://www\\.netflix\\.com/(?:[a-z-]+/)?title/(\\d+)", RegexOption.IGNORE_CASE).find(u)?.let { "https://www.netflix.com/title/" + it.groupValues[1] }
                    else Regex("https://tv\\.apple\\.com/[^?]*umc\\.cmc\\.[a-z0-9]+").find(u)?.value
                val name = Regex("[《〈](.+?)[》〉]").find(h)?.groupValues?.get(1) ?: h.replace(Regex("(?i)^\\W*watch |\\s*[-|].*$"), "").trim()
                if (link != null) found.add(Show(name, link, if (net) "Netflix" else "Apple TV"))
            }
            val t = bare(title)
            return found.firstOrNull { bare(it.name) == t } ?: found.filter { bare(it.name).contains(t) }.minByOrNull { it.name.length }
                ?: found.firstOrNull()?.takeIf { f -> title.none { it.code > 0x2E80 } || f.name.none { it.code > 0x2E80 } || bare(f.name).any { it in t } }
        }
        val order = if (app == "appletv") listOf(false) else if (app == "netflix") listOf(true) else listOf(true, false)
        for (n in order) look(n)?.let { return it }
        throw IllegalStateException("找不到這部片，可能片名不同或沒有上架")
    }

    /** Reads one public web page. Addresses inside the home network are refused. */
    fun page(url: String): JSONObject {
        val u = URI(url); val h = u.host
        if (h == null || (u.scheme != "http" && u.scheme != "https")) throw IllegalArgumentException("網址不對")
        if (InetAddress.getAllByName(h).any { it.isSiteLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress || it.isAnyLocalAddress })
            throw IllegalArgumentException("不能開家裡網路的網址")
        val s = get(url).take(900_000).replace(Regex("(?is)<(script|style|nav|header|footer|svg|noscript|aside)[^>]*>.*?</\\1>"), " ")
        val ps = Regex("(?is)<p[^>]*>(.*?)</p>").findAll(s).map { plain(it.groupValues[1]) }.filter { it.length > 25 }.joinToString("\n")
        return JSONObject().put("標題", plain(tag(s, "title"))).put("內容", (if (ps.length > 200) ps else plain(s)).take(5000))
    }

    /** symbol: Yahoo style (NVDA, 2330.TW, ^TWII, TWD=X, BTC-USD, GC=F), or GOLD_TW for Taiwan's gold prices. */
    fun price(sym: String): JSONObject {
        val s = sym.trim().uppercase(Locale.US)
        if (s == "GOLD_TW") {
            fun last(f: String) = get("https://raw.githubusercontent.com/nmymdf/gold/HEAD/data/$f.csv").trim().lines().last { it.isNotBlank() }.trim().split(",")
            val a = last("bot"); val b = last("shop")
            return JSONObject().put("幣別", "新台幣")
                .put("台灣銀行黃金存摺每公克", JSONObject().put("日期", a[0]).put("時段", a[1]).put("賣出", a[3]).put("買進", a[4]))
                .put("銀樓每錢", JSONObject().put("日期", b[0]).put("賣出", b[2]).put("買進", b[3]))
        }
        val err = StringBuilder()
        val tw = Regex("^(\\d{4,6}[A-Z]?)\\.(TW|TWO)$").find(s)
        if (tw != null || s == "^TWII") try {
            val k = if (tw == null) "tse_t00.tw" else (if (tw.groupValues[2] == "TW") "tse_" else "otc_") + tw.groupValues[1].lowercase(Locale.US) + ".tw"
            val m = JSONObject(get("https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=$k&json=1&delay=0&_=${System.currentTimeMillis()}",
                "https://mis.twse.com.tw/stock/index.jsp")).getJSONArray("msgArray").getJSONObject(0)
            fun num(x: String) = m.optString(x).split("_")[0].toDoubleOrNull()
            val y = num("y"); val z = num("z") ?: num("b") ?: num("a") ?: y
            if (z != null) return JSONObject().put("名稱", if (tw == null) "台股加權指數" else m.optString("n")).put("價格", z).put("幣別", "新台幣")
                .put("昨收", y).put("漲跌", y?.let { round2(z - it) }).put("漲跌幅百分比", y?.takeIf { it > 0 }?.let { round2((z - it) / it * 100) })
                .put("時間", m.optString("d") + " " + m.optString("t"))
        } catch (e: Throwable) { err.append("證交所 ${e.message}；") }
        for (h in listOf("query1", "query2")) try {
            val m = JSONObject(get("https://$h.finance.yahoo.com/v8/finance/chart/${enc(s)}?range=1d&interval=1d"))
                .getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta")
            val z = m.getDouble("regularMarketPrice"); val y = m.optDouble("chartPreviousClose", 0.0)
            val o = JSONObject().put("名稱", m.optString("shortName", s)).put("價格", z).put("幣別", m.optString("currency"))
                .put("時間", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(m.optLong("regularMarketTime") * 1000)))
            if (y > 0) o.put("昨收", y).put("漲跌幅百分比", round2((z - y) / y * 100))
            return o
        } catch (e: Throwable) { err.append("Yahoo ${e.message}；") }
        Regex("^([A-Z]{3})?([A-Z]{3})=X$").find(s)?.let { m ->
            try {
                val from = m.groupValues[1].ifEmpty { "USD" }
                val o = JSONObject(get("https://open.er-api.com/v6/latest/$from"))
                return JSONObject().put("名稱", "1 $from 換 ${m.groupValues[2]}").put("價格", o.getJSONObject("rates").getDouble(m.groupValues[2]))
                    .put("時間", o.optString("time_last_update_utc")).put("說明", "每天更新一次的參考匯率")
            } catch (e: Throwable) { err.append("匯率 ${e.message}；") }
        }
        Regex("^([A-Z0-9]{2,6})-USD$").find(s)?.let { m ->
            try {
                val o = JSONObject(get("https://data-api.binance.vision/api/v3/ticker/24hr?symbol=${m.groupValues[1]}USDT"))
                return JSONObject().put("名稱", m.groupValues[1]).put("價格", o.getString("lastPrice")).put("漲跌幅百分比", o.getString("priceChangePercent"))
                    .put("幣別", "美元").put("時間", "現在")
            } catch (e: Throwable) { err.append("幣安 ${e.message}；") }
        }
        throw IllegalStateException("查不到價格：$err")
    }
}
