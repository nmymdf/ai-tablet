import pickle,numpy as np,sherpa_onnx as s,collections
M='sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/';e='13-avg-2-chunk-16'
R=s.OnlineRecognizer.from_transducer(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,model_type='zipformer2')
rng=np.random.default_rng(0)
def dec(x):
    st=R.create_stream(); y=np.concatenate([np.zeros(8000),x,np.zeros(12000)]).astype(np.float32); y+=rng.standard_normal(len(y)).astype(np.float32)*.0005; st.accept_waveform(16000,y)
    while R.is_ready(st): R.decode_stream(st)
    return ' '.join(R.tokens(st))
C=pickle.load(open('s2.pkl','rb')); D=pickle.load(open('s3.pkl','rb'))
for n,L in(('小寶小寶',C['xb']),('Hi小寶',D['hixb']),('HiBoBo',D['hibb'])):
    c=collections.Counter(dec(x) for _,_,x in L); print('##',n,len(L)); 
    for k,v in c.most_common(26): print(v,k)
