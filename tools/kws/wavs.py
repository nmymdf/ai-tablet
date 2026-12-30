exec(open('ev3.py').read().split("if __name__")[0]); import soundfile as sf
A='/home/claude/ai-tablet/app/src/main/assets/kws/'; PATHS=10; O='/home/claude/ai-tablet/ci/'
def w(n,L,k,want,lead):
    for _,i,x in L:
        if hits(k,x)[:1]==[want] and hits(k,x*.9)[:1]==[want]:
            sf.write(O+n+'.wav',np.concatenate([np.zeros(int(lead*16000)),x/abs(x).max()*.6,np.zeros(24000)]),16000,subtype='PCM_16'); print(n,i); return
k=mk(open(A+'mid.txt').read()); w('bobo',D3['hibb'],k,'BoBo',1); w('hixb',D3['hixb'],k,'小寶',1)
k=mk(open(A+'vol.txt').read()); w('stop',[c for c in C['stop'] if c[0]=='等一下'],k,'stop',1)
