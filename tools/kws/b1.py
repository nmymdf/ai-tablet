exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import soundfile as sf
k=KW(open(A+'vol.txt').read())
def feed(x,lead):
    st=k.create_stream(); x=np.concatenate([np.zeros(int(lead*16000)),x,np.zeros(48000)]).astype(np.float32); o=[]
    for i in range(0,len(x)-1599,1600):
        st.accept_waveform(16000,x[i:i+1600])
        while k.is_ready(st):
            k.decode_stream(st); r=k.get_result(st)
            if r: o.append((r,round((i+1600)/16000-lead,1))); k.reset_stream(st)
    return o
for f in('bye','loud','soft','stop'):
    x=sf.read('/home/claude/ai-tablet/ci/'+f+'.wav')[0]; e=[i/10 for i in range(len(x)//1600) if abs(x[i*1600:i*1600+1600]).max()>.02]; print(f,e[0],e[-1],[feed(x,l) for l in(0,.33,1,4.1,7.2,9)])
r=[]
for i in range(3,174,6):
    for w in('退下','去休息','没事了','不用了','再见','停下来'):
        x=scene(say(w,i,1.0),.03,.0008,i)/32768.; r.append((w,[h for h,_ in feed(x,2)]))
for w in dict.fromkeys(a for a,_ in r): L=[b for a,b in r if a==w]; print(w,'%d%%'%(100*np.mean([bool(set(b)&{'bye','stop'}) for b in L])))
