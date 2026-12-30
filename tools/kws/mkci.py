exec(open('w1.py').read().split("if __name__=='__main__'")[0]); import soundfile as sf
O='/home/claude/ai-tablet/ci/'; b=np.load('/home/claude/echo/d/bot.npy'); print(len(b)/24000); sf.write(O+'bot.wav',b[:24000*12],24000,subtype='PCM_16')
k=KW(open(A+'vol.txt').read())
for i in range(3,174,9):
    x=scene(say('退下',i,1.0),.12,.0005,i,far=False)/32768.
    if hits(k,x)==['bye']: sf.write(O+'bye.wav',x,16000,subtype='PCM_16'); print('bye',i); break
o=[np.zeros(16000)]
for j,sp in enumerate((.9,1.0,1.1,1.0,1.2)): o+=[scene(say('小宝小宝',3,sp),.1,.0005,j,far=False)/32768.]
sf.write(O+'teach.wav',np.concatenate(o),16000,subtype='PCM_16')
