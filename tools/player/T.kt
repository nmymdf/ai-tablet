import app.xiaobao.*; import android.media.AudioTrack
fun tone(ms:Int)=ByteArray(ms*48).also{ for(i in 0 until it.size/2){ val v=(8000*Math.sin(i*300*6.2832/24000)).toInt(); it[2*i]=v.toByte(); it[2*i+1]=(v shr 8).toByte() } }
fun wait(p:Player):Long { val a=System.currentTimeMillis(); Thread.sleep(60); while(p.busy) Thread.sleep(5); return System.currentTimeMillis()-a }
fun loud():Int { val h=AudioTrack.heard.toByteArray(); var n=0; for(i in 0 until h.size/960) if((0 until 480).any{ Math.abs((h[i*960+2*it].toInt() and 255) or (h[i*960+2*it+1].toInt() shl 8))>500 }) n++; return n*20 }
fun main(){ val p=Player(); p.warmUp(); Thread.sleep(500)
  p.clip(tone(600)); println("我在 600 毫秒 → 摀耳朵 ${wait(p)} 毫秒，已播出 ${loud()} 毫秒")
  Thread.sleep(300); for(i in 0 until 20){ p.play(tone(200)); if(i%5==4) Thread.sleep(250) }; println("回答 4000 毫秒 → 再忙 ${wait(p)}，累計播出 ${loud()}")
  p.play(tone(5000)); Thread.sleep(1500); p.stop(); Thread.sleep(200); println("停止後忙=${p.busy}"); System.exit(0) }
