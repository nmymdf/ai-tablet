package app.xiaobao

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** How each person of the house says the name. Only a few numbers are kept, never the sound. */
object Names {
    class One(val word: String, val ex: List<Array<FloatArray>>)
    const val TIMES = 5
    const val MOST = 6
    @Volatile var list: List<One> = emptyList(); private set
    private fun file(c: Context) = File(c.filesDir, "names.bin")
    fun load(c: Context) {
        list = try {
            DataInputStream(file(c).inputStream().buffered()).use { i -> List(i.readInt()) { One(i.readUTF(), List(i.readInt()) { Array(i.readInt()) { FloatArray(i.readInt()) { i.readFloat() } } }) } }
        } catch (e: Throwable) { emptyList() }
    }
    private fun save(c: Context, l: List<One>) {
        DataOutputStream(file(c).outputStream().buffered()).use { o -> o.writeInt(l.size)
            l.forEach { n -> o.writeUTF(n.word); o.writeInt(n.ex.size); n.ex.forEach { e -> o.writeInt(e.size); e.forEach { f -> o.writeInt(f.size); f.forEach { o.writeFloat(it) } } } } }
        list = l
    }
    fun forget(c: Context) { file(c).delete(); list = emptyList(); Core.changed() }
    fun ear() = Name().also { e -> list.forEach { n -> e.teach(n.word, n.ex) } }

    // ---- teaching: he says it five times
    @Volatile var word = ""; private set         // what is being taught, or empty
    @Volatile var count = 0; private set
    @Volatile var note = ""; private set
    private val got = ArrayList<Array<FloatArray>>()
    private val ring = ArrayDeque<ShortArray>(); private var voiced = 0; private var quiet = 0
    fun begin(w: String) { got.clear(); ring.clear(); voiced = 0; quiet = 0; count = 0; note = ""; word = w; Core.changed() }
    fun stop() { word = ""; Core.changed() }
    /** One piece from the microphone; true when the last example has been taken. */
    fun hear(c: Context, b: ShortArray, sound: Boolean): Boolean {
        ring.addLast(b.copyOf()); while (ring.size > 28) ring.removeFirst()
        if (sound) { voiced++; quiet = 0; return false }
        if (voiced == 0) return false
        if (++quiet < 5) return false
        val n = voiced; voiced = 0; quiet = 0
        if (n < 3) return false
        val x = ShortArray(ring.sumOf { it.size }); var o = 0; ring.forEach { it.copyInto(x, o); o += it.size }; ring.clear()
        val e = try { Name.example(x) } catch (t: Throwable) { null }
        if (n > 22 || e == null) { note = if (n > 22) "太長了，只喊名字就好" else "沒聽清楚，再喊一次"; Core.changed(); return false }
        // a cough or another sentence is unlike the others
        if (got.isNotEmpty()) { val d = got.minOf { Name.apart(it, e) }; if (d > 8.2f) { note = "跟剛才不太一樣，再喊一次"; Core.log("教名字：差 $d"); Core.changed(); return false } }
        got.add(e); count = got.size; note = ""; Core.log("教名字 $word：第 $count 次"); Core.changed()
        if (got.size < TIMES) return false
        save(c, (list + One(word, got.toList())).takeLast(MOST)); Core.log("記住了：$word，共 ${list.size} 組"); word = ""; Core.changed()
        return true
    }
}
