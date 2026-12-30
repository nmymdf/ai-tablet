exec(open('t2.py').read().split("sids=list")[0]); s0=open('t2.py').read(); i=s0.index("D='vits-melo"); exec(s0[i:s0.index("melo=[")])
import pickle; C={}
C['hixb']=[('h',i,say(w,i)) for i in range(0,174,3) for w in('嗨小宝',)]+[('m',i,say2(w,v)) for i,(w,v) in enumerate((w,v) for w in('Hi 小宝','Hi, 小宝','嗨，小宝') for v in(.85,1,1.2))]
C['hibb']=[('h',i,say(w,i)) for i in range(0,174,3) for w in('嗨波波',)]+[('m',i,say2(w,v)) for i,(w,v) in enumerate((w,v) for w in('Hi Bobo','Hi, bo bo','Hi Bo Bo') for v in(.85,1,1.2))]
C['near']=[(w,i,say(w,i)) for w in('还小宝宝呢','孩子跑步','小宝宝','海报','爱宝贝','在小包里','海边宝贝','还不饱','太薄了','他伯伯','嗨大家好','坏宝宝','菜包','小报告','带小宝去公园') for i in range(0,174,14)]
pickle.dump(C,open('s3.pkl','wb'))
