exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import time,onnxruntime as ort,glob
x=np.concatenate([x for _,_,x in C['neg'][:25]]).astype(np.float32); d=len(x)/16000
for p in(10,4,1):
  for f in('mid','vol'):
    k=KW(open(A+f+'.txt').read(),p); st=k.create_stream(); st.accept_waveform(16000,x); t=time.time(); c=time.process_time()
    while k.is_ready(st):
        k.decode_stream(st)
        if k.get_result(st): k.reset_stream(st)
    print(p,f,'牆鐘 %.2f%% 處理器 %.2f%%'%(100*(time.time()-t)/d,100*(time.process_time()-c)/d))
