package app.xiaobao

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Plays 24 kHz mono speech. */
class Player(private val echo: Echo? = null) {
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
    @Volatile private var track: AudioTrack? = null     // only open while there is something to say
    /** During a conversation the loudspeaker never pauses, so that its echo can be followed; quiet is played instead. */
    @Volatile var hold = false
    /** Plugged in, the loudspeaker stays awake: waking it makes a crack. */
    @Volatile var awake = false
    @Volatile private var base = 0L           // echo samples before this loudspeaker session
    @Volatile private var loud = 1f; @Volatile private var loudNow = 1f
    fun duck(on: Boolean) { loud = if (on) Barge.LOW else 1f; echo?.volume(loud); try { track?.setStereoVolume(loud, loud) } catch (e: Throwable) {} }
    /** How much of the sound given to the echo canceller has been played, or -1. */
    fun pos(): Long {
        if (deaf) return (echo?.total() ?: 0L) - maxOf(0L, endAt - System.currentTimeMillis()) * 16
        val t = track ?: return -1
        return try { base + (t.playbackHeadPosition.toLong() and 0xffffffffL) * 2 / 3 } catch (e: Throwable) { -1 }
    }
    // everything given to it is numbered in bytes, so that a part of an answer can still be taken back
    private var taken = 0L
    @Volatile var given = 0L; private set
    @Volatile private var cutFrom = Long.MAX_VALUE; @Volatile private var cutTo = Long.MAX_VALUE
    /** Do not play from here on (up to what has been given so far). */
    fun cut(from: Long) { cutTo = given; cutFrom = from }

