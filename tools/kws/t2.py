import sherpa_onnx as s,numpy as np,time,os
from scipy.signal import resample_poly,fftconvolve
rng=np.random.default_rng(1)
D='vits-zh-aishell3/'
fs=[f for f in os.listdir(D) if f.endswith('.onnx')]; m=[f for f in fs if 'int8' not in f][0]
tts=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=D+m,lexicon=D+'lexicon.txt',tokens=D+'tokens.txt'),num_threads=2)))
def say(t,sid,sp=1.0):
    a=tts.generate(t,sid=sid,speed=sp); x=np.array(a.samples,dtype=np.float32)
    from math import gcd; g=gcd(16000,a.sample_rate)
    x=resample_poly(x,16000//g,a.sample_rate//g); return x/ (abs(x).max()+1e-6)*0.3
def room(x):
    n=int(.4*16000); h=rng.standard_normal(n)*np.exp(-np.arange(n)/(.07*16000)); h[0]=6; y=fftconvolve(x,h/np.sqrt((h**2).sum()))[:len(x)+3000]; return (y/abs(y).max()*0.1).astype(np.float32)
sids=list(range(0,174,6))
pos=[(say('小宝小宝',i,sp)) for i in sids for sp in (0.9,1.2)]
D='vits-melo-tts-zh_en/'
t2=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=D+'model.onnx',lexicon=D+'lexicon.txt',tokens=D+'tokens.txt'),num_threads=2)))
def say2(t,sp):
    a=t2.generate(t,sid=0,speed=sp); x=resample_poly(np.array(a.samples,dtype=np.float32),160,441) if a.sample_rate==44100 else np.array(a.samples,dtype=np.float32)
    return x/abs(x).max()*.3
melo=[say2(t,sp) for sp in (.8,.9,1,1.1,1.2,1.3) for t in ('小宝小宝','小宝小宝。','小宝，小宝！')]
import soundfile as sf; sf.write('melo.wav',melo[6],16000); sf.write('ai3.wav',pos[4],16000)
negT=['小宝宝今天晚上吃得很饱','这个小包很小，宝贵的东西不要放进去','我们小时候常常去河边抓鱼，后来搬到台北就很少去了','跑跑步，保持健康最重要','今天的新闻报导说，明天会下大雨，请大家小心','少宝少宝，消保会公告','宝宝睡了吗，小声一点','早报晚报都没有看到这个消息','小鸟飞到树上，小狗跑来跑去']
neg=[say(t,i) for t in negT for i in sids[::3]]
print('pos',len(pos),'neg',len(neg),'neg sec',sum(map(len,neg))/16000)

W='sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01-mobile/'; N='sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/'
V=['x iǎo b ǎo x iǎo b ǎo','x iáo b ǎo x iáo b ǎo','x iáo b ǎo x iǎo b ǎo']
for nm,M,e,q in (('wenet',W,'12-avg-2-chunk-16',''),('zhen16',N,'13-avg-2-chunk-16',''),('zhen8',N,'13-avg-2-chunk-8','')):
  for sc,th in ((1.0,.25),(1.5,.15),(2.0,.1),(3,.1),(3,.05)):
    open('k.txt','w').write('\n'.join(f'{k} :{sc} #{th} @小寶小寶' for k in V)+'\n')
    k=s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt',provider='cpu')
    def hit(x):
        st=k.create_stream(); x=np.concatenate([np.zeros(8000),x,np.zeros(12800)]).astype(np.float32)
        x+=rng.standard_normal(len(x)).astype(np.float32)*.0005; st.accept_waveform(16000,x); n=0
        while k.is_ready(st):
            k.decode_stream(st)
            if k.get_result(st): n+=1; k.reset_stream(st)
        return n
    t=time.time()
    r=[sum(hit(x)>0 for x in L) for L in (pos,melo,[room(x) for x in pos],[room(x) for x in melo])]
    dt=time.time()-t
    print(nm,sc,th,'clean',r[0],'/',len(pos),'melo',r[1],'/',len(melo),'far',r[2],'melo far',r[3],'false',sum(hit(x) for x in neg),flush=True)
