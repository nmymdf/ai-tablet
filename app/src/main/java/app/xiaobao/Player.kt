package app.xiaobao

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Plays 24 kHz mono speech. */
class Player {
    private val q = LinkedBlockingQueue<ByteArray>()
    private val rate = 24000
    @Volatile private var closed = false
    @Volatile private var endAt = 0L      // when everything written so far will have been heard
    @Volatile private var flush = false
    private val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    private val size = maxOf(min, rate * 2 / 5)
    private var track = make()

    private fun make() = AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM).also { it.play() }

    private val t = Thread {
        while (!closed) {
            if (flush) {
                flush = false; q.clear(); endAt = 0L
                try { track.pause(); track.flush(); track.play() } catch (e: Throwable) {}
            }
            val b = q.poll(100, TimeUnit.MILLISECONDS) ?: continue
            try {
                val now = System.currentTimeMillis()
                endAt = maxOf(endAt, now) + b.size * 1000L / (rate * 2)
                var off = 0
                while (off < b.size && !flush && !closed) {
                    val n = track.write(b, off, minOf(4800, b.size - off))
                    if (n < 0) throw IllegalStateException("write $n")
                    off += n
                }
            } catch (e: Throwable) {
                if (closed) break
                Core.log("播放出錯，重新開啟喇叭：${e.message}")
                try { track.release() } catch (x: Throwable) {}
                try { track = make() } catch (x: Throwable) { Thread.sleep(500) }
            }
        }
        try { track.release() } catch (e: Throwable) {}
    }.also { it.isDaemon = true; it.start() }

    fun play(b: ByteArray) { if (b.isNotEmpty()) q.offer(b) }
    /** A bundled prompt; padded so that a short clip always fills the speaker buffer and starts. */
    fun prompt(c: Context, res: Int) {
        val b = c.resources.openRawResource(res).use { it.readBytes() }
        play(b.copyOfRange(44, b.size)); play(ByteArray((size - (b.size - 44)).coerceAtLeast(0) / 2 * 2))
    }
    val busy: Boolean get() = q.isNotEmpty() || System.currentTimeMillis() < endAt + 350
    fun stop() { q.clear(); flush = true; endAt = 0L }
    fun close() { closed = true }
}
