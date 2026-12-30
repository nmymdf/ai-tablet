exec(open('ev.py').read()); exec(open('l3.py').read()); D3=pickle.load(open('s3.pkl','rb')); C['nb']+=D3['near']
import itertools
PATHS=4
def mk(txt):
    open('k.txt','w').write(txt)
    return s.KeywordSpotter(tokens=M+'tokens.txt',encoder=M+f'encoder-epoch-{e}-left-64.int8.onnx',decoder=M+f'decoder-epoch-{e}-left-64.onnx',joiner=M+f'joiner-epoch-{e}-left-64.int8.onnx',num_threads=1,keywords_file='k.txt',max_active_paths=PATHS)
def cross(A,b,t,tag): return [' '.join(v)+f' :{b} #{t} @{tag}' for v in itertools.product(*A) if all(q in tok for q in ' '.join(v).split())]
AI=['āi','ài','ái','ǎi','AY1','ēi','EY1']
X1=['x iǎo','x iáo','j iǎo','q iáo','iǎo']; BA=['b ǎo','b áo']
def xb(b,t): return cross([['áo','ǎo','iǎo','iáo','iāo','x iǎo','x iáo'],BA,['x iǎo','x iáo','j iǎo','iǎo'],['b ǎo','b áo','b ào']],b,t,'小寶小寶')+cross([['b ǎo','b áo'],['x iǎo','x iáo'],['b ǎo']],b,min(.3,t*1.7),'小寶小寶')
def hx(b,t): return cross([AI,X1,['b ǎo','b áo','b ào']],b,t,'小寶')
def hb(b,t): return cross([AI,['b ō','g uō','g uó','B OW1','b ó'],['b ō','g uō','g uó','B OW1','B OW0','b ó','b o','g uò']],b,t,'BoBo')+cross([['HH AY1','AY1'],['B OW1 B','B OW1 G','B OW1 B AH0']],b,t,'BoBo')
if __name__=='__main__':
  C['neg']=C['neg'][::2]
  for PATHS in (4,10):
    for b,t in((2,.12),(1.5,.2)):
        rep(f'P{PATHS} 小寶小寶 {b}','\n'.join(xb(b,t))+'\n',C['xb'])
        rep(f'P{PATHS} Hi小寶 {b}','\n'.join(hx(b,t))+'\n',D3['hixb'])
        rep(f'P{PATHS} HiBoBo {b}','\n'.join(hb(b,t))+'\n',D3['hibb'])
