import subprocess,itertools,sys
O='/home/claude/echo/d/'
def go(a):
    R=subprocess.run(['java',f'-Dtl={a}','-Dup=1.006','-Dmul=0.5','-cp','.','Loop',O+'l5.txt'],capture_output=True,text=True).stdout.splitlines()
    r={}; fs=fd=0
    for x in R:
        if '|' not in x: continue
        h,*ev=x.split(); w,db,at=h.split('|'); ev=[(int(y.split('@')[0]),int(y.split('@')[1])/10) for y in ev]
        if w=='none': fs+=sum(k==3 for k,_ in ev); fd+=sum(k==1 for k,_ in ev); continue
        at=float(at); st=[t for k,t in ev if k==3]; r.setdefault(db,[]).append(bool(st) and at<=st[0]<=at+2)
    return a,'誤停',fs,'降',fd,{d:'%d%%'%(100*sum(v)/len(v)) for d,v in r.items()}
from multiprocessing.pool import ThreadPool
for x in ThreadPool(2).imap(go,(1.0,1.2,1.4,1.7)): print(*x,flush=True)
