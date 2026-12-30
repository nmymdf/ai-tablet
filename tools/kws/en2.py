exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import re,ast,unicodedata
def ok(q):
    p=''.join(c for c in unicodedata.normalize('NFD',q) if not unicodedata.combining(c)).split()
    ini={'b','p','m','f','d','t','n','l','g','k','h','j','q','x','zh','ch','sh','r','z','c','s','y','w'}
    syl=[]; 
    for x in p:
        if x in ini: syl.append([x,''])
        elif syl and syl[-1][1]=='': syl[-1][1]=x
        else: syl.append(['',x])
    s_=[a+b for a,b in syl]; bao=[i for i,x in enumerate(s_) if x in('bao','biao')]
    iao=[i for i,x in enumerate(s_) if x.endswith('iao')]
    return 3<=len(s_)<=6 and (len(bao)>=2 or (len(bao)>=1 and len(iao)>=1 and len(s_)>=4))
base=open(A+'mid.txt').read(); big=[(w,x) for q in('nb','neg') for w,_,x in C[q]]+[('long',x) for x in neg]
b0=[w for w,x in big if hits(KW(base),x)] if False else None
k0=KW(base); z0=[bool(hits(k0,x)) for _,x in big]; print('原本誤',sum(z0),len(big))
al=set(); acc=[]
for l in open('en1.txt'):
    m=re.match(r"(\d+) \d+% (\[.*\])$",l.strip())
    if m:
        L_=ast.literal_eval(m.group(2)); g=[q for q in L_ if ok(q)]; acc.append(len(g)); al|=set(g); 
        i=int(m.group(1)); test=[scene(say('小宝小宝',i,sp),.008,.001,1000+i*7+j) for j,sp in enumerate((.85,.95,1.05,1.15,1.0,1.25))]
        ex='/'.join(f'{q} :2 #0.12 @小寶小寶' for q in dict.fromkeys(g))
        class W:  # added while running, as in the app
            def __getattr__(s_,n): return getattr(k0,n)
            def create_stream(s_): return k0.create_stream(ex) if ex else k0.create_stream()
        w=W(); f=[big[j][0] for j,(_,x) in enumerate(big) if not z0[j] and hits(w,x)]
        print(i,'收下',len(g),'%d%% → %d%%'%(100*np.mean([bool(app(k0,x)) for x in test]),100*np.mean([bool(app(w,x)) for x in test])),'多誤',len(f),set(f),flush=True)
print(np.mean(acc),len(al))
