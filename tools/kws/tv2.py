import re
src=open('tvcmd.py').read(); src=src[:src.index("if __name__")]; exec(src)
K={'loud':['大声一点','大声点','声音大一点','音量大一点','大声'],'soft':['小声一点','小声点','声音小一点','音量小一点','小声']}
def L2(b,t):
    o=[]
    for k,ps in K.items():
        for w in ps:
            base=[y for y in lazy_pinyin(w,style=Style.TONE)]
            vs=set()
            for yi in('yì','yī','yí','yi'):
                for x in('xiǎo','xiáo'):
                    for d in('diǎn','diǎnr','dián'):
                        vs.add(tuple(x if c=='小' else yi if c=='一' else d if c=='点' else y for c,y in zip(w,base)))
            for v in vs:
                p=[sp(y) for y in v]
                if None in p: continue
                bt=(b,t) if len(w)>2 else (b-.5,min(.45,t+.2))
                f=sum(p,[]); o.append(' '.join(f)+f' :{bt[0]} #{bt[1]} @{k}')
                if w[0]=='小' and len(w)>2: o.append(' '.join(f[1:])+f' :{b} #{t+.05} @{k}')
                if w[0]=='小' and len(w)>2:
                    o.append(' '.join(['j']+f[1:])+f' :{b} #{t+.05} @{k}'); o.append(' '.join(['q']+f[1:])+f' :{b} #{t+.05} @{k}')
                if 'ēng' in f and len(w)>2: g=[('en1' if 0 else 'ēn') if q=='ēng' else q for q in f]; o.append(' '.join(g)+f' :{b} #{t} @{k}') if 'ēn' in tok else 0
    return '\n'.join(dict.fromkeys(o))+'\n'
NEG+=['小心一点','大概一点','下雨了','小时候','大家好','少一点','这个太大了','我想听小说','讲故事','小声说话的人','中午十二点','大一点的房间']
sids=list(range(3,174,12))
D=[(c,w,say(w,i,1.0)) for c,ps in K.items() for w in ps+(['再大声一点','太小声了大声一点'] if c=='loud' else ['再小声一点','太吵了小声一点']) for i in sids]; ND=[('neg',w,say(w,i,1.0)) for w in NEG for i in sids]
for b,t in((2,.12),(2.5,.1),(3,.1)):
    txt=L2(b,t); k=mk(txt); open(f'vol_{b}.txt','w').write(txt); print('==',b,t,len(txt.splitlines()))
    for lab,f in(('near',lambda x:x),('far',room)):
        T={};B={};miss={}
        for c,w,x in D+ND:
            h=hits(k,f(x)); a=T.setdefault(c,[0,0]); a[0]+=1
            if h and set(h)=={c}: a[1]+=1
            elif not h and c!='neg': miss[w]=miss.get(w,0)+1
            if set(h)-{c}: B[w+'>'+h[0]]=B.get(w+'>'+h[0],0)+1
        print(lab,T,'bad',B,'miss',miss,flush=True)
