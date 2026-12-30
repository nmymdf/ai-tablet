import app.xiaobao.*; import java.nio.file.*; import java.util.*;
/** whole conversations: idle, greeting, quiet, answers. The room is applied here. args: bot.raw(24k) seeds */
public class Conv { public static void main(String[] a) throws Exception { short[] bot=Try.rd(a[0]); int seeds=Integer.parseInt(a[1]); int stops=0,low=0,said=0,ok=0; double late=0; double db=a.length>2?Double.parseDouble(a[2]):0; boolean us=a.length>2; double talk=0; StringBuilder ev=new StringBuilder();
 for (int s=0;s<seeds;s++) { Random r=new Random(s); Echo e=new Echo(); Barge b=new Barge(); int lat=800+r.nextInt(5000); float g=.1f+r.nextFloat()*.5f, nz=20+r.nextInt(80); float drive=1+r.nextFloat()*3;
  float[] ir=new float[1600]; ir[0]=1; for(int i=1;i<1600;i++) ir[i]=(float)(r.nextGaussian()*Math.exp(-i/350.)*.1); 
  float[] room=new float[0];
  for (int c=0;c<4;c++) { for (int i=0;i<20+r.nextInt(50);i++) e.skip(1600); 
   e.opened(); long base=e.total(); int jit=r.nextInt(900); b.reset();
   // the plan of this conversation at 24 kHz
   int sec=26; short[] p=new short[sec*24000]; boolean[] sp=new boolean[sec*10+20]; int at=(int)(.7*24000); int[] len={1,2+r.nextInt(3),6+r.nextInt(8)};
   for (int l:len) { int from=r.nextInt(bot.length-l*24000-1); for(int i=0;i<l*24000&&at+i<p.length;i++){ p[at+i]=bot[from+i]; sp[(at+i)/2400]=true; } at+=l*24000+24000*(1+r.nextInt(3)); }
   byte[] pb=new byte[p.length*2]; for(int i=0;i<p.length;i++){pb[2*i]=(byte)p[i];pb[2*i+1]=(byte)(p[i]>>8);}
   float[] x=new float[p.length*2/3]; for(int i=0;i<x.length;i++){ double q=i*1.5; int k=(int)q; float v=(float)(p[k]+(k+1<p.length?(p[k+1]-p[k])*(q-k):0))/32768f; x[i]=(float)Math.tanh(drive*v)/drive; }
   float[] y=new float[x.length+1600]; for(int i=0;i<x.length;i++) if (x[i]!=0) for(int j=0;j<1600;j+= j<200?1:3) y[i+j]+=x[i]*ir[j];
   int uAt=-1; short[] u=null; float ug=0; if(us){ u=Try.rd("u/"+((s*4+c)%30)+".raw"); int lastFrom=at/2400-20-len[2]*10; int st=0; for(int z=sp.length-1;z>0;z--) if(sp[z]&&!sp[z-1]){st=z;break;} uAt=st+15+r.nextInt(len[2]*10-35); double ee=0; for(int z=st*1600;z<st*1600+len[2]*16000&&z<y.length;z++) ee+=y[z]*y[z]*g*g; ug=(float)(Math.sqrt(ee/(len[2]*16000))/.08*Math.pow(10,db/20)); said++; }
   boolean done=false; int w=0; float vol=1; float[] vs=new float[sec*10+20]; Arrays.fill(vs,1);
   for (int f=0;f<sec*10-5;f++) { int need=Math.min(pb.length,(int)((f*1600+1600+4000+r.nextInt(4000))*3)); need-=need%6; if(need>w){e.played(pb,w,need-w);w=need;}
     short[] m=new short[1600],o=new short[1600]; for(int j=0;j<1600;j++){ int k=f*1600+j-lat-jit; m[j]=(short)Math.max(-32768,Math.min(32767,(k>=0?y[k]*g*32767*vs[f]:0)+(uAt>=0&&f*1600+j-uAt*1600>=0&&f*1600+j-uAt*1600<u.length?u[f*1600+j-uAt*1600]*ug:0)+r.nextGaussian()*nz)); }
     e.clean(m,o,base+f*1600+1600+r.nextInt(500)); boolean t=sp[f]||(f>3&&sp[f-3]); if(t) talk+=.1; int d=b.step(t&&e.ready(),e.other,e.level,nz*1.1f,e.settled());
     if(d!=0) { if(d==1){low++;vol=Barge.LOW;} else vol=1; e.volume(vol); for(int z=f+3;z<vs.length;z++) vs[z]=vol; if(d==3&&uAt>=0&&f>=uAt&&f<=uAt+18){ if(!done){ok++;late+=(f-uAt)/10.;} done=true; break; } if(d==3){stops++; ev.append(String.format("seed%d conv%d %.1fs delay%d 真%d | ",s,c,f/10.,e.delay,lat));} } } } }
 if(us) System.out.printf("出聲 %d 次，停下 %d%%，平均 %.2f 秒%n",said,ok*100/said,late/Math.max(1,ok)); System.out.printf("說話 %.0f 秒 誤停 %d 降 %d%n%s%n",talk,stops,low,ev); } }
