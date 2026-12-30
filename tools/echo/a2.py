exec(open('/home/claude/echo/scenes.py').read()); import subprocess
W=['停','停止','等一下','小宝小宝','不要说了','退下']
kv=KW(open(A+'vol.txt').read()); L=[]; meta=[]
for wi,w in enumerate(W):
    for db in(3,-6,-12,-18):
        for q in range(8):
            i=3+q*21; nm=f'b{wi}_{db}_{q}'; at=5+q*.9; u=say(w,i,1.0); make(nm,u,at,db,q*31+wi,lat=1200+q*700)
            L.append(f'{O}{nm}.mic {O}bot.raw 0 {O}{nm}.out {O}{nm}.csv'); meta.append((w,db,at,nm))
for q in range(24):
    nm=f'n{q}'; make(nm,None,0,0,q*13+1,lat=1000+q*300,loud=[.05,.12,.25][q%3],nz=[.0008,.003][q%2]); L.append(f'{O}{nm}.mic {O}bot.raw 0 {O}{nm}.out {O}{nm}.csv'); meta.append((None,0,0,nm))
open(O+'l.txt','w').write('\n'.join(L)); print(subprocess.run(['java','-cp','/home/claude/echo','Try',O+'l.txt'],capture_output=True,text=True).stdout); pickle.dump(meta,open(O+'meta.pkl','wb'))
