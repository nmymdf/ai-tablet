package app.xiaobao

/** Cuts the polite phrases before and after an answer, and answers that go on too long. Works on the words; Live finds the place in the sound. */
object Brief {
    private val lead = Regex("^\\s*((好的|好喔|好啊|好呀|好|沒問題|没问题|當然可以|当然可以|當然|当然|收到|了解|明白|嗯|是的|沒錯|没错|哈囉|哈啰|Archie|sure( thing)?|of course|okay|ok|got it|absolutely|certainly|alright|great question|good question|no problem)[，,。.！!～~\\s]+" +
        "|(我|让我|讓我)(來|来|先|這就|这就|馬上|马上)?(幫|帮|查|看|找)[^，,。.！!？?]{0,12}[，,。.！!]\\s*|(根據|根据)[^，,。.！!？?]{0,14}[，,]\\s*|(目前為止|目前为止|您好|你好)[，,]\\s*|let me (check|see|look)[^,.!?]{0,30}[,.!]\\s*)+", RegexOption.IGNORE_CASE)
    private val tail = Regex("還需要|还需要|還有什麼|还有什么|需要我|要不要我|要我再|想聽更|想听更|想知道更多|有什麼.{0,6}(幫|需要|想)|有什么.{0,6}(帮|需要|想)|隨時.{0,4}(告訴|叫|跟|說|問|找)|随时.{0,4}(告诉|叫|跟|说|问|找)|希望.{0,10}(幫|帮|喜歡|喜欢)|祝你|祝您|(好嗎|好吗)？$|let me know|anything else|would you like|do you want me|hope (that|this)|feel free|have a (great|nice|good)", RegexOption.IGNORE_CASE)
    private val more = Regex("詳細|详细|故事|多講|多讲|多說|多说|繼續|继续|完整|整篇|唸給|念给|慢慢講|慢慢说|講久|笑話|笑话|story|detail|tell me more|go on|continue|joke", RegexOption.IGNORE_CASE)
    private val some = Regex("新聞|新闻|怎麼做|怎么做|步驟|步骤|解釋|解释|介紹|介绍|哪些|清單|清单|幾個|几个|幾部|几部|推薦|推荐|一週|一周|這週|这周|比較|比较|news|recipe|explain|recommend|how (do|to)|compare|week", RegexOption.IGNORE_CASE)
    private val bye = Regex("^(小寶|小宝|bobo|那|好了|好|謝謝|谢谢|請|请|你|ok|okay)*(可以)?(退下|退下去|下去|沒事了|没事了|沒事|没事|再見|再见|掰掰|拜拜|不用了|沒有了|没有了|休息|去休息|休息一下|你可以走了|走了|離開|离开|結束|结束|晚安|bye|byebye|goodbye|thatsall|goodnight|dismissed)(吧|了|囉|啰|謝謝|谢谢|小寶|小宝|喔|哦|啊|bobo|thanks|thankyou)*$")

    fun words(x: String) = Regex("[A-Za-z0-9']+|[\\u4e00-\\u9fff]").findAll(x).map { it.value }.toList()
    /** Seconds that these words take to say. */
    fun secs(x: String) = words(x).sumOf { if (it[0] >= '\u4e00') 1 / 4.6 else 1 / 2.7 }
    fun isBye(x: String) = bye.matches(x.filter { it.isLetterOrDigit() }.lowercase())
    /** It took leave by itself. */
    fun saysBye(x: String) = words(x).size <= 8 && Regex("掰掰|拜拜|再見|再见|晚安|good ?bye|bye", RegexOption.IGNORE_CASE).containsMatchIn(x)

    /** How many letters at the start are only politeness (0 when that is all there is). */
    fun lead(x: String): Int { val n = lead.find(x)?.value?.length ?: 0; return if (n > 0 && words(x.substring(n)).isNotEmpty()) n else 0 }
    /** Could the beginning still turn out to be politeness? */
    fun maybe(x: String) = words(x).size < 2 || (lead.find(x)?.value?.length ?: 0).let { it > 0 && words(x.substring(it)).isEmpty() } || (words(x).size < 10 && Regex("^\\s*(我|讓我|让我|根據|根据|let me)").containsMatchIn(x) && x.none { it in "，,。.！!" })

    /** Where each sentence ends. A dot between digits is no end. */
    private fun ends(x: String): List<Int> = x.indices.filter { i -> x[i] in "。！？!?\n" || (x[i] == '.' && (i + 1 >= x.length || x[i + 1] == ' ') && !(i > 0 && x[i - 1].isUpperCase())) }.map { it + 1 }
    /**
     * How many letters of the answer are to be heard. [whole]: all of it is known.
     * asked = what he said; listing = the answer reads out a list or the news.
     */
    fun keep(x: String, asked: String, listing: Boolean, whole: Boolean): Int {
        val e = ends(x).let { if (it.isEmpty() || it.last() < x.trimEnd().length) it + x.length else it }
        var n = e.size
        if (whole) while (n > 1 && tail.containsMatchIn(x.substring(e[n - 2], e[n - 1])) && !(listing && Regex("第幾|第几|哪一|which").containsMatchIn(x.substring(e[n - 2], e[n - 1])))) n--
        if (more.containsMatchIn(asked)) return e[n - 1]
        val (most, sec) = if (listing || some.containsMatchIn(asked)) 6 to 32.0 else 2 to 11.0
        if (n > most && secs(x.substring(0, e[n - 1])) > sec * 0.7) n = most
        while (n > 1 && secs(x.substring(0, e[n - 1])) > sec) n--
        return if (n >= e.size) x.length else e[n - 1]
    }
}
