src=open('nm.py').read(); exec(src[:src.index("for w in ['郭")])
def fin(v):
    o=[v,san(v)]
    for a,b in (('ín','íng'),('īn','īng'),('àn','ān'),('én','éng'),('iǎo','iáo'),('ǎi','ái')):
        if v==a: o.append(b)
    return list(dict.fromkeys(o))
for w in ['林可可','白可可','孟可可','林小米','白小米','孟小米','方小米','米小可','白糖糖','方糖糖','孟糖糖','林妮妮','白妮妮','米粒粒','毛豆豆','白豆豆','林小麦','白小麦','孟小麦','布丁妹','白贝贝','安小米','米可可','麦可可']:
    P=[say(w,i,v) for i in sid for v in(.9,1.15)]; q=kws(w,2.5,.1)
    if not q: print(w,'no',flush=True); continue
    k=KW(q); r=[round(100*np.mean([bool(app(k,scene(x,lv,nz,i))) for i,x in enumerate(P)])) for lv,nz in((.05,.0005),(.01,.001),(.01,.003))]
    print(w,r,'亂醒',sum(len(app(k,scene(x,.02,.0007,i))) for i,x in enumerate(ch)) if min(r)>45 else '-',flush=True)
