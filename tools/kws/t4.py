import pickle,numpy as np,sherpa_onnx as s
pos,melo,neg=pickle.load(open('d.pkl','rb')); rng=np.random.default_rng(0)
M='sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/'; e='13-avg-2-chunk-16'
r=s.OnlineRecognizer.from_transducer(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,decoding_method='modified_beam_search')
def d(x,lead):
    st=r.create_stream(); x=np.concatenate([np.zeros(int(lead*16000)),x,np.zeros(16000)]).astype(np.float32); x+=rng.standard_normal(len(x)).astype(np.float32)*.0005
    st.accept_waveform(16000,x)
    while r.is_ready(st): r.decode_stream(st)
    return r.get_result(st)
for i in range(0,58,5): print(i,round(len(pos[i])/16000,2),d(pos[i],.5),'|',d(pos[i],1.5))
for i in range(18): print('m',i,round(len(melo[i])/16000,2),d(melo[i],.5),'|',d(melo[i],1.5))
