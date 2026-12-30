import numpy as np,sherpa_onnx as s,pickle
from pypinyin import lazy_pinyin,Style
src=open('t.py').read(); exec(src[:src.index('sids=')])
pos,melo,neg=pickle.load(open('d.pkl','rb'))
M='sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20/';e='13-avg-2-chunk-16'
tok={l.split()[0] for l in open(M+'tokens.txt',encoding='utf8')}
INI=['zh','ch','sh']+list('bpmfdtnlgkhjqxrzcsyw')
def sp(y):
    for i in INI:
        if y.startswith(i) and y[len(i):] in tok and i in tok: return [i,y[len(i):]]
    return [y] if y in tok else None
T3={'ǎ':'á','ǐ':'í','ǒ':'ó','ě':'é','ǔ':'ú'}
def san(y): return ''.join(T3.get(c,c) for c in y)
sids=list(range(0,174,6))
rows=[]
for name,simp in [('小寶小寶','小宝小宝'),('阿福阿福','阿福阿福'),('小福小福','小福小福'),('來福來福','来福来福'),('旺財旺財','旺财旺财'),('小安小安','小安小安'),('阿奇阿奇','阿奇阿奇'),('小月小月','小月小月'),('小雲小雲','小云小云'),('小美小美','小美小美'),('小夢小夢','小梦小梦'),('樂樂樂樂','乐乐乐乐'),('小星小星','小星小星'),('可樂可樂','可乐可乐'),('豆豆豆豆','豆豆豆豆'),('蘋果蘋果','苹果苹果'),('你好管家','你好管家'),('你好小福','你好小福')]:
    ys=lazy_pinyin(simp,style=Style.TONE)
    vs=[ys,[san(y) if i<3 else y for i,y in enumerate(ys)],[san(y) if i in(0,2) else y for i,y in enumerate(ys)]]
    L=set(); bad=False
    for v in vs:
        p=[sp(y) for y in v]
        if None in p: bad=v; continue
        f=sum(p,[]); L.add(' '.join(f)); 
        if len(p[0])>1: L.add(' '.join(f[1:]))
        L.add(' '.join(sum(p[1:],[])))
    if not L: print(name,'no tok',bad); continue
    open('k.txt','w').write('\n'.join(f'{k} :2 #0.12 @N' for k in L)+'\n')
    k=s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt')
    def hit(x):
        st=k.create_stream(); y=np.concatenate([np.zeros(20000),x,np.zeros(20000)]).astype(np.float32); y+=rng.standard_normal(len(y)).astype(np.float32)*.0005; st.accept_waveform(16000,y); n=0
        while k.is_ready(st):
            k.decode_stream(st)
            if k.get_result(st): n+=1;k.reset_stream(st)
        return n
    P=[say(simp,i,v) for i in sids for v in(.9,1.2)]
    a=sum(hit(x)>0 for x in P)/len(P); b=sum(hit(room(x))>0 for x in P)/len(P); f=sum(hit(x) for x in neg)
    print(name,f'近 {a:.0%} 遠 {b:.0%} 誤觸 {f}',flush=True)
