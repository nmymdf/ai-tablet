src=open('tv2.py').read(); exec(src[:src.index("NEG+=")])
for k in K: K[k]=[w for w in K[k] if len(w)>2]
open('/home/claude/ai-tablet/app/src/main/assets/kws/vol.txt','w').write(L2(2,.12))
import soundfile as sf
for n,w in(('loud','大声一点'),('soft','小声一点')):
    for i in range(3,174,12):
        x=say(w,i,1.0); kk=mk(L2(2,.12))
        if hits(kk,x)==[n]: 
            y=np.concatenate([np.zeros(32000),x/abs(x).max()*.5,np.zeros(24000)]); sf.write(f'/home/claude/ai-tablet/ci/{n}.wav',y,16000,subtype='PCM_16'); print(n,i,len(x)/16000); break
