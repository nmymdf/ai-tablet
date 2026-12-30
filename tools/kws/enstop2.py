exec(open('enstop.py').read().split("PATHS=10")[0]); import collections
PATHS=10; A='/home/claude/ai-tablet/app/src/main/assets/kws/'
zhT=['今天台北多云时晴，气温大约二十五度，明天下午可能会下雨，出门记得带伞','从前有一个小村子，村子旁边有一条很清的河，河里住着一只老乌龟','台积电昨天收盘两千一百二，涨五十五块，外资连续三天买超','美国总统今天宣布新的贸易政策，引起市场关注，股市开盘小幅下跌','这部电影讲一个年轻人到海边找工作，遇到一位老船长的故事','煮饭之前先把米洗干净，加一杯半的水，泡二十分钟再开火']
zh=[say(t,i,1.0) for t in zhT for i in(8,33,60,99)]
vol=[l for l in open(A+'vol.txt').read().splitlines() if '@stop' in l]
grp={'等一下':L3(['等一下'],2,.12),'停一下':L3(['停一下','先等一下'],2.5,.08),'暂停':L3(['暂停'],2,.15),'名字x2':xb(2,.12),'hi':hx(2,.12)}
st=[c for c in C['stop'] if c[0]=='等一下']; pt=[('p',i,say('暂停',i)) for i in range(5,174,14)]; tt=[('t',i,say('停一下',i)) for i in range(5,174,14)]
pos={'等一下':st,'停一下':tt,'暂停':pt,'名字x2':C['xb'][::3],'hi':D3['hixb'][::3]}
def test(n,ls):
    k=mk('\n'.join(ls)+'\n'); f=lambda L:sum(len(hits(k,x))+len(hits(k,room(x)*3)) for x in L)
    print(n,'英文誤',f(en),'中文誤',f(zh),'聽到',rate(k,pos[n],lambda x,i:x),rate(k,pos[n],lambda x,i:mix(x,bg[i%8],6)),flush=True)
print('秒',sum(map(len,en))/8000,sum(map(len,zh))/8000)
for n,l in grp.items(): test(n,l)
for t in(.2,.3): test('等一下',L3(['等一下'],2,t)); test('名字x2',xb(2,t)); test('hi',hx(1.5,t))
