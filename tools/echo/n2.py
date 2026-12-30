import subprocess,pickle,numpy as np
O='/home/claude/echo/n/'; K0,NW=pickle.load(open(O+'k0.pkl','rb')); r=subprocess.run(['java','-cp','/home/claude/echo','NameTry',O+'l.txt'],capture_output=True,text=True); T=[];N=[]
for l in r.stdout.splitlines():
    a,b,c=l.split('|'); T+=list(map(float,b.split())); N.append(list(map(float,c.split())))
T=np.array(T);N=np.array(N);K=np.array(K0); print(r.stderr[-12:]); print('模型',K.mean())
for f in(1,1.02,1.04,1.06,1.08): print(f,'認聲音 %.2f 兩個一起 %.2f 誤 %.3f'%((T<f).mean(),((T<f)|K).mean(),(N<f).mean()), {w:round(float(v),2) for w,v in zip(NW,(N<f).mean(0)) if v>0})
