import os; os.chdir('/home/claude/kws'); exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import subprocess
O='/home/claude/echo/n/'; os.makedirs(O,exist_ok=True)
base=open(A+'mid.txt').read(); k0=KW(base); L=[]; K0=[]
NW=['今天天气怎么样','帮我找邓丽君','小朋友早安','这个小包包多少钱','晚上要吃什么','老婆在哪里','妈妈打电话来','我们去公园走走','电视的声音太大了','还小宝宝呢','早饱早好','好好睡一觉']
for q,i in enumerate(range(6,174,6)):
    def w(x,n): x.astype('<i2').tofile(O+n); return O+n
    en=[w(scene(say('小宝小宝',i,sp),.02,.001,i*7+j,far=True),f'{i}e{j}') for j,sp in enumerate((.9,1.0,1.1,1.0,1.2))]
    te=[]; 
    for j,sp in enumerate((.85,.95,1.05,1.15,1.0,1.25)):
        x=scene(say('小宝小宝',i,sp),(.006,.015)[j%2],.001,900+i*7+j); te.append(w(x,f'{i}t{j}')); K0.append(bool(app(k0,x)))
    ng=[w(scene(say(z,i,1.0),.015,.001,i+j),f'{i}n{j}') for j,z in enumerate(NW)]
    L.append(','.join(en)+';'+','.join(te)+';'+','.join(ng))
open(O+'l.txt','w').write('\n'.join(L)); pickle.dump((K0,NW),open(O+'k0.pkl','wb'))
