import re
s=open('t2.py').read()
i=s.index("W='sherpa"); pre=s[:i]
exec(pre)
import soundfile as sf
N='sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/'; W='sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01-mobile/'
V=['x iǎo b ǎo x iǎo b ǎo','x iáo b ǎo x iáo b ǎo','x iáo b ǎo x iǎo b ǎo']
import pickle; pickle.dump((pos,melo,neg),open('d.pkl','wb'))
def mk(M,e,sc,th,V=V):
    open('k.txt','w').write('\n'.join(f'{k} :{sc} #{th} @小寶小寶' for k in V)+'\n')
    return s_.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt')
import sherpa_onnx as s_
def hit(k,x,lead,tail,ns,g=1):
    st=k.create_stream(); x=np.concatenate([np.zeros(int(lead*16000)),x*g,np.zeros(int(tail*16000))]).astype(np.float32)
    x+=rng.standard_normal(len(x)).astype(np.float32)*ns; n=0
    for a in range(0,len(x),1600):
        st.accept_waveform(16000,x[a:a+1600])
        while k.is_ready(st):
            k.decode_stream(st)
            if k.get_result(st): n+=1; k.reset_stream(st)
    return n
for nm,M,e in(('wenet',W,'12-avg-2-chunk-16'),('zh',N,'13-avg-2-chunk-16')):
    k=mk(M,e,1.5,.15)
    for lead,tail,ns,g in((.5,.8,.0005,1),(.5,2,.0005,1),(1.5,2,.0005,1),(.5,2,.003,1),(1,2,.0005,2.5),(1,2,0,1)):
        print(nm,lead,tail,ns,g,sum(hit(k,x,lead,tail,ns,g)>0 for x in pos),sum(hit(k,x,lead,tail,ns,g)>0 for x in melo),flush=True)
