exec(open('w1.py').read().split("if __name__=='__main__'")[0]); exec(open('l3.py').read())
old=[l for l in open('vol_old.txt').read().splitlines() if l]
G={'bye':['退下','退下吧','你退下','没事了','再见','掰掰','拜拜','不用了','去休息','休息吧','离开吧','你可以走了'],'stop':['停止','停下来','不要说了','别说了','不要讲了','好了好了','安静','闭嘴','停一下']}
txts=['今天台北多云,气温十八度','国际油价小幅上涨','邓丽君是台湾著名的女歌手','从前有一只小狐狸住在森林里','没事的时候可以休息一下吗','我不用买票吗','明天再见面好吗','今天的比赛停止了吗','下午安静的咖啡厅推荐','帮我查退休金','推荐下雨天的活动','爸爸在家吗','找拜拜用的水果']
neg_=[(w,say(w,i,1.0)) for w in txts+NEG for i in(3,45,87,129)]
new=[]
for tag,ws in G.items():
    for w in ws:
        best=None
        for b,t in((2,.15),(1.5,.25),(1,.35)):
            ls=[l.rsplit('@',1)[0]+'@'+tag for l in L3([w],b,t)]
            if not ls: print(w,'無字'); break
            k=KW('\n'.join(ls)+'\n'); X=[say(w,i,1.0) for i in range(3,174,14)]
            hit=np.mean([bool(hits(k,scene(x,.02,.001,i)/32768.)) for i,x in enumerate(X)]); f=[z for z,x in neg_ if hits(k,x)]
            print(w,b,t,'%d%%'%(hit*100),'誤',len(f),set(f),flush=True)
            if len(f)<=2: best=ls; break
        if best: new+=best
open('/home/claude/ai-tablet/app/src/main/assets/kws/vol.txt','w').write('\n'.join(old+new)+'\n'); print(len(old),len(new))
