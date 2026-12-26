package app.xiaobao

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Base64
import okhttp3.tls.HeldCertificate
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** Just enough protocol buffers for the TV's remote service. */
class Pb {
    private val o = ByteArrayOutputStream()
    private fun v(x: Int) { var n = x; while (n and 0x7F.inv() != 0) { o.write((n and 0x7F) or 0x80); n = n ushr 7 }; o.write(n) }
    fun int(f: Int, x: Int): Pb { v(f shl 3); v(x); return this }
    fun bytes(f: Int, b: ByteArray): Pb { v((f shl 3) or 2); v(b.size); o.write(b, 0, b.size); return this }
    fun str(f: Int, s: String) = bytes(f, s.toByteArray())
    fun msg(f: Int, m: Pb) = bytes(f, m.done())
    fun done(): ByteArray = o.toByteArray()
    /** The message with its length in front, as sent on the wire. */
    fun framed(): ByteArray { val b = done(); val p = Pb(); p.v(b.size); p.o.write(b, 0, b.size); return p.done() }

    companion object {
        /** field number -> its last value (Long or ByteArray) */
        fun read(b: ByteArray): Map<Int, Any> {
            val m = HashMap<Int, Any>(); var i = 0
            fun v(): Long { var r = 0L; var s = 0; while (true) { val x = b[i++].toInt(); r = r or ((x and 0x7F).toLong() shl s); if (x and 0x80 == 0) return r; s += 7 } }
            while (i < b.size) {
                val t = v().toInt()
                when (t and 7) {
                    0 -> m[t shr 3] = v()
                    2 -> { val n = v().toInt(); m[t shr 3] = b.copyOfRange(i, i + n); i += n }
                    5 -> i += 4
                    1 -> i += 8
                    else -> return m
                }
            }
            return m
        }

        fun frame(s: InputStream): ByteArray? {
            var n = 0; var k = 0
            while (true) { val x = s.read(); if (x < 0) return null; n = n or ((x and 0x7F) shl k); if (x and 0x80 == 0) break; k += 7 }
            if (n < 0 || n > 1_000_000) return null
            val b = ByteArray(n); var i = 0
            while (i < n) { val g = s.read(b, i, n - i); if (g < 0) return null; i += g }
            return b
        }
    }
}

/** Controls a Google TV over the home network, the way Google's own phone remote does. */
class Tv private constructor(private val c: Context) {
    companion object {
        @Volatile private var one: Tv? = null
        fun get(c: Context): Tv = one ?: synchronized(this) { one ?: Tv(c.applicationContext).also { one = it } }
        const val HOME = 3; const val BACK = 4; const val UP = 19; const val DOWN = 20; const val LEFT = 21; const val RIGHT = 22; const val OK = 23
        const val LOUD = 24; const val SOFT = 25; const val POWER = 26; const val PAUSE = 85; const val NEXT = 87; const val PREV = 88
        const val REW = 89; const val FWD = 90; const val MUTE = 164; const val WAKE = 224
        val apps = mapOf("youtube" to "https://www.youtube.com", "netflix" to "netflix://", "appletv" to "https://tv.apple.com")
        const val FEATURES = 1 + 2 + 32 + 64 + 512      // ping, keys, power, volume, open links
    }

    class Found(val name: String, val ip: String)
    private val p = Prefs(c)
    val paired: Boolean get() = p.tvIp.isNotBlank() && p.tvPin.isNotBlank()
    private var remotePort = 6466; private var pairPort = 6467

    // ---------------------------------------------------------------- finding it

    private var nsd: NsdManager.DiscoveryListener? = null
    private fun manager() = c.getSystemService(Context.NSD_SERVICE) as NsdManager

