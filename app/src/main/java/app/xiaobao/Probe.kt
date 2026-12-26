package app.xiaobao

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Only when he presses the button: records half a minute and keeps it in the Download folder. Nothing is sent anywhere. */
object Probe {
    @Volatile var step = 0; private set          // 0 off, 1 be quiet, 2 say stop, 3 call the name, 4 done, 5 failed
    @Volatile var why = ""; private set
    @Volatile private var over = false
    const val FILE = "小寶聲音測試.zip"
    private fun to(s: Int) { step = s; Core.changed() }
    fun leave() { over = true; if (step > 3) step = 0 }

    /** Runs in the listening thread, which owns the microphone. */
    fun run(c: Context, facts: String, read: (ShortArray) -> Boolean) {
        over = false; val mic = ByteArrayOutputStream(); val notes = StringBuilder(facts); val b = ShortArray(1600)
        val wav = c.resources.openRawResource(R.raw.probe).use { it.readBytes() }.let { it.copyOfRange(44, it.size) }
        val t0 = SystemClock.elapsedRealtime(); fun t() = SystemClock.elapsedRealtime() - t0
        fun hear(ms: Long, track: AudioTrack? = null) {
            val end = t() + ms
            while (t() < end && !over) { if (!read(b)) throw IllegalStateException("麥克風中斷"); for (x in b) { mic.write(x.toInt()); mic.write(x.toInt() shr 8) }
                notes.append("${t()} mic=${mic.size() / 2} play=${track?.playbackHeadPosition ?: -1}\n") }
        }
        fun talk(secs: Int) {
            val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val k = AudioTrack(AudioManager.STREAM_MUSIC, 24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 72000), AudioTrack.MODE_STREAM)
            k.play(); notes.append("${t()} talk $secs\n")
            Thread { try { k.write(wav, 0, minOf(wav.size, secs * 48000)); k.write(ByteArray(72000), 0, 72000) } catch (e: Throwable) {} }.start()
            hear(secs * 1000L + 500, k); try { k.pause(); k.flush(); k.release() } catch (e: Throwable) {}
        }
        try {
            to(1); hear(2000); talk(7)
            to(2); hear(1500); talk(11)
            to(3); hear(10_000)
            if (over) { to(0); return }
            val d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).also { it.mkdirs() }
            val f = File(if (d.isDirectory || !BuildConfig.HOOKS) d else c.filesDir, FILE)      // the emulator has no such folder
            val pcm = mic.toByteArray()
            ZipOutputStream(f.outputStream().buffered()).use { z ->
                z.putNextEntry(ZipEntry("mic.wav")); z.write(head(pcm.size)); z.write(pcm); z.closeEntry()
                z.putNextEntry(ZipEntry("notes.txt")); z.write((notes.toString() + "\n" + synchronized(Core.logs) { Core.logs.joinToString("\n") }).toByteArray()); z.closeEntry()
            }
            MediaScannerConnection.scanFile(c, arrayOf(f.path), null, null)
            Core.log("聲音測試存好了：${f.length() / 1024} KB"); to(4)
        } catch (e: Throwable) { why = "${e.message}"; Core.log("聲音測試沒成功：$e"); to(5) }
    }
    private fun head(n: Int): ByteArray {
        val o = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        o.put("RIFF".toByteArray()).putInt(36 + n).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16).put("data".toByteArray()).putInt(n)
        return o.array()
    }
    fun facts(c: Context, load: Int): String {
        val a = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return "v${BuildConfig.VERSION_NAME} ${Build.MODEL} ${Build.HARDWARE} ${Build.CPU_ABI} cores=${Runtime.getRuntime().availableProcessors()} android=${Build.VERSION.RELEASE}\n" +
            "volume=${a.getStreamVolume(AudioManager.STREAM_MUSIC)}/${a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)} aec=${android.media.audiofx.AcousticEchoCanceler.isAvailable()} load=$load rate=${AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)}\n"
    }
}
