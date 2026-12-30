exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import time,glob
x=np.concatenate([x for _,_,x in C['neg'][:25]]).astype(np.float32); d=len(x)/16000; txt=open(A+'mid.txt').read(); open('k.txt','w').write(txt)
for tag,enc in(('int8',M+f'encoder-epoch-{e}-left-64.int8.onnx'),('fp32',M+f'encoder-epoch-{e}-left-64.onnx')):
  for th in(1,2):
    k=s.KeywordSpotter(tokens=M+'tokens.txt',encoder=enc,decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64'+('.int8' if tag=='int8' else '')+'.onnx',num_threads=th,keywords_file='k.txt',max_active_paths=10)
    st=k.create_stream(); st.accept_waveform(16000,x); t=time.time()
    while k.is_ready(st):
        k.decode_stream(st)
        if k.get_result(st): k.reset_stream(st)
    r=np.mean([bool(app(k,scene(q[2],.01,.001,i))) for i,q in enumerate(C['xb'])])
    print(tag,th,'%.1f%%'%(100*(time.time()-t)/d) if False else '%.2f%%'%(100*(time.time()-t)/d),'認得',round(float(r),2))
