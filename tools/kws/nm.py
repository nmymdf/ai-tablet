exec(open('w1.py').read().split("if __name__=='__main__'")[0])
import itertools
sid=list(range(1,174,9)); ch=[x for _,_,x in C['neg']]
swap={'l':['l','n'],'n':['n','l'],'sh':['sh','s'],'zh':['zh','z'],'f':['f'],'h':['h']}
def fin(v):
    o=[v,san(v)]
    for a,b in(('ín','íng'),('īn','īng'),('àn','ān'),('én','éng'),('ěn','én')):
        if v==a: o.append(b)
    return list(dict.fromkeys(o))
def kws(w,b,t):
    op=[]
    for y in lazy_pinyin(w,style=Style.TONE):
        p=sp(y)
        if p is None: return None
        op.append([p] if len(p)==1 else [[i,f] for i in swap.get(p[0],[p[0]]) for f in fin(p[1])])
    return '\n'.join(' '.join(sum(v,[]))+f' :{b} #{t} @N' for v in itertools.product(*op) if all(q in tok for q in sum(v,[])))+'\n'
for w in ['郭安琪','郭曼妮','郭佩琪','方佩琪','白若琳','沈可菲','郭可菲','苏曼妮','许曼琪','林佩琪','高佩琪','方可儿','孟佳琪','郭美琪','苏菲亚']:
    P=[say(w,i,v) for i in sid for v in(.9,1.15)]
    for b,t in((2,.12),(1.5,.25)):
        q=kws(w,b,t)
        if not q: print(w,'no'); break
        k=KW(q); r=[round(100*np.mean([bool(app(k,scene(x,lv,nz,i))) for i,x in enumerate(P)])) for lv,nz in((.05,.0005),(.01,.001),(.01,.003))]
        f=sum(len(app(k,scene(x,.02,.0007,i))) for i,x in enumerate(ch)); print(w,b,t,len(q.splitlines()),'近/遠/吵',r,'亂醒',f,'/',len(ch),flush=True)
