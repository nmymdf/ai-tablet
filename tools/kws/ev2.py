exec(open('ev.py').read()); D3=pickle.load(open('s3.pkl','rb')); C['nb']+=D3['near']
exec(open('l3.py').read())
def cross(A,b,t,tag): 
    import itertools
    return [' '.join(v)+f' :{b} #{t} @{tag}' for v in itertools.product(*A)]
HI=['HH AY1','h āi','h ài','h ái','h ǎi','HH AY0']; HI=[a for a in HI if all(q in tok for q in a.split())]
XB=(['x iǎo','x iáo','x iào','iǎo','j iǎo','q iǎo'],['b ǎo','b áo','b ào','b āo'])
BB=(['B OW1','b ō','B OW2','b ó','b ǒ','B AO1','p ō'],['B OW0','B OW1','b ō','b o','b ó','b ǒ','B OW2','B AO1']); BB=tuple([a for a in q if all(z in tok for z in a.split())] for q in BB)
print(HI,BB)
high=open('kw_high.txt').read(); mid=open('kw_mid.txt').read()
for n,t in(('mid',mid),('high',high)): rep('小寶小寶 '+n,t,C['xb'],True)
for b,t in((2,.12),(2.5,.06)):
    rep(f'Hi小寶 {b}',"\n".join(cross([HI,*XB],b,t,'x'))+"\n",D3['hixb'],True)
    rep(f'HiBoBo {b}',"\n".join(cross([HI,*BB],b,t,'b'))+"\n",D3['hibb'],True)
rep('等一下',open('/dev/null').read()+"\n".join(L3(['等一下'],2,.12))+"\n",[c for c in C['stop'] if c[0]=='等一下'],True)
