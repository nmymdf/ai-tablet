import numpy as np,subprocess
O='/home/claude/echo/d/'; L=[]
for q in range(4):
    e=np.fromfile(O+f'n{q}.e','<i2').astype(int)+np.fromfile(O+f'n{q}.u','<i2'); np.clip(e,-32768,32767).astype('<i2').tofile(O+'x%d.mic'%q); L.append(f'{O}x{q}.mic {O}bot3.raw 0 {O}x{q}.out {O}x{q}.csv')
open(O+'l6.txt','w').write('\n'.join(L)); subprocess.run(['java','-cp','.','Try',O+'l6.txt'],capture_output=True)
for q in range(4):
    c=[l.split() for l in open(O+f'x{q}.csv')]; e=np.fromfile(O+f'x{q}.mic','<i2').astype(float)
    v=[i for i in range(30,len(c)) if float(c[i][0])>2.1]; print(q,len(v),'/',len(c),[(i,c[i][0],c[i][1],c[i][2],int(np.sqrt((e[i*1600:i*1600+1600]**2).mean()))) for i in v][:16])