    fun find(on: (Found) -> Unit) {
        stopFind()
        val m = manager()
        val todo = java.util.ArrayDeque<NsdServiceInfo>(); var busy = false
        fun next() {
            val s = synchronized(todo) { if (busy || todo.isEmpty()) return; busy = true; todo.poll() }
            m.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, e: Int) { synchronized(todo) { busy = false }; next() }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val ip = s.host?.hostAddress ?: ""
                    if (ip.isNotBlank() && !ip.contains(":")) on(Found(s.serviceName.replace("\\032", " "), ip))
                    synchronized(todo) { busy = false }; next()
                }
            })
        }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { Core.log("找電視失敗 $e") }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onServiceFound(s: NsdServiceInfo) { synchronized(todo) { todo.add(s) }; next() }
        }
        nsd = l
        try { m.discoverServices("_androidtvremote2._tcp.", NsdManager.PROTOCOL_DNS_SD, l) } catch (e: Throwable) { Core.log("找電視：$e") }
        Thread { Thread.sleep(3500); if (nsd === l) scan(l, on) }.also { it.isDaemon = true }.start()
    }

    /** Some routers block the announcement, so every address at home is also asked whether it is a TV. */
    private fun scan(mine: Any, on: (Found) -> Unit) {
        val me = try {
            java.net.NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp }.flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress
        } catch (e: Throwable) { null } ?: return
        val base = me.substringBeforeLast("."); val n = java.util.concurrent.atomic.AtomicInteger(1)
        repeat(32) {
            Thread {
                while (nsd === mine) {
                    val i = n.getAndIncrement(); if (i > 254) break
                    val ip = "$base.$i"; if (ip == me) continue
                    try { java.net.Socket().use { s -> s.connect(InetSocketAddress(ip, remotePort), 500) }; on(Found("電視（$ip）", ip)) } catch (e: Throwable) {}
                }
            }.also { it.isDaemon = true }.start()
        }
    }

    fun stopFind() { nsd?.let { try { manager().stopServiceDiscovery(it) } catch (e: Throwable) {} }; nsd = null }

    // ---------------------------------------------------------------- secure connection

    private val me: HeldCertificate by lazy {
        val f = File(c.filesDir, "tv.pem")
        if (f.exists()) HeldCertificate.decode(f.readText())
        else HeldCertificate.Builder().rsa2048().commonName("xiaobao").duration(7300, TimeUnit.DAYS).build()
            .also { f.writeText(it.certificatePem() + it.privateKeyPkcs8Pem()) }
    }
    private fun sha(b: ByteArray) = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(b), Base64.NO_WRAP)

    private fun dial(ip: String, port: Int, wait: Int = 3500): SSLSocket {
        val none = CharArray(0)
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setKeyEntry("me", me.keyPair.private, none, arrayOf(me.certificate)) }
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, none) }
        // TVs use a home-made certificate, and some make a new one now and then. The TV recognises us by our own certificate.
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(a: Array<X509Certificate>, t: String) {}
            override fun checkServerTrusted(a: Array<X509Certificate>, t: String) {
            }
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }
        val x = SSLContext.getInstance("TLS").apply { init(km.keyManagers, arrayOf(tm), SecureRandom()) }
        val s = x.socketFactory.createSocket() as SSLSocket
        try {
            s.connect(InetSocketAddress(ip, port), wait); s.soTimeout = 15_000; s.tcpNoDelay = true; s.startHandshake()
        } catch (e: Throwable) { try { s.close() } catch (e2: Throwable) {}; throw e }
        return s
    }

    // ---------------------------------------------------------------- pairing (once)

    private var pair: SSLSocket? = null
    private var pairIp = ""; private var pairName = ""

    private fun outer(f: Int, m: Pb) = Pb().int(1, 2).int(2, 200).msg(f, m).framed()
    private fun step(s: SSLSocket, want: Int) {
        val m = Pb.read(Pb.frame(s.inputStream) ?: throw IllegalStateException("電視中斷了連線"))
        val st = (m[2] as? Long)?.toInt() ?: 0
        if (st == 402) throw IllegalStateException("配對碼不對")
        if (st != 200 || !m.containsKey(want)) throw IllegalStateException("電視回應不對（$st）")
    }

    /** After this the TV shows a code of six characters. */
    fun pairStart(f: Found) {
        pairStop()
        val s = dial(f.ip, pairPort); s.soTimeout = 300_000; pair = s; pairIp = f.ip; pairName = f.name
        val o = s.outputStream
        o.write(outer(10, Pb().str(1, "atvremote").str(2, "小寶"))); step(s, 11)
        val enc = Pb().int(1, 3).int(2, 6)
        o.write(outer(20, Pb().msg(1, enc).int(3, 1))); step(s, 20)
        o.write(outer(30, Pb().msg(1, enc).int(2, 1))); step(s, 31)
    }

    fun pairFinish(code: String) {
        val s = pair ?: throw IllegalStateException("請重新連接電視")
        val k = code.trim().uppercase()
        if (!Regex("[0-9A-F]{6}").matches(k)) throw IllegalStateException("配對碼是六個字")
        val b = ByteArray(3) { k.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val d = MessageDigest.getInstance("SHA-256")
        fun add(key: RSAPublicKey) = listOf(key.modulus, key.publicExponent).forEach { n ->
            val a = n.toByteArray(); d.update(if (a[0].toInt() == 0) a.copyOfRange(1, a.size) else a)
        }
        val srv = s.session.peerCertificates[0] as X509Certificate
        add(me.certificate.publicKey as RSAPublicKey); add(srv.publicKey as RSAPublicKey)
        d.update(b, 1, 2)
        val h = d.digest()
        if (h[0] != b[0]) throw IllegalStateException("配對碼不對，請再看一次電視")
        s.outputStream.write(outer(40, Pb().bytes(1, h))); step(s, 41)
        pairStop(); drop()
        p.tvIp = pairIp; p.tvName = pairName; p.tvPin = sha(srv.encoded)
        Core.log("電視配對成功：$pairName")
    }

    fun pairStop() { try { pair?.close() } catch (e: Throwable) {}; pair = null }
    fun forget() { drop(); p.tvIp = ""; p.tvPin = ""; p.tvMac = "" }

    // ---------------------------------------------------------------- remote control

    @Volatile private var sock: SSLSocket? = null
    @Volatile private var started = false
    @Volatile var on = false; private set
    @Volatile private var level = -1
    @Volatile private var muted: Boolean? = null     // null: this TV does not say
    @Volatile private var max = 0
    @Volatile private var lastUse = 0L
    private val out = Any()          // one writer at a time; separate from the lock that waits for the connection

    private fun drop() { try { sock?.close() } catch (e: Throwable) {}; sock = null; started = false; on = false; level = -1; max = 0; Core.changed() }
    @Volatile private var heard = 0L            // the TV says something every five seconds; silence means it has gone
    val linked: Boolean get() = sock != null && started && System.currentTimeMillis() - heard < 12_000
    @Volatile private var refused = false
    /** Quietly finds out whether the TV is on, for the buttons. */
    @Synchronized fun look() { try { lastUse = System.currentTimeMillis(); if (paired && !linked) attach(p.tvIp, 1500) } catch (e: Throwable) {} }
    private fun put(m: Pb) = synchronized(out) {
        val s = sock ?: throw IllegalStateException("電視沒有連線")
        s.outputStream.write(m.framed()); s.outputStream.flush()
    }

    private fun attach(ip: String, wait: Int = 3500) {
        drop(); refused = false
        val s = try { dial(ip, remotePort, wait) } catch (e: javax.net.ssl.SSLException) { refused = true; throw e }
        sock = s; heard = System.currentTimeMillis()
        var greeted = 0L
        Thread {
            try {
                while (sock === s) {
                    val m = Pb.read(Pb.frame(s.inputStream) ?: break)
                    heard = System.currentTimeMillis()
                    (m[1] as? ByteArray)?.let { r ->
                        val can = (Pb.read(r)[1] as? Long)?.toInt() ?: FEATURES
                        put(Pb().msg(1, Pb().int(1, can and FEATURES).msg(2, Pb().int(3, 1).str(4, "1").str(5, "atvremote").str(6, "1.0.0"))))
                    }
                    if (m.containsKey(2)) { put(Pb().msg(2, Pb().int(1, FEATURES))); greeted = System.currentTimeMillis() }
                    (m[8] as? ByteArray)?.let { r -> put(Pb().msg(9, Pb().int(1, (Pb.read(r)[1] as? Long)?.toInt() ?: 0))) }
                    (m[40] as? ByteArray)?.let { r -> on = (Pb.read(r)[1] as? Long) == 1L; started = true; Core.changed() }
                    (m[50] as? ByteArray)?.let { r -> val v = Pb.read(r); max = (v[6] as? Long)?.toInt() ?: 0; level = (v[7] as? Long)?.toInt() ?: 0; muted = (v[8] as? Long)?.let { it == 1L } ?: if (muted == null) null else false; Core.changed() }
                    if (System.currentTimeMillis() - lastUse > 30 * 60_000) break
                }
            } catch (e: Throwable) {}
            if (sock === s) drop()
        }.also { it.isDaemon = true; it.start() }
        val end = System.currentTimeMillis() + 5000
        // a sleeping TV may greet without saying whether it is on: that counts as asleep
        while (!started && sock === s && System.currentTimeMillis() < end && !(greeted > 0 && System.currentTimeMillis() - greeted > 1500)) Thread.sleep(40)
        if (!started && greeted > 0 && sock === s) started = true
        if (!started && sock !== s) refused = true
        if (!started) { drop(); throw IllegalStateException("電視沒有回應") }
        try {
            File("/proc/net/arp").readLines().firstOrNull { it.startsWith("$ip ") }?.split(Regex("\\s+"))?.getOrNull(3)
                ?.takeIf { it.length == 17 && it != "00:00:00:00:00:00" }?.let { p.tvMac = it }
        } catch (e: Throwable) {}
    }

    /** Asks the network card of a sleeping TV to wake up. */
    private fun knock() {
        val m = p.tvMac
        if (m.isBlank()) { Core.log("不知道電視的網卡號碼，沒辦法用網路喚醒"); return }
        try {
            val a = m.split(":").map { it.toInt(16).toByte() }
            val d = ByteArray(102) { if (it < 6) -1 else a[(it - 6) % 6] }
            DatagramSocket().use { s ->
                s.broadcast = true
                for (t in listOf(p.tvIp.substringBeforeLast(".") + ".255", "255.255.255.255", p.tvIp)) for (o in listOf(9, 7))
                    s.send(DatagramPacket(d, d.size, InetAddress.getByName(t), o))
            }
        } catch (e: Throwable) { Core.log("喚醒電視：${e.message}") }
    }

    @Synchronized private fun ready(wake: Boolean = false) {
        lastUse = System.currentTimeMillis()
        if (!paired) throw IllegalStateException("還沒連接電視，請先到「電視」畫面連接")
        if (linked) return
        try { attach(p.tvIp); return } catch (e: Throwable) {
            Core.log("連電視：${e.message}")
        }
        if (!wake) try { Thread.sleep(300); attach(p.tvIp); return } catch (e: Throwable) {}
        val no = refused
        if (wake) Core.log("電視不在網路上，送出網路喚醒（${p.tvMac.takeLast(5)}）")
        if (wake) repeat(8) { knock(); Thread.sleep(1200); try { attach(p.tvIp, 2000); Core.log("電視醒了，第 ${it + 1} 次"); return } catch (e: Throwable) {} }
        val seen = LinkedBlockingQueue<Found>()             // the router may have given the TV another address
        try {
            find { seen.offer(it) }
            val end = System.currentTimeMillis() + (if (wake) 9000 else 6000)
            while (System.currentTimeMillis() < end) {
                val f = seen.poll(500, TimeUnit.MILLISECONDS) ?: continue
                if (f.ip != p.tvIp) try { attach(f.ip); Core.log("電視換了位址 ${f.ip}"); p.tvIp = f.ip; return } catch (e: Throwable) {}
            }
        } finally { stopFind() }
        throw IllegalStateException(if (no) "電視沒有接受小寶的連線，過一下再試" else if (wake) "叫不醒電視，可能待機時沒有連網" else "連不到電視，可能沒開，或不在同一個 WiFi")
    }

    // where the highlight probably is; the TV does not tell, so every arrow key is counted
    private var row = 0; private var col = 0; private var backRow = 0; private var backCol = 0
    private fun home0() { row = 0; col = 0 }
    private fun follow(k: Int) { when (k) {
        UP -> row = maxOf(0, row - 1); DOWN -> row++; LEFT -> col = maxOf(0, col - 1); RIGHT -> col++
        OK -> { backRow = row; backCol = col; home0() }
        BACK -> { row = backRow; col = backCol; backRow = 0; backCol = 0 }
        HOME -> { home0(); backRow = 0; backCol = 0 }
    } }
    /** The picture in this row and place (from 0) on the screen. */
    fun pick(r: Int, c: Int) {
        ready()
        fun go(k: Int, n: Int) { for (i in 0 until n) { send(k); Thread.sleep(260) } }
        // rows first: a new row may start at its own place, the first one is the surest
        if (r != row) { go(LEFT, col); if (r > row) go(DOWN, r - row) else go(UP, row - r) }
        if (c > col) go(RIGHT, c - col) else go(LEFT, col - c)
        Thread.sleep(350); send(OK)
    }

    private fun send(k: Int) { follow(k); lastUse = System.currentTimeMillis(); put(Pb().msg(10, Pb().int(1, k).int(2, 3))) }
    fun key(k: Int, times: Int = 1) { ready(); for (i in 0 until times.coerceIn(1, 20)) { if (i > 0) Thread.sleep(110); send(k) } }
    private fun until(ms: Long, ok: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (!ok() && System.currentTimeMillis() < end) Thread.sleep(25)
        return ok()
    }

    // ---- the TV keeps quiet while somebody talks with the tablet
    @Volatile private var hushed = false
    fun hush() {
        if (!p.tvQuiet || !paired) return
        try { look(); if (!linked || !on || hushed || muted == true || level == 0) return
            hushed = true; send(MUTE); Core.log("電視先安靜") } catch (e: Throwable) { hushed = false }
    }
    fun unhush() {
        if (!hushed) return
        hushed = false
        try { if (linked && on && muted != false) { send(MUTE); Core.log("電視恢復聲音") } } catch (e: Throwable) {}
    }
    /** He wants it silent himself. */
    fun keepQuiet(): Boolean { val h = hushed; hushed = false; return h }

    @Volatile private var lastTry = 0L

    fun power(want: Boolean): String {
        if (!want) {
            try { ready() } catch (e: IllegalStateException) { if (paired) return "連不到電視，可能本來就關著"; throw e }
            if (!on) { drop(); return "電視本來就關著" }
            send(when (p.tvOff) { "sleep" -> 223; "tv" -> 177; else -> POWER })
            val ok = until(5000) { !on || !linked }
            Core.log("關電視（${p.tvOff}）電視${if (ok) "有" else "沒有"}確認")
            Thread.sleep(400); drop()                     // an open connection could keep the TV from sleeping properly
            return if (ok) "電視關了" else "關電視的指令送出了，但電視沒有確認"
        }
        val again = System.currentTimeMillis() - lastTry < 40_000; lastTry = System.currentTimeMillis()
        ready(true)
        val was = on
        send(WAKE)                                        // harmless when it is already on
        if (was && !again) { Core.log("開電視：電視說它已經開著"); return "電視說它已經開著；如果螢幕是黑的，請使用者再說一次開電視" }
        if (was || !until(2500) { on }) { send(POWER); if (was) { Thread.sleep(1500) } }
        val ok = until(7000) { on }
        Core.log("開電視：${if (ok) "成功" else "沒有確認"}")
        return if (ok) "電視開了" else "指令送出了，但電視沒有確認"
    }

    /** Goes to the wanted level in one quick run, then corrects by what the TV reports back. */
    fun volume(percent: Int): String {
        ready()
        until(1500) { level >= 0 }
        if (max <= 0) throw IllegalStateException("電視沒有回報音量，只能說大聲一點或小聲一點")
        val goal = Math.round(percent.coerceIn(0, 100) * max / 100f)
        val end = System.currentTimeMillis() + 20_000
        var stuck = 0
        while (level != goal && stuck < 3 && System.currentTimeMillis() < end) {
            val was = level; val n = kotlin.math.abs(goal - was)
            for (i in 0 until n) { send(if (was < goal) LOUD else SOFT); Thread.sleep(70) }
            until(500 + n * 20L) { level == goal }
            var seen = level; while (until(250) { level != seen }) seen = level     // let it settle
            if (level == was) stuck++ else stuck = 0
        }
        return "音量現在是 ${level * 100 / max}"
    }

    private fun link(u: String) {
        ready(true)
        val cold = !on; home0(); backRow = 0; backCol = 0
        if (cold) { power(true); Thread.sleep(2500) }
        lastUse = System.currentTimeMillis()
        put(Pb().msg(90, Pb().str(1, u)))
        // a TV that has just woken up often misses the first order
        if (cold) Thread { try { Thread.sleep(5000); lastUse = System.currentTimeMillis(); put(Pb().msg(90, Pb().str(1, u))); Core.log("電視剛醒，再送一次") } catch (e: Throwable) {} }.also { it.isDaemon = true }.start()
    }
    fun open(u: String) = link(u)
    /** On the "who is watching" screen: to the first one, then to the wanted one, then OK. */
    fun profile(n: Int) {
        ready()
        val down = p.profilesDown
        for (i in 0 until 6) { send(if (down) UP else LEFT); Thread.sleep(130) }
        Thread.sleep(250)
        for (i in 1 until n) { send(if (down) DOWN else RIGHT); Thread.sleep(260) }
        Thread.sleep(300); send(OK)
    }
    val percent: Int get() = if (max > 0 && level >= 0) level * 100 / max else -1
    fun status(): String { look(); return if (!paired) "電視還沒連接" else if (!linked) "連不到電視，可能關著" else if (!on) "電視關著" else "電視開著" + if (percent >= 0) "，音量 $percent" else "" }
    fun app(n: String) = link(apps[n] ?: throw IllegalStateException("還不會開這個 App"))
    fun video(id: String) { if (!Regex("[\\w-]{11}").matches(id)) throw IllegalStateException("影片代號不對"); link("https://www.youtube.com/watch?v=$id") }
    fun youtube(q: String) = link("https://www.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"))
}
