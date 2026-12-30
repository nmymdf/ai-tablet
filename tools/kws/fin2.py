exec(open('enstop3.py').read().split("print([l for l")[0])
vol=[l for l in open(A+'vol.txt').read().splitlines() if '@stop' not in l and '@wait' not in l]
nm=[l.rsplit('@',1)[0]+'@stop' for l in xb(2,.12)+hx(2,.12)+hb(2,.2)]
wt=[l.rsplit('@',1)[0]+'@wait' for l in strict(1,.35)]
V='\n'.join(vol+nm+wt)+'\n'; open(A+'vol.txt','w').write(V); k=mk(V)
def cnt(L,tags): return sum(sum(h in tags for h in hits(k,x)+hits(k,room(x)*3)) for x in L)
print('英文 名字誤',cnt(en2,{'stop'}),'中文 名字/等一下誤',cnt(zh,{'stop','wait'}),flush=True)
r=lambda L,t,f:'%d%%'%(100*sum(t in hits(k,f(x,i)) for _,i,x in L)/len(L))
for n,L,t in(('等一下',st,'wait'),('小寶小寶',C['xb'][::2],'stop'),('Hi小寶',D3['hixb'][::2],'stop'),('HiBoBo',D3['hibb'][::2],'stop')): print(n,r(L,t,lambda x,i:x),r(L,t,lambda x,i:mix(x,bg[i%8],6)),flush=True)
for w,n in(('大声一点','loud'),('小声一点','soft')):
    L=[(w,i,say(w,i)) for i in range(3,174,14)]; print(w,r(L,n,lambda x,i:x))
print('stop.wav',hits(k,sf.read('/home/claude/ai-tablet/ci/stop.wav')[0]))
