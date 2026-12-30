import app.xiaobao.*; import java.nio.file.*; import java.util.*;
/** echo.raw user.raw ref24 out csv : closed loop with the volume really going down */
public class Loop { public static void main(String[] a) throws Exception {
  for (String l: Files.readAllLines(Paths.get(a[0]))) { String[] q=l.split(" "); short[] e=Try.rd(q[0]),u=Try.rd(q[1]); byte[] r=Files.readAllBytes(Paths.get(q[2])); int warm=Integer.parseInt(q[3]);
   Echo k=new Echo(); Barge b=new Barge(); Random rn=new Random(2); int w=0; float g=1; float[] gs=new float[e.length/1600+9]; Arrays.fill(gs,1); StringBuilder s=new StringBuilder();
   for (int f=0;(f+1)*1600<=e.length;f++) { int i=f*1600; int need=Math.min(r.length,(int)((i+17600L)*3)); need-=need%6; if (need>w){k.played(r,w,need-w);w=need;}
     short[] x=new short[1600],y=new short[1600]; for(int j=0;j<1600;j++) x[j]=(short)Math.max(-32768,Math.min(32767,e[i+j]*gs[f]+u[i+j]));
     k.clean(x,y,Math.min(i+1600+rn.nextInt(640),r.length/3)); int d=b.step(k.ready(),k.other,k.level,40,k.settled()); 
     if (d!=0) { s.append(d+"@"+f+" "); if (d==Barge.LOWER) { g=Barge.LOW; k.volume(g);} if (d==Barge.BACK){g=1;k.volume(1);} if (d==Barge.STOP) break; for(int z=f+3;z<gs.length;z++) gs[z]=g; } }
   System.out.println(q[4]+" "+s); } } }
