import os; os.chdir('/home/claude/kws'); exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import subprocess
O='/home/claude/echo/n/'; neg=list(neg); m=sum(len(x) for x in neg)/16000/60; F=[]
long_=['我昨天去市场买了很多水果有苹果香蕉还有葡萄回家以后发现少了一包','最近电视上的新闻都在讲物价上涨的事情大家都很担心','明天早上我要去医院看医生下午再去公园散步晚上回家吃饭']
for j,x in enumerate(neg): f=O+f'L{j}'; scene(x,.02,.001,j,far=False).astype('<i2').tofile(f); F.append(f)
Ls=[]; own=0
for l in open(O+'l.txt').read().splitlines()[::3]:
    i=int(os.path.basename(l.split('e')[1] if False else l.split(',')[0]).split('e')[0]); me=[]
    for j,z in enumerate(long_): x=scene(say(z,i,1.0),.015,.001,j); own+=len(x)/16000/60; f=O+f'O{i}_{j}'; x.astype('<i2').tofile(f); me.append(f)
    Ls.append(l.split(';')[0]+';'+','.join(me)+';'+','.join(F))
open(O+'l3.txt','w').write('\n'.join(Ls)); r=subprocess.run(['java','-cp','/home/claude/echo','NameTry',O+'l3.txt'],capture_output=True,text=True).stdout.splitlines()
a=np.array([list(map(float,x.split('|')[1].split())) for x in r]); b=np.array([list(map(float,x.split('|')[2].split())) for x in r]); print(len(neg),'段別人說話',round(m,1),'分；自己長句',round(own,1),'分')
for f in(1,1.02,1.04,1.06,1.08,1.1): print(f,'本人閒聊誤/分',round((a<f).sum()/own,2),'別人/分',round((b<f).sum()/m/len(r),3))
