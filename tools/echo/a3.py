exec(open('/home/claude/echo/scenes.py').read()); kv=KW(open(A+'vol.txt').read()); meta=pickle.load(open(O+'meta.pkl','rb'))
def oth(nm): return np.array([float(l.split()[0]) for l in open(O+nm+'.csv')]),np.array([float(l.split()[1]) for l in open(O+nm+'.csv')])
for th in(1.6,2,2.5):
  for need in(2,3):
    r={}; f=0
    for w,db,at,nm in meta:
        o,lv=oth(nm); v=(o>th).astype(int); c=np.convolve(v,np.ones(5))[:len(v)]; hit=np.where(c>=need)[0]
        if w is None:
            h=hit[hit>12]; last=-99
            for z in h:
                if z-last>15: f+=1; last=z
        else:
            k=int(at*10); a=[z for z in hit if k<=z<=k+14]; r.setdefault((w,db),[]).append((a[0]-k)/10 if a else None)
    print('門檻',th,need,'誤動/分',round(f/(24*len(bot)/24000/60),2)); 
    for w in dict.fromkeys(m[0] for m in meta if m[0]): print('  ',w,{db:'%d%%'%(100*np.mean([x is not None for x in r[w,db]])) for db in(3,-6,-12,-18)},'秒',np.mean([x for x in r[w,-6] if x is not None]).round(2))
def kw(f):
    st=kv.create_stream(); x=np.fromfile(f,'<i2')/32768.; st.accept_waveform(16000,x.astype(np.float32)); o=[]
    while kv.is_ready(st):
        kv.decode_stream(st); q=kv.get_result(st)
        if q: o.append(q); kv.reset_stream(st)
    return o
for w in('等一下','小宝小宝'):
    for db in(3,-6,-12): 
        z=[m for m in meta if m[0]==w and m[1]==db]; print(w,db,'舊版直接聽',np.mean([bool(set(kw(O+m[3]+'.mic'))&{'stop','wait'}) for m in z]),'扣掉後',np.mean([bool(set(kw(O+m[3]+'.out'))&{'stop','wait'}) for m in z]),flush=True)
