exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import time
x=np.concatenate([x for _,_,x in C['neg'][:25]]).astype(np.float32); d=len(x)/16000
for p in(10,6,4,2):
    k=KW(open(A+'mid.txt').read(),p); st=k.create_stream(); st.accept_waveform(16000,x); t=time.process_time()
    while k.is_ready(st):
        k.decode_stream(st)
        if k.get_result(st): k.reset_stream(st)
    print(p,'%.1f%%'%(100*(time.process_time()-t)/d))
