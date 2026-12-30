src=open('tvcmd.py').read(); exec(src[:src.index("if __name__")])
import re
X=[(i,v,say('小宝小宝',i,v)) for i in range(0,174,3) for v in(.85,1.25)]
mid=open('kw_mid.txt').read(); high=open('kw_high.txt').read()
def wide(b,t):
    A=['x iǎo','x iáo','x iào','x iāo','iǎo','j iǎo','q iǎo','s iǎo','sh ǎo']; B=['b ǎo','b áo','b ào','p ǎo','b āo','b ǒ']
    A=[a for a in A if all(q in tok for q in a.split())]; B=[a for a in B if all(q in tok for q in a.split())]
    o=[f'{a} {x} {c} {y} :{b} #{t} @小寶小寶' for a in A for x in B[:4] for c in A for y in B if (a!=c or a in('x iǎo','x iáo','iǎo','j iǎo')) and (x in B[:3])]
    o+=[l for l in high.splitlines() if l.split()[0] in('b',)]
    return '\n'.join(dict.fromkeys(o))+'\n'
neg=pickle.load(open('d.pkl','rb'))[2]
N2=[say(w,i,1.0) for w in NEG for i in range(0,174,40)]
for n,txt in(('mid',mid),('high',high),('wide2/.12',wide(2,.12)),('wide2.5/.06',wide(2.5,.06))):
    k=mk(txt); r=[]
    H=lambda f:[bool(hits(k,f(x))) for _,_,x in X]
    a=H(lambda x:x); b=H(room); c=H(lambda x:room(x)*3); d=H(lambda x:(room(x)*.2)); e2=H(lambda x:(room(x)*.2+rng.standard_normal(len(room(x)))*.0015)*8)
    z=lambda q:'%d%%'%(100*sum(q)/len(q))
    print(n,len(txt.splitlines()),'近',z(a),'遠',z(b),'遠x3',z(c),'很小聲',z(d),'很小聲放大',z(e2),'誤',sum(len(hits(k,x)) for x in neg),sum(len(hits(k,x)) for x in N2),flush=True)