    private fun open(): AudioTrack? {
        track?.let { return it }
        val t = try { AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM) } catch (e: Throwable) { why = "${e.message}"; return null }
        if (t.state != AudioTrack.STATE_INITIALIZED) { why = "state ${t.state} size $size"; t.release(); return null }
        wrote = 0L; sent = 0L; voiceTo = 0L; base = echo?.total() ?: 0L; echo?.opened(); t.setStereoVolume(loud, loud)
        t.play(); track = t; endAt = System.currentTimeMillis()
        put(t, ByteArray(rate / 5), 0, rate / 5)             // lets the loudspeaker wake up quietly
        return t
    }
    private fun put(t: AudioTrack, b: ByteArray, off: Int, n: Int): Int { val k = t.write(b, off, n); if (k > 0) { echo?.played(b, off, k); sent += k / 2 }; return k }
    // what is really being heard: how far the loudspeaker is, and where the last voice ends (in samples of this session)
    @Volatile private var sent = 0L; @Volatile private var voiceTo = 0L; @Volatile private var writing = false; @Volatile private var heardAt = 0L
    private fun head(t: AudioTrack) = t.playbackHeadPosition.toLong() and 0xffffffffL
    @Volatile private var fill = false; private var wrote = 0L
    private fun start(k: AudioTrack) { fill = false; var n = 0; while (k.playbackHeadPosition == 0 && n < size + quiet.size && !flush && !closed) { if (put(k, quiet, 0, quiet.size) < 0) break; n += quiet.size } }
    private val quiet = ByteArray(rate / 5)                       // 100 ms
    private fun shut() { try { track?.release() } catch (e: Throwable) {}; track = null }

    private val t = Thread {
        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (e: Throwable) {}
        while (!closed) {
            try {
                if (flush) { flush = false; endAt = 0L; voiceEnd = 0L; carry = null; try { track?.setStereoVolume(0f, 0f); if (track != null) Thread.sleep(25); track?.pause(); track?.flush() } catch (e: Throwable) {}; shut() }
                if (warm) { warm = false; if (!deaf) open() }
                val keep = (hold || awake) && !deaf
                var x = q.poll(if (keep || deaf) 40 else 100, TimeUnit.MILLISECONDS)
                if (x != null) {                  // was this part taken back?
                    val a = taken; val b = a + x!!.size; taken = b
                    if (b > cutFrom && a < cutTo) {
                        val n = ((cutFrom - a).coerceAtLeast(0) / 2 * 2).toInt()
                        if (n == 0) continue
                        x = x!!.copyOf(n); val f = minOf(720, n / 2)
                        for (i in 0 until f) { val o = n - 2 - 2 * i; val s = ((x!![o].toInt() and 255) or (x!![o + 1].toInt() shl 8)) * i / f; x!![o] = s.toByte(); x!![o + 1] = (s shr 8).toByte() }
                    }
                }
                if (x == null) {
                    if (deaf && hold) { if (endAt - System.currentTimeMillis() < 150) { echo?.played(quiet, 0, quiet.size); more(quiet.size, false) }; continue }
                    if (keep) {                   // never less than a little quiet in the loudspeaker's store
                        val k = open(); if (k == null) { Thread.sleep(300); continue }; rested = true
                        if (k.playbackHeadPosition == 0) {      // it only begins to play once its store is full
                            if (fill || (wrote > 0 && System.currentTimeMillis() - wrote > 250) || (awake && !hold)) start(k)
                        } else if (sent - head(k) < rate / 4) { if (put(k, quiet, 0, quiet.size) < 0) shut(); more(quiet.size, false) }
                        continue
                    }
                    if (fill && !deaf) track?.let { if (it.playbackHeadPosition == 0) start(it) }
                    if (!rested && !deaf) { rested = true; track?.write(ByteArray(rate / 5), 0, rate / 5) }      // ends in silence, not in a crackle
                    if (track != null && System.currentTimeMillis() > endAt + 4000) shut(); continue }
                carry?.let { h -> x = byteArrayOf(h) + x!!; carry = null }        // half a sample left over would turn everything after it into noise
                if (x!!.size % 2 == 1) { carry = x!!.last(); x = x!!.copyOf(x!!.size - 1) }
                val b: ByteArray = x!!; rested = false
                if (deaf) {                       // the emulator's loudspeaker got stuck: only keep the time
                    more(b.size, true); echo?.played(b, 0, b.size)
                    while (System.currentTimeMillis() < endAt - 300 && !flush && !closed) Thread.sleep(20)
                    continue
                }
                var tries = 0
                var k = open()
                while (k == null && tries++ < (if (BuildConfig.HOOKS) 3 else 20) && !flush && !closed) { Thread.sleep(250); k = open() }
                if (k == null && BuildConfig.HOOKS) { deaf = true; Core.log("模擬器喇叭卡住"); continue }
                if (k == null) { if (!flush && !closed) { q.clear(); taken = given; Core.log("喇叭打不開（$why）") }; continue }     // do not wait again for every piece
                more(b.size, true); writing = true
                var off = 0; var broken = 0
                while (off < b.size && !flush && !closed) {
                    val n = put(k!!, b, off, minOf(4800, b.size - off))
                    if (n < 0) {                                      // the loudspeaker went away: open it again and go on from here
                        Core.log("喇叭中斷 $n，接著播"); shut(); Thread.sleep(100); k = open()
                        if (k == null || broken++ > 3) throw IllegalStateException("write $n")
                        continue
                    }
                    off += n; voiceTo = sent; wrote = System.currentTimeMillis()
                }
                writing = false
            } catch (e: Throwable) { writing = false; Core.log("播放出錯，重新開啟喇叭：${e.message}"); shut() }
        }
        shut()
    }.also { it.isDaemon = true; it.start() }

    @Volatile private var voiceEnd = 0L       // like endAt, without the quiet that is only there to keep it going
    private fun more(bytes: Int, voice: Boolean) { endAt = maxOf(endAt, System.currentTimeMillis()) + bytes * 1000L / (rate * 2); if (voice) voiceEnd = endAt }
    /** In small pieces, so that every one can still be taken back. */
    @Synchronized fun play(b: ByteArray) { var i = 0; while (i < b.size) { val n = minOf(4800, b.size - i); given += n; q.offer(if (n == b.size) b else b.copyOfRange(i, i + n)); i += n } }
    /** Opens the loudspeaker beforehand. */
    fun warmUp() { warm = true }
    /** A short sentence; padded so that it always fills the speaker buffer and starts. */
    fun clip(b: ByteArray) { play(b); fill = true }
    /** Its voice can still be heard. */
    val busy: Boolean get() {
        val now = System.currentTimeMillis(); val t = track
        if (deaf || t == null) return q.isNotEmpty() || now < maxOf(if (deaf) voiceEnd else 0L, heardAt) + 350
        val more = try { head(t) < voiceTo } catch (e: Throwable) { false }
        // a loudspeaker that is stuck must not keep it silent for ever
        if (q.isNotEmpty() || writing || (more && now < voiceEnd + 5000)) { heardAt = now; return true }
        return now < heardAt + 350
    }
    @Synchronized fun stop() { cutTo = given; cutFrom = 0L; flush = true; endAt = 0L; voiceEnd = 0L; voiceTo = 0L; heardAt = 0L }
    fun close() { closed = true }
}
