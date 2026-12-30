exec(open('t2.py').read().split("sids=list")[0]); s0=open('t2.py').read(); i=s0.index("D='vits-melo"); exec(s0[i:s0.index("melo=[")])
L=["The Great Barrier Reef is the largest coral reef system in the world. It stretches for over two thousand kilometers along the coast of Australia.",
"Taiwan is having a cold front today. It is fourteen degrees in Xindian with a light drizzle, and tomorrow should be a little warmer.",
"A knight has to protect the king, and the game ends when the king has no safe square to go to. Try to control the center early.",
"She walked down the street, stopped at the bakery, and bought two loaves of bread and a bottle of milk before heading back home.",
"Bobby bought a boat by the bay. He bowed to the boat builder and sailed away while people waved goodbye from the shore.",
"To make a good cup of coffee, start with fresh beans, grind them just before brewing, and use water that is just below boiling.",
"The president said on Thursday that the new trade deal would lower prices, but many economists are not so sure about that."]
en=[say2(t,v) for t in L for v in (.9,1.1)]
exec(open('ev3.py').read().split("if __name__")[0].replace("exec(open('ev.py').read())","import sys\nexec(open('ev.py').read())"))
PATHS=10; A='/home/claude/ai-tablet/app/src/main/assets/kws/'
sec=sum(map(len,en))/16000
for n in('vol','mid','high'):
    k=mk(open(A+n+'.txt').read()); print(n,round(sec),'秒',[hits(k,x) for x in en if hits(k,x)],'room',[hits(k,room(x)*3) for x in en if hits(k,room(x)*3)],flush=True)
