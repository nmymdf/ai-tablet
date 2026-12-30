import pickle,numpy as np; O='/home/claude/echo/d/'
for q in range(24):
    c=[l.split() for l in open(O+f'n{q}.csv')]; v=np.array([float(x[0]) for x in c]); d=[int(x[3]) for x in c]; lk=[x[4]=='true' for x in c]
    print(q,'真延遲',1000+q*300,'鎖',lk.index(True) if True in lk else None,sorted(set(d)),'超過2在',[(i,round(v[i],1)) for i in range(len(v)) if v[i]>2][:14])
