package android.media
import java.util.concurrent.locks.*
object AudioFormat { const val CHANNEL_OUT_MONO=4; const val ENCODING_PCM_16BIT=2 }
object AudioManager { const val STREAM_MUSIC=3 }
/** Behaves like Android 5: starts once the store is full, blocks when it is full, runs dry. */
class AudioTrack(s:Int,val rate:Int,c:Int,e:Int,val size:Int,m:Int) {
  companion object { const val STATE_INITIALIZED=1; const val MODE_STREAM=1; @JvmStatic fun getMinBufferSize(a:Int,b:Int,c:Int)=9600; var opened=0; val heard=java.io.ByteArrayOutputStream(); var dry=0; var vol=1f }
  init { opened++ }
  val state=1; private val q=java.util.ArrayDeque<Byte>(); private var going=false; private var dead=false; private var head=0; private val l=Object(); private var paused=false
  private val t=Thread { var n=System.nanoTime(); while(!dead){ n+=10_000_000; val w=(n-System.nanoTime())/1_000_000; if(w>0) Thread.sleep(w); synchronized(l){ if(going&&!paused){ var k=0; while(k<480&&q.isNotEmpty()){ heard.write(q.poll().toInt()); k++ }; head+=k/2; if(k<480) { dry++; while(k++<480) heard.write(0) }; l.notifyAll() } } } }.also{it.isDaemon=true}
  fun play(){ t.start() }
  fun write(b:ByteArray,o:Int,n:Int):Int { synchronized(l){ for(i in o until o+n){ while(q.size>=size&&!dead){ if(!going) going=true; l.wait(50) }; if(dead) return -3; q.add(b[i]) }; if(q.size>=size) going=true }; return n }
  val playbackHeadPosition:Int get()=synchronized(l){head}
  fun setStereoVolume(a:Float,b:Float):Int { vol=a; return 0 }
  fun pause(){ synchronized(l){paused=true} }; fun flush(){ synchronized(l){q.clear()} }; fun release(){ synchronized(l){dead=true; l.notifyAll()} }
}
