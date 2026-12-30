src=open('tvcmd.py').read(); exec(src[:src.index('if __na'+'me__')])
S={'等一下':['等一下'],'停一下':['停一下'],'先停一下':['先停一下'],'等等':['等等'],'暂停':['暂停','暂停一下'],'小宝小宝':['小宝小宝'],'先不要说':['先不要说'],'停':['停止']}
def L3(ws,b,t):
    o=[]
    for w in ws:
        ys=lazy_pinyin(w,style=Style.TONE)
        opt=[]
        for ch,y in zip(w,ys):
            opt.append({'一':['yí','yī','yì','yi'],'下':['xià','xia'],'等':['děng','déng'],'停':['tíng'],'不':['bú','bù'],'暂':['zàn','zhàn'],'止':['zhǐ']}.get(ch,[y,san(y)]))
        import itertools
        for v in itertools.product(*opt):
            p=[sp(y) for y in v]
            if None in p: continue
            f=sum(p,[]); o.append(' '.join(f)+f' :{b} #{t} @stop')
            if len(f)>4 and len(p[0])>1: o.append(' '.join(f[1:])+f' :{b} #{t+.05} @stop')
    return list(dict.fromkeys(o))
sids=list(range(5,174,14))
bgT=['今天台北多云时晴气温大约二十五度明天下午可能会下雨出门记得带伞','国际油价小幅上涨分析师认为主要受到地缘政治影响后续还要观察','邓丽君是台湾著名的女歌手她的歌声温柔甜美深受大家喜爱','美国总统今天宣布新的贸易政策引起市场关注股市开盘小幅下跌']
bg=[room(say(w,i,1.0)) for w in bgT for i in(20,60)]
def rms(x): return np.sqrt((x**2).mean())
def mix(x,g,db):
    r=room(x); r=np.concatenate([np.zeros(16000),r]); g=np.resize(g,len(r)+8000); r=np.concatenate([r,np.zeros(8000)]); a=rms(r[16000:-8000])/rms(g)*10**(-db/20); return r+g*a
if __name__=='__main__':
    for b,t in((2,.12),(2.5,.08)):
        for n,ws in S.items():
            ls=L3(ws,b,t)
            if not ls: print(n,'no'); continue
            k=mk('\n'.join(ls)+'\n'); X=[(i,say(w,i,1.0)) for w in ws for i in sids]; res=[]
            res.append(sum(bool(hits(k,x)) for _,x in X)/len(X))
            for db in(6,0,-6): res.append(sum(bool(hits(k,mix(x,bg[i%8],db))) for i,x in X)/len(X))
            fp=sum(len(hits(k,g*3)) for g in bg)+sum(len(hits(k,say(w,i,1.0))) for w in NEG for i in sids[:4])
            print(b,t,n,['%d%%'%(r*100) for r in res],'誤',fp,flush=True)
