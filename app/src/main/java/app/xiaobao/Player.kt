package app.xiaobao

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
    // a second and a half: with the screen off the tablet runs slowly and the network comes in gusts
    private val size: Int get() = maxOf(rate * 3,
        AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))
    private var why = ""
    private var deaf = false
    private var rested = true
    @Volatile private var warm = false
    private var carry: Byte? = null
    private var track: AudioTrack? = null     // only open while there is something to say

    private fun open(): AudioTrack? {
        track?.let { return it }
        val t = try { AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM) } catch (e: Throwable) { why = "${e.message}"; return null }
        if (t.state != AudioTrack.STATE_INITIALIZED) { why = "state ${t.state} size $size"; t.release(); return null }
        t.play(); track = t
        t.write(ByteArray(rate / 10), 0, rate / 10)             // lets the loudspeaker wake up quietly
        return t
    }
    private fun shut() { try { track?.release() } catch (e: Throwable) {}; track = null }

    private val t = Thread {
        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (e: Throwable) {}
        while (!closed) {
            try {
                if (flush) { flush = false; endAt = 0L; voiceEnd = 0L; carry = null; try { track?.setStereoVolume(0f, 0f); if (track != null) Thread.sleep(25); track?.pause(); track?.flush() } catch (e: Throwable) {}; shut() }
                if (warm) { warm = false; if (!deaf) open() }
                var x = q.poll(100, TimeUnit.MILLISECONDS)
                if (x == null) {
                    if (!rested && !deaf) { rested = true; track?.write(ByteArray(rate / 5), 0, rate / 5) }      // ends in silence, not in a crackle
                    if (track != null && System.currentTimeMillis() > endAt + 4000) shut(); continue }
                carry?.let { h -> x = byteArrayOf(h) + x!!; carry = null }        // half a sample left over would turn everything after it into noise
                if (x!!.size % 2 == 1) { carry = x!!.last(); x = x!!.copyOf(x!!.size - 1) }
                val b: ByteArray = x!!; rested = false
                if (deaf) {                       // the emulator's loudspeaker got stuck: only keep the time
                    endAt = maxOf(endAt, System.currentTimeMillis()) + b.size * 1000L / (rate * 2); if (b !== pad) voiceEnd = endAt
                    while (System.currentTimeMillis() < endAt - 300 && !flush && !closed) Thread.sleep(20)
                    continue
                }
                var tries = 0
                var k = open()
                while (k == null && tries++ < (if (BuildConfig.HOOKS) 3 else 20) && !flush && !closed) { Thread.sleep(250); k = open() }
                if (k == null && BuildConfig.HOOKS) { deaf = true; Core.log("模擬器喇叭卡住"); continue }
                if (k == null) { if (!flush && !closed) { q.clear(); Core.log("喇叭打不開（$why）") }; continue }     // do not wait again for every piece
                endAt = maxOf(endAt, System.currentTimeMillis()) + b.size * 1000L / (rate * 2); if (b !== pad) voiceEnd = endAt
                var off = 0; var broken = 0
                while (off < b.size && !flush && !closed) {
                    val n = k!!.write(b, off, minOf(4800, b.size - off))
                    if (n < 0) {                                      // the loudspeaker went away: open it again and go on from here
                        Core.log("喇叭中斷 $n，接著播"); shut(); Thread.sleep(100); k = open()
                        if (k == null || broken++ > 3) throw IllegalStateException("write $n")
                        continue
                    }
                    off += n
                }
            } catch (e: Throwable) { Core.log("播放出錯，重新開啟喇叭：${e.message}"); shut() }
        }
        shut()
    }.also { it.isDaemon = true; it.start() }

    fun play(b: ByteArray) { tail = 600; add(b) }
    private fun add(b: ByteArray) { if (b.isNotEmpty()) q.offer(b) }
    /** Opens the loudspeaker beforehand. */
    fun warmUp() { warm = true }
    /** A short sentence; padded so that it always fills the speaker buffer and starts. */
    /** A short sentence of its own. The silence after it only fills the loudspeaker's store: it is not speaking then, and must listen. */
    fun clip(b: ByteArray) { pad = null; add(b); val s = ByteArray((size - b.size).coerceAtLeast(0) / 2 * 2); pad = s; tail = 300; add(s) }
    /** Sound of an answer. */
    @Volatile private var pad: ByteArray? = null
    @Volatile private var voiceEnd = 0L; @Volatile private var tail = 600
    val busy: Boolean get() = q.any { it !== pad } || System.currentTimeMillis() < voiceEnd + tail
    fun stop() { q.clear(); flush = true; endAt = 0L; voiceEnd = 0L }
    fun close() { closed = true }
}
