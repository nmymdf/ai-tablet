exec(open('ev3.py').read().split("if __name__")[0]); import time
A='/home/claude/ai-tablet/app/src/main/assets/kws/'
def out(n,b,t): 
    x='\n'.join(xb(b,t)+hx(b,t)+hb(b,min(.3,t*1.3)))+'\n'; open(A+n+'.txt','w').write(x); return x
F={'low':out('low',1.5,.2),'mid':out('mid',2,.12),'high':out('high',2.5,.06)}
vol=open(A+'vol.txt').read().splitlines(); vol=[l for l in vol if '@stop' not in l]
stop=L3(['等一下'],2,.12)+L3(['停一下','先等一下'],2.5,.08)+L3(['暂停'],2,.15)+[l.rsplit('@',1)[0]+'@stop' for l in xb(2,.12)+hx(2,.12)]
VV='\n'.join(vol+stop)+'\n'; open(A+'vol.txt','w').write(VV)
def tag(k,L,f,want):
    n=ok=0
    for _,i,x in L:
        h=hits(k,f(x,i)); n+=1; ok+= bool(h) and h[0]==want
    return '%d%%'%(100*ok/n)
x0=np.concatenate([x for _,_,x in C['neg'][:40]])
for P in(4,10):
    PATHS=P; k=mk(F['mid']); t=time.time(); hits(k,x0); print('cpu',P,round((time.time()-t)/(len(x0)/16000)*100,2),'%',flush=True)
PATHS=10
k=mk(F['mid'])
for n,L in(('小寶小寶',C['xb']),('小寶',D3['hixb']),('BoBo',D3['hibb'])): print('合併 mid',n,tag(k,L,lambda x,i:x,n),tag(k,L,lambda x,i:room(x),n),flush=True)
k=mk(VV)
st=[c for c in C['stop'] if c[0]=='等一下']
for d in(99,6,0): print('叫停 回音',d,'等一下',tag(k,st,lambda x,i:mix(x,bg[i%8],d),'stop'),'小寶小寶',tag(k,C['xb'][::2],lambda x,i:mix(x,bg[i%8],d),'stop'),flush=True)
for w,n in(('大声一点','loud'),('小声一点','soft'),('声音小一点','soft')):
    L=[(w,i,say(w,i)) for i in range(3,174,14)]; print(w,tag(k,L,lambda x,i:x,n),tag(k,L,lambda x,i:room(x),n),flush=True)
bad={}
for w,i,x in C['neg']+C['nb']:
    for h in hits(k,x): bad[w+'>'+h]=bad.get(w+'>'+h,0)+1
print('誤',bad); print({g:len(hits(k,g*3)) for g in()},sum(len(hits(k,g*3)) for g in bg)); print(len(VV.splitlines()),len(F['mid'].splitlines()))
