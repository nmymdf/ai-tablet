import os,sys; os.chdir('/home/claude/kws')
src=open('w1.py').read().split("if __name__=='__main__'")[0]; exec(src)
from scipy.signal import resample_poly,fftconvolve,butter,sosfilt
O='/home/claude/echo/d/'; os.makedirs(O,exist_ok=True)
import glob
mm=glob.glob('vits-melo-tts-zh_en/*.onnx'); mm=[m for m in mm if 'int8' not in m][0]
cfg=s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=mm,lexicon='vits-melo-tts-zh_en/lexicon.txt',tokens='vits-melo-tts-zh_en/tokens.txt'),num_threads=2))
if not os.path.exists(O+'bot.npy'):
    t=s.OfflineTts(cfg); a=t.generate('今天台北多云,气温大约十八度,下午有机会下雨。明天会稍微变冷,最低温度只有十四度,早晚温差比较大,出门的时候记得多带一件外套。后天开始天气慢慢转晴,周末适合到户外走走。另外山区可能有浓雾,开车请特别注意安全。',sid=0,speed=1.0)
    x=np.array(a.samples); x=resample_poly(x,24000//600,a.sample_rate//600) if a.sample_rate%600==0 else resample_poly(x,240,441); np.save(O+'bot.npy',x/abs(x).max()*.85)
bot=np.load(O+'bot.npy')
def device(x24,lat,seed,drive=2.0,loud=.12):
    r=np.random.default_rng(seed); y=resample_poly(x24,2,3)
    y=sosfilt(butter(2,450,'hp',fs=16000,output='sos'),y); y=np.tanh(drive*y+.15*drive*y**2)/drive      # small overdriven loudspeaker
    ir=np.zeros(2400); ir[0]=1; t=np.arange(2400); ir+=r.standard_normal(2400)*np.exp(-t/420)*.12; ir[37]=.4*r.choice([-1,1])
    y=fftconvolve(y,ir)[:len(y)]; y=y/np.sqrt((y**2).mean())*loud
    return np.concatenate([np.zeros(lat),y])
def rms_(x): return np.sqrt((x**2).mean())
def make(name,user,at,db,seed,lat=2600,loud=.12,nz=.0015):
    ec=device(bot,lat,seed,loud=loud); n=len(ec)//1600*1600; m=ec[:n].copy()+noise(n,seed)*nz
    if user is not None:
        u=room(user); u=u/rms_(u)*loud*10**(db/20); k=int(at*16000); m[k:k+len(u)]+=u[:max(0,n-k)]
    m=np.clip(m,-1,1); (m*32767).astype('<i2').tofile(O+name+'.mic'); (bot*32767).astype('<i2').tofile(O+'bot.raw')
    return n
