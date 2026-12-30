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
