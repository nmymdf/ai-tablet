import sys
src=open('stop.py').read().split('sids=list')[0]; exec(src)
exec(open('stop.py').read()[open('stop.py').read().index('def rms'):].split("\nif __na"+"me__")[0])
C=pickle.load(open('s2.pkl','rb')); bg=C['bg']; neg=pickle.load(open('d.pkl','rb'))[2]
def rate(k,L,f): return '%d%%'%(100*sum(bool(hits(k,f(x,i))) for _,i,x in L)/len(L))
def rep(n,txt,L,echo=False):
    k=mk(txt); r=[rate(k,L,lambda x,i:x),rate(k,L,lambda x,i:room(x)),rate(k,L,lambda x,i:room(x)*.2)]
    if echo: r+=['回音']+[rate(k,L,lambda x,i:mix(x,bg[i%8],d)) for d in(6,0)]
    bad={}
    for q in('nb','neg'):
        for w,i,x in C[q]:
            if hits(k,x): bad[w]=bad.get(w,0)+1
    print(n,len(txt.splitlines()),'近/遠/小聲',r,'誤',sum(len(hits(k,x)) for x in neg),bad,flush=True)
