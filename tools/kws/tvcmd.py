import numpy as np,sherpa_onnx as s,pickle,sys
from pypinyin import lazy_pinyin,Style
src=open('names.py').read(); exec(src[:src.index('\nsids=')])
src=open('t6.py').read(); exec(src[src.index('def room'):src.index('W=(')].replace('np.arange(n)/(.07','np.arange(n)/(.07'))
C={'loud':['大声一点','大声点','声音大一点','音量大一点','再大声'],'soft':['小声一点','小声点','声音小一点','音量小一点','再小声'],
'pause':['暂停','先暂停'],'play':['继续播放','继续播'],'next':['下一部','下一集'],'prev':['上一部','上一集'],'back':['返回','上一页','回上一页'],
'off':['关电视','关掉电视','把电视关掉','电视关掉'],'on':['开电视','打开电视','把电视打开'],'mute':['静音']}
NEG=['今天天气怎么样','现在几点了','帮我找邓丽君','台积电多少钱','第二则讲详细一点','打开网飞','音量二十','今天有什么新闻','谢谢你','没事了','放第三个','讲大一点的事','下一个','上面那个','电视几寸','关于美国总统','一点钟叫我','电影院在哪里','打开优管','明天会下雨吗','金价多少','停车场在哪里','回家路上','静静听','不要关电视','大声公是谁']
def lines(b,t):
    o=[]
    for k,ps in C.items():
        for w in ps:
            ys=lazy_pinyin(w,style=Style.TONE)
            for i,ch in enumerate(w):
                if ch=='一': ys[i]='yì' if i+1<len(w) and w[i+1] in '点集部页' and w[i+1]!='集' else 'yī'
            for v in {tuple(ys),tuple(san(y) if i<len(ys)-1 else y for i,y in enumerate(ys)),tuple('yī' if y=='yì' else y for y in ys)}:
                p=[sp(y) for y in v]
                if None in p: print('no tok',w,v); continue
                o.append(' '.join(sum(p,[]))+f' :{b} #{t} @{k}')
    return '\n'.join(dict.fromkeys(o))+'\n'
def mk(txt):
    open('k.txt','w').write(txt)
    return s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt')
def hits(k,x):
    st=k.create_stream(); y=np.concatenate([np.zeros(8000),x,np.zeros(12000)]).astype(np.float32); y+=rng.standard_normal(len(y)).astype(np.float32)*.0005; st.accept_waveform(16000,y); o=[]
    while k.is_ready(st):
        k.decode_stream(st); r=k.get_result(st)
        if r: o.append(r); k.reset_stream(st)
    return o
if __name__=='__main__':
    sids=list(range(0,174,12)); D=[(c,w,say(w,i,v)) for c,ps in C.items() for w in ps for i in sids for v in(1.0,)]; ND=[('neg',w,say(w,i,1.0)) for w in NEG for i in sids]
    for b,t in((1.5,.25),(2,.12),(2,.2)):
        k=mk(lines(b,t)); print('==',b,t)
        for lab,f in(('near',lambda x:x),('far',room)):
            T={}
            for c,w,x in D+ND:
                h=hits(k,f(x)); a=T.setdefault(c,[0,0,0,{}]); a[0]+=1
                if c!='neg': a[1]+= h==[c] or (len(set(h))==1 and h[0]==c)
                bad=[q for q in h if q!=c]
                if bad: a[2]+=1; a[3][w+'>'+bad[0]]=a[3].get(w+'>'+bad[0],0)+1
            print(lab,{c:f'{a[1]}/{a[0]} bad{a[2]}' for c,a in T.items()},{q:n for a in T.values() for q,n in a[3].items()},flush=True)
