exec(open('ev.py').read())
from scipy.signal import lfilter
A='/home/claude/ai-tablet/app/src/main/assets/kws/'
D3=pickle.load(open('s3.pkl','rb'))
L=[x for _,_,x in C['xb']]
def KW(txt,paths=10):
    open('k.txt','w').write(txt)
    return s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt',max_active_paths=paths)
def noise(n,seed):
    r=np.random.default_rng(seed); w=r.standard_normal(n); p=lfilter([1],[1,-.9],w); p/=p.std(); return .7*p+.3*w
def scene(x,lev,nz,seed,far=True):
    y=room(x) if far else x; y=y/np.sqrt((y**2).mean())*lev
    y=np.concatenate([np.zeros(24000),y,np.zeros(16000)]); y+=noise(len(y),seed)*nz
    return np.round(np.clip(y,-1,1)*32767).astype(np.int16)
def app(k,x16,agc=None):   # the app's own gate, 100 ms pieces
    st=k.create_stream(); fl=100.; op=0; pre=[]; got=[]
    for i in range(0,len(x16)-1599,1600):
        b=x16[i:i+1600].astype(np.float64); lv=np.sqrt((b**2).mean())
        fl=fl*.8+lv*.2 if lv<fl else fl*.995+lv*.005; fl=min(max(fl,5),1500); was=op
        op=15 if lv>fl*1.6+15 else max(0,op-1)
        f=(b/32768).astype(np.float32)
        if agc: f=agc(f)
        if op>0:
            if was==0:
                for p in pre: st.accept_waveform(16000,p)
                pre=[]
            st.accept_waveform(16000,f)
            while k.is_ready(st):
                k.decode_stream(st); r=k.get_result(st)
                if r: got.append(r); k.reset_stream(st)
        else: pre=(pre+[f])[-10:]
    return got
if __name__=='__main__':
    k=KW(open(A+'mid.txt').read())
    for lev,nz in((.05,.0005),(.02,.001),(.01,.001),(.01,.003),(.005,.0005),(.005,.001),(.003,.0005),(.003,.001)):
        a=[bool(app(k,scene(x,lev,nz,i))) for i,x in enumerate(L)]
        g=20
        st=[bool(hits(k,(scene(x,lev,nz,i)/32768.*min(30,.05/lev)).astype(np.float32))) for i,x in enumerate(L)]
        print(lev,nz,'SNR%.0f'%(20*np.log10(lev/nz)),'app %d%%'%(100*np.mean(a)),'放大不設門檻 %d%%'%(100*np.mean(st)),flush=True)
