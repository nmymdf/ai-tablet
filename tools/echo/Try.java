import app.xiaobao.Echo; import java.io.*; import java.nio.*; import java.nio.file.*;
/** args: list file with "mic.raw ref24.raw lat out.raw csv" per line. lat = position reported ahead of truth (samples16) */
public class Try { static short[] rd(String f) throws Exception { byte[] b=Files.readAllBytes(Paths.get(f)); short[] s=new short[b.length/2]; ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s); return s; }
 public static void main(String[] a) throws Exception { long t0=System.nanoTime(); double sec=0;
  for (String l: Files.readAllLines(Paths.get(a[0]))) { String[] q=l.split(" "); short[] m=rd(q[0]); byte[] r=Files.readAllBytes(Paths.get(q[1])); int warm=Integer.parseInt(q[2]);
   Echo e=new Echo(); ByteBuffer o=ByteBuffer.allocate(m.length*2).order(ByteOrder.LITTLE_ENDIAN); StringBuilder c=new StringBuilder(); int w=0; java.util.Random rn=new java.util.Random(1);
   for (int i=0;i+1600<=m.length;i+=1600) { int need=Math.min(r.length,(int)((i+1600+16000L)*3)); need-=need%6; if (need>w) { e.played(r,w,need-w); w=need; }
     short[] x=java.util.Arrays.copyOfRange(m,i,i+1600), y=new short[1600]; long pos=Math.min(i+1600+rn.nextInt(640), r.length/3);
     e.clean(x,y,pos); for (short v:y) o.putShort(v); c.append(String.format("%.2f %.1f %.1f %d %b\n",e.other,e.level,e.echo,e.delay,e.locked)); }
   Files.write(Paths.get(q[3]),o.array()); Files.write(Paths.get(q[4]),c.toString().getBytes()); sec+=m.length/16000.; }
  System.out.printf("load %.2f%%%n",(System.nanoTime()-t0)/1e7/sec); } }
