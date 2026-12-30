src=open('nm.py').read(); exec(src[:src.index("for w in ['郭")])
def T(k,P): return [round(100*np.mean([bool(app(k,scene(x,lv,nz,i))) for i,x in enumerate(P)])) for lv,nz in((.05,.0005),(.01,.001),(.01,.003))]
cur='\n'.join(l for l in open(A+'mid.txt').read().splitlines() if '小寶' in l)+'\n'
near=['小宝宝在哭','这个小包很小','那个小宝贝好可爱','海小宝贝','小保养','孩小报名','你好小包子','小跑小跑','早饱小饱','梦见假期','孟家旗下','猛加气','梦佳琪琪','白萝卜','白若水','拜若林','一百若林','白肉邻居','那我家旗子','蒙着脸奇怪']
N=[(w,say(w,i,1.0)) for w in near for i in sid[::3]]
def bad(k):
    d={}
    for j,(w,x) in enumerate(N):
        if app(k,scene(x,.02,.0007,j)): d[w]=d.get(w,0)+1
    return d,sum(len(app(k,scene(x,.02,.0007,i))) for i,x in enumerate(ch))
k=KW(cur); print('現在 Hi小寶',T(k,[x[2] for x in D3['hixb']][::2]),'小寶小寶',T(k,[x[2] for x in C['xb']][::2]),bad(k),flush=True)
for w in ['孟佳琪','白若琳','白佳琪','孟若琳','白若琪','方佳琪','孟若琪','沈佳琪']:
    P=[say(w,i,v) for i in sid for v in(.9,1.15)]
    k=KW(kws(w,2.5,.1)); print(w,T(k,P),bad(k),flush=True)
