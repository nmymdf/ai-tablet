exec(open('ev3.py').read().split("if __name__")[0]); import soundfile as sf
A='/home/claude/ai-tablet/app/src/main/assets/kws/'; PATHS=10
def ok(b,t): return cross([['zh ī','zh í','zh i'],['d ào','d āo'],['l e','l ē','l iǎo']],b,t,'ok')
sids=list(range(2,174,12)); P=[(w,i,say(w,i,v)) for w in('知道了','我知道了') for i in sids for v in(1.0,1.2)]
for b,t in((1.5,.2),(2,.12)):
    k=mk('\n'.join(ok(b,t))+'\n')
    print(b,len(ok(b,t)),rate(k,P,lambda x,i:x),rate(k,P,lambda x,i:room(x)),'誤',sum(len(hits(k,x)) for _,_,x in C['neg']+C['nb']),flush=True)
for n,(b,t) in {'low':(1.5,.2),'mid':(2,.12),'high':(2,.12)}.items():
    s0=[l for l in open(A+n+'.txt').read().splitlines() if '@ok' not in l]; open(A+n+'.txt','w').write('\n'.join(s0+ok(b,t))+'\n')
k=mk(open(A+'mid.txt').read())
print('名字',rate(k,C['xb'],lambda x,i:x),rate(k,C['xb'],lambda x,i:room(x)))
for w,i,x in P:
    if w=='知道了' and hits(k,x)[:1]==['ok']:
        sf.write('/home/claude/ai-tablet/ci/ok.wav',np.concatenate([np.zeros(16000),x/abs(x).max()*.6,np.zeros(24000)]),16000,subtype='PCM_16'); print('wav',i); break
