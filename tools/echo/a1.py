exec(open('/home/claude/echo/scenes.py').read()); import subprocess
L=[]
for j,(db) in enumerate((None,0,-10,-20)):
    u=None if db is None else say('小宝小宝',3,1.0); make(f's{j}',u,6.0,db or 0,5); L.append(f'{O}s{j}.mic {O}bot.raw 0 {O}s{j}.out {O}s{j}.csv')
open(O+'l.txt','w').write('\n'.join(L)); print(subprocess.run(['java','-cp','/home/claude/echo','Try',O+'l.txt'],capture_output=True,text=True).stdout)
for j in range(4):
    c=[l.split() for l in open(O+f's{j}.csv')]; m=np.fromfile(O+f's{j}.mic','<i2').astype(float); o=np.fromfile(O+f's{j}.out','<i2').astype(float)
    print(j,'delay',c[-1][3:],'降低dB',[round(20*np.log10(rms_(m[i:i+16000])/max(1,rms_(o[i:i+16000]))),1) for i in range(0,len(m)-16000,16000)][:12]); print('  other',' '.join(r[0] for r in c[40:85]))
