src=open('stop.py').read(); exec(src[:src.rindex('if __na'+'me__')])
W={'xb':['小宝小宝'],'bo2':['波波'],'bo4':['波波波波'],'hibo':['嗨波波'],'stop':['等一下','等等','小宝等一下'],'nb':['伯伯好','婆婆来了','我的脖子很酸','他剥了一个橘子','播报新闻','不不不','爸爸不在','宝宝睡着了','伯伯跟婆婆去散步','薄薄的一片','波士顿','簸箕','包包放哪里','播放音乐','抱抱','跑步','我不要','博物馆','伯母','饱了吗']}
C={}
import time; t=time.time()
for k0,ws in W.items():
    for w in ws:
        for i in range(0,174,3 if k0 in('xb','bo2','hibo','bo4') else 14): C.setdefault(k0,[]).append((w,i,say(w,i,1.0)))
C['neg']=[(w,i,say(w,i,1.0)) for w in NEG for i in range(0,174,40)]
C['bg']=bg; pickle.dump(C,open('s2.pkl','wb')); print(time.time()-t)
