package app.xiaobao

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Switches the TV off later. */
object TvTimer {
    private val hm = SimpleDateFormat("HH:mm", Locale.US)

    fun set(c: Context, action: String, minutes: Double, at: String): String {
        val p = Prefs(c)
        if (action == "cancel") { val had = p.tvTimer.isNotBlank(); p.tvTimer = ""; Core.changed(); return if (had) "取消了" else "本來就沒有定時" }
        if (action == "on") throw IllegalStateException("不能開電視，請他用遙控器開")
        val t = Regex("^(\\d{1,2}):(\\d{2})$").find(at.trim())?.let { m ->
            Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); set(Calendar.MINUTE, m.groupValues[2].toInt()); set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        } ?: if (minutes > 0) System.currentTimeMillis() + (minutes * 60_000).toLong() else throw IllegalStateException("沒有說多久以後")
        p.tvTimer = "$t:off"
        Core.log("電視定時：${text(c)}"); Core.changed()
        return text(c)
    }

    fun text(c: Context): String = Prefs(c).tvTimer.split(":").takeIf { it.size == 2 && it[1] == "off" }?.let { hm.format(Date(it[0].toLong())) + " 會關電視" } ?: ""

    fun check(c: Context) {
        val p = Prefs(c); val x = p.tvTimer.split(":"); if (x.size != 2) return
        val late = System.currentTimeMillis() - x[0].toLong(); if (late < 0) return
        p.tvTimer = ""; Core.changed()
        if (late > 20 * 60_000) return                    // the tablet was off meanwhile
        if (x[1] != "off") return
        Thread { try { Core.log("電視定時到了：" + Tv.get(c).off()) } catch (e: Throwable) { Core.log("電視定時：${e.message}") } }.also { it.isDaemon = true }.start()
    }
}
