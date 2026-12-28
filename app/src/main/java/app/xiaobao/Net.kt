package app.xiaobao

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/** The old tablet can stay "connected" to the WiFi without receiving anything, after a long sleep for instance. */
object Net {
    const val DOWN = "連不上網路，請檢查 WiFi"
    const val STUCK = "WiFi 連著，但收不到資料。\n請把平板的 WiFi 關掉再打開"
    const val GOOGLE = "網路是好的，但 Google 沒有回應，請過一下再試"
    const val OFF = "平板沒有連上 WiFi"
    @Volatile var fake = ""                    // emulator test only
    @Volatile var renewedAt = 0L; internal set

    private fun wm(c: Context) = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private fun mark(c: Context) = c.applicationContext.getSharedPreferences("net", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    fun connected(c: Context): Boolean = if (fake.isNotEmpty()) true else
        (c.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).getNetworkInfo(ConnectivityManager.TYPE_WIFI)?.isConnected == true

    /** Does anything come back from the internet? A stuck name lookup cannot be cut short, hence the threads. */
    fun answers(wait: Long = 6000, stop: () -> Boolean = { false }): Boolean {
        if (fake.isNotEmpty()) { Thread.sleep(500); return fake == "ok" }
        val got = AtomicInteger(0); val done = AtomicInteger(0)
        val all = listOf("http://connectivitycheck.gstatic.com/generate_204", "http://www.msftconnecttest.com/connecttest.txt")
        all.forEach { u -> Thread {
            try {
                val h = URL(u).openConnection() as HttpURLConnection
                h.connectTimeout = wait.toInt(); h.readTimeout = wait.toInt(); h.useCaches = false; h.setRequestProperty("Connection", "close")
                if (h.responseCode > 0) got.incrementAndGet()
                h.disconnect()
            } catch (e: Throwable) {}
            done.incrementAndGet()
        }.also { it.isDaemon = true }.start() }
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end && got.get() == 0 && done.get() < all.size && !stop()) Thread.sleep(100)
        return got.get() > 0
    }

    /** Switches the tablet's WiFi off and on again. True when the internet answers afterwards. */
    @Suppress("DEPRECATION")
    @Synchronized fun renew(c: Context, stop: () -> Boolean = { false }): Boolean {
        if (renewedAt > 0 && SystemClock.elapsedRealtime() - renewedAt < 120_000) return answers(stop = stop)     // that was tried a moment ago
        renewedAt = SystemClock.elapsedRealtime()
        Core.log("WiFi 連著但收不到資料，把它關掉再打開")
        if (fake.isNotEmpty()) { Thread.sleep(2000); if (fake == "stuck") { fake = "ok"; Prefs(c).ws = "ws://10.0.2.2:8765" } }
        else {
            val w = wm(c)
            fun until(ms: Long, f: () -> Boolean) { val end = SystemClock.elapsedRealtime() + ms; while (SystemClock.elapsedRealtime() < end && !f()) Thread.sleep(200) }
            mark(c).edit().putBoolean("off", true).commit()
            try {
                if (!w.setWifiEnabled(false)) Core.log("平板不讓小寶關 WiFi")
                until(6000) { w.wifiState == WifiManager.WIFI_STATE_DISABLED }
                Thread.sleep(1500)
            } finally { back(c) }                  // whatever happens, it is never left switched off
            until(25_000) { stop() || connected(c) }
            try { Core.http(c).connectionPool.evictAll() } catch (e: Throwable) {}
        }
        for (i in 1..3) { if (stop()) return false; if (answers(4000, stop)) { Core.log("WiFi 重開好了，花了 ${(SystemClock.elapsedRealtime() - renewedAt) / 1000} 秒"); return true }; Thread.sleep(500) }
        Core.log("WiFi 重開了，還是收不到資料（連著=${connected(c)}）")
        return false
    }

    @Suppress("DEPRECATION")
    private fun back(c: Context) {
        for (i in 1..5) { if (wm(c).setWifiEnabled(true)) break; Thread.sleep(500) }
        mark(c).edit().putBoolean("off", false).commit()
    }

    /** Every time the app starts: puts right what a long sleep may have left behind. */
    fun check(c: Context) = Thread {
        try {
            if (mark(c).getBoolean("off", false)) back(c)       // the app was stopped halfway
            val end = SystemClock.elapsedRealtime() + 12_000
            while (!connected(c) && SystemClock.elapsedRealtime() < end) Thread.sleep(300)
            if (connected(c) && !answers()) renew(c)
        } catch (e: Throwable) { Core.log("檢查 WiFi：$e") }
    }.also { it.isDaemon = true }.start()
}
