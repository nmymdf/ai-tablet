import pickle,numpy as np,sherpa_onnx as s
from scipy.signal import fftconvolve
pos,melo,neg=pickle.load(open('d.pkl','rb')); rng=np.random.default_rng(0)
def room(x):
    n=int(.4*16000); h=rng.standard_normal(n)*np.exp(-np.arange(n)/(.07*16000)); h[0]=6; y=fftconvolve(x,h/np.sqrt((h**2).sum()))[:len(x)+3000]; return (y/abs(y).max()*0.1)
W=('sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01-mobile/','12-avg-2-chunk-16')
N=('sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/','13-avg-2-chunk-16')
def kws(sf,tf,sm,tm,st,tt):
    L=[]
    for a in('x iǎo','x iáo'):
        for b in ('b ǎo','b áo'):
          for c in('x iǎo','x iáo'): L.append((f'{a} {b} {c} b ǎo',sf,tf))
    for a in('iǎo','iáo','ǎo'):
        for c in ('x iǎo','x iáo'): L.append((f'{a} b ǎo {c} b ǎo',sm,tm))
    if st:
        for c in('x iǎo','x iáo','j iǎo'): L.append((f'b ǎo {c} b ǎo',st,tt))
    return '\n'.join(f'{k} :{a} #{t} @小寶小寶' for k,a,t in L)+'\n'
far=[room(x) for x in pos+melo]
nz=[x+rng.standard_normal(len(x))*.006 for x in far]
for nm,(M,e) in(('wenet',W),('zh',N)):
  for cfg in((1.5,.15,1.5,.2,0,0),(1.5,.15,1.5,.15,1.5,.25),(2,.1,2,.15,2,.2),(2,.1,2,.1,2,.12)):
    open('k.txt','w').write(kws(*cfg))
    k=s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt')
    def hit(x):
        st=k.create_stream(); x=np.concatenate([np.zeros(12000),x,np.zeros(16000)]).astype(np.float32); x+=rng.standard_normal(len(x)).astype(np.float32)*.0007; n=0
        st.accept_waveform(16000,x)
        while k.is_ready(st):
            k.decode_stream(st)
            if k.get_result(st): n+=1; k.reset_stream(st)
        return n
    f=[hit(x) for x in neg]
    print(nm,cfg,'clean',sum(hit(x)>0 for x in pos+melo),'far',sum(hit(x)>0 for x in far),'noise',sum(hit(x)>0 for x in nz),'/76 false',sum(f),'by text',[sum(f[i*10:i*10+10]) for i in range(9)],flush=True)
