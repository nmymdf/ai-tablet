exec(open('b1.py').read().split("for f in('bye'")[0])
P=A+'vol.txt'; L0=[l for l in open(P).read().splitlines() if l and not l.endswith('@bye2')]
v=[f'{a} {b}' for a in('t uì','d uì','z uì','w èi','b èi','r ì') for b in('x ià','j ià')]+[f'{a} {b}' for a in('z ài','d ài') for b in('j iàn','d iàn')]+['m éi sh ì l e','m éi sh ì d e','b ái b ái']
sh=['再点一次','再大声一点','倒退','下一个','对啊','在电视','没有','有没有事','再见面','播第二个','带电','谢谢','好的','放电影','退回去','最下面','会下雨','白白的','返回','暂停','开电视','关电视','没事的','对下一集']
for b,t in((1.5,.2),(1.5,.3),(1,.35)):
    k=KW('\n'.join(L0+[f'{x} :{b} #{t} @bye2' for x in v])+'\n'); g=globals(); r={}
    for w in('退下','没事了','再见','掰掰'):
        r[w]='%d%%'%(100*np.mean([bool(set(h for h,_ in feed(scene(say(w,i,1.0),.03,.0008,i)/32768.,1))&{'bye','bye2'}) for i in range(3,174,6)]))
    f={}
    for w in sh:
        c=np.mean([bool(set(h for h,_ in feed(scene(say(w,i,1.0),.03,.0008,i)/32768.,1))&{'bye2'}) for i in range(5,174,14)])
        if c: f[w]=round(float(c),2)
    print(b,t,r,'誤',f,flush=True)
