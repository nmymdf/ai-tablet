exec(open('b1.py').read().split("for f in('bye'")[0]); import collections
R=s.OnlineRecognizer.from_transducer(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,model_type='zipformer2')
def dec(x):
    st=R.create_stream(); st.accept_waveform(16000,np.concatenate([x,np.zeros(8000)]).astype(np.float32))
    while R.is_ready(st): R.decode_stream(st)
    return ' '.join(R.tokens(st))
for w in('退下','再见','没事了','掰掰'):
    print(w,collections.Counter(dec(scene(say(w,i,1.0),.03,.0008,i)/32768.) for i in range(3,174,4)).most_common(16))
