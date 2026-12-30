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
negT=['小宝宝今天晚上吃得很饱','这个小包很小，宝贵的东西不要放进去','我们小时候常常去河边抓鱼，后来搬到台北就很少去了','跑跑步，保持健康最重要','今天的新闻报导说，明天会下大雨，请大家小心','少宝少宝，消保会公告','宝宝睡了吗，小声一点','早报晚报都没有看到这个消息','小鸟飞到树上，小狗跑来跑去']
neg=[say(t,i) for t in negT for i in sids[::3]]
print('pos',len(pos),'neg',len(neg),'neg sec',sum(map(len,neg))/16000)
M='sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01-mobile/'
A='x iǎo b ǎo x iǎo b ǎo'; 
KW={'base':[A],'sandhi':[A,'x iáo b ǎo x iáo b ǎo','x iáo b ǎo x iǎo b ǎo']}
np.save('pos.npy',np.array(pos,dtype=object),allow_pickle=True)
for kn,ks in KW.items():
  for sc,th in ((1.0,.25),(1.5,.25),(2.0,.2),(2.5,.15)):
    open('k.txt','w').write('\n'.join(f'{k} :{sc} #{th} @小寶小寶' for k in ks)+'\n')
    k=s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+'encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx',decoder=M+'decoder-epoch-12-avg-2-chunk-16-left-64.onnx',joiner=M+'joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx',num_threads=1,keywords_file='k.txt',provider='cpu')
    def hit(x):
        st=k.create_stream(); x=np.concatenate([np.zeros(8000),x,np.zeros(12800)]).astype(np.float32)
        x+=rng.standard_normal(len(x)).astype(np.float32)*.001; st.accept_waveform(16000,x); n=0
        while k.is_ready(st):
            k.decode_stream(st)
            if k.get_result(st): n+=1; k.reset_stream(st)
        return n
    t=time.time(); c=sum(hit(x)>0 for x in pos); f=sum(hit(room(x))>0 for x in pos)
    nz=sum(hit(room(x)+rng.standard_normal(len(x)+3000).astype(np.float32)*.008)>0 for x in pos)
    ng=sum(hit(x) for x in neg)
    print(kn,sc,th,'clean',c,'far',f,'far+noise',nz,'/',len(pos),'false',ng,flush=True)
