package app.xiaobao

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.util.Calendar

/** Says when the tablet should be plugged in (20 %) and unplugged (85 %), again and again until it is done. */
class Power(private val c: Context, private val player: Player, private val light: () -> Unit) {
    companion object {
        const val LOW = 20; const val VERY_LOW = 10; const val FULL = 85; const val SNOOZE_MIN = 30
        @Volatile var pct = -1; private set
        @Volatile var plugged = false; private set
        @Volatile var alert = ""; private set           // "low" or "full" while the big text is on the screen
        @Volatile private var need = ""
        @Volatile private var next = 0L
        @Volatile var spokeAt = 0L; private set
        @Volatile var testHour = -1                     // emulator test only

        private val minute: Long get() = if (BuildConfig.HOOKS) 2_000L else 60_000L
        fun text() = if (pct < 0) "還不知道電量" else "$pct%" + if (plugged) "，正在充電" else "，沒有插電"

        /** "I know": quiet for half an hour. */
        fun snooze(): Boolean {
            if (need.isEmpty()) return false
            next = System.currentTimeMillis() + SNOOZE_MIN * minute; alert = ""
            Core.log("充電提醒：知道了，先安靜 $SNOOZE_MIN 分鐘"); Core.changed()
            return true
        }
    }

    private val prefs = Prefs(c)
    private val got = object : BroadcastReceiver() {
        override fun onReceive(x: Context, i: Intent) {
            val max = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            pct = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / max
            plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
    }
    init { c.registerReceiver(got, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    fun close() { try { c.unregisterReceiver(got) } catch (e: Throwable) {}; need = ""; alert = "" }

    /** Called again and again while nobody is talking. */
    fun check() {
        if (pct < 0) return
        val was = need
        need = when {
            prefs.battEvery == 0 -> ""
            !plugged && (pct <= LOW || was == "low") -> "low"
            // a little slack, so that 85 - 84 - 85 does not start it all over
            plugged && prefs.battFull && (pct >= FULL || (was == "full" && pct >= FULL - 3)) -> "full"
            else -> ""
        }
        if (need != was) {
            next = 0L
            if (need.isEmpty()) { alert = ""; Core.log("充電提醒：" + if (was == "low" && plugged) "已經插上" else if (was == "full" && !plugged) "已經拔掉" else "不用提醒了"); Core.changed() }
        }
        val now = System.currentTimeMillis()
        if (need.isEmpty() || now < next) return
        val h = if (testHour >= 0) testHour else Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val night = h >= 22 || h < 8
        val urgent = need == "low" && pct <= VERY_LOW
        alert = need; Core.changed()
        if (night && !urgent) { next = now + minute; return }      // only the text; looks again in a minute
        next = now + prefs.battEvery * minute; spokeAt = now
        Core.log("充電提醒：$pct%，${if (need == "low") "請插電" else "請拔線"}")
        if (!Core.dark) light()
        Voice.play(c, player, if (need == "full") "full" else if (urgent) "low10" else "low", false)
    }
}
