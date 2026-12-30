exec(open('/home/claude/echo/scenes.py').read()); import subprocess
W=['停','停止','等一下','小宝小宝','不要说了','退下','换一首歌']; L=[]; ok={}
def wr(x,f): (np.clip(x,-1,1)*32767).astype('<i2').tofile(f)
wr(bot,O+'bot.raw'); wr(np.concatenate([bot]*3),O+'bot3.raw')
for wi,w in enumerate(W):
    for db in(3,-6,-12,-18):
        for q in range(12):
            nm=f'c{wi}_{db}_{q}'; at=4+q*.8; ld=[.05,.12,.25][q%3]; ec=device(bot,1200+q*500,q*31+wi,drive=[1.5,3][q%2],loud=ld); n=len(ec)//1600*1600; ec=ec[:n]
            u=room(say(w,3+q*14,1.0)); u=u/rms_(u)*ld*10**(db/20); z=noise(n,q)*.001; k=int(at*16000); m=min(len(u),n-k); z[k:k+m]+=u[:m]
            wr(ec,O+nm+'.e'); wr(z,O+nm+'.u'); L.append(f'{O}{nm}.e {O}{nm}.u {O}bot.raw 0 {w}|{db}|{at:.1f}')
for q in range(16):
    ec=device(np.concatenate([bot]*3),1000+q*400,q*17+5,drive=[1.5,3,5][q%3],loud=[.05,.12,.25][q%3]); n=len(ec)//1600*1600; wr(ec[:n],O+f'n{q}.e'); wr(noise(n,q)*[.001,.004][q%2],O+f'n{q}.u'); L.append(f'{O}n{q}.e {O}n{q}.u {O}bot3.raw 0 none|0|0'); dur=n/16000
open(O+'l5.txt','w').write('\n'.join(L)); R=subprocess.run(['java','-cp','/home/claude/echo','Loop',O+'l5.txt'],capture_output=True,text=True).stdout.splitlines()
r={}; T=[]; fs=fd=0
for x in R:
    if '|' not in x: continue
    h,*ev=x.split(); w,db,at=h.split('|'); ev=[(int(y.split('@')[0]),int(y.split('@')[1])/10) for y in ev]
    if w=='none': fs+=sum(k==3 for k,_ in ev); fd+=sum(k==1 for k,_ in ev); print('自己說話',ev); continue
    at=float(at); st=[t for k,t in ev if k==3]; good=bool(st) and at<=st[0]<=at+2; r.setdefault((w,db),[]).append(good); 
    if good: T.append(st[0]-at)
for w in W: print(w,{db:'%d%%'%(100*np.mean(r[w,db])) for db in('3','-6','-12','-18')})
print('停下來平均',np.mean(T).round(2),'秒　自己說話',16*dur/60,'分鐘：誤停',fs,'降音量',fd)
