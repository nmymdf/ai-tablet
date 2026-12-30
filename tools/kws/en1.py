src=open('w1.py').read().split("if __name__=='__main__'")[0]; exec(src)
R=s.OnlineRecognizer.from_transducer(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,model_type='zipformer2')
def dec(x16):
    st=R.create_stream(); st.accept_waveform(16000,np.concatenate([x16/32768.,np.zeros(8000)]).astype(np.float32))
    while R.is_ready(st): R.decode_stream(st)
    return list(R.tokens(st))
base=open(A+'mid.txt').read(); k0=KW(base)
sids=sorted({i for _,i,_ in C['xb']})
rows=[]
NEGX=[x for q in('nb','neg') for _,_,x in C[q]][::3]+list(neg)[:20]
for n,i in enumerate(sids):
    test=[scene(say('小宝小宝',i,sp),.008,.001,1000+i*7+j) for j,sp in enumerate((.85,.95,1.05,1.15,1.0,1.25))]
    r0=np.mean([bool(app(k0,x)) for x in test])
    if r0>.7: rows.append((i,r0,None)); continue
    en=[scene(say('小宝小宝',i,sp),.02,.001,i*7+j,far=j%2==1) for j,sp in enumerate((.9,1.0,1.1,1.0,1.2))]
    t=[dec(x) for x in en]; u=list(dict.fromkeys(' '.join(q) for q in t if 5<=len(q)<=12))
    print(i,'%d%%'%(r0*100),[' '.join(q) for q in t],flush=True)
    out=[]
    for b,th in((2,.12),(3,.08)):
        kk=KW(base+''.join(f'{q} :{b} #{th} @小寶小寶\n' for q in u))
        r1=np.mean([bool(app(kk,x)) for x in test]); f=sum(bool(hits(kk,x)) for x in NEGX); out.append((r1,f))
    rows.append((i,r0,out)); print(i,'原 %d%%'%(r0*100),'教過',['%d%% 誤%d'%(a*100,f) for a,f in out],flush=True)
print('平均原',np.mean([r[1] for r in rows]),'教過',[np.mean([r[1] if r[2] is None else r[2][j][0] for r in rows]) for j in(0,1)],'基本誤',sum(bool(hits(k0,x)) for x in NEGX),len(NEGX))
