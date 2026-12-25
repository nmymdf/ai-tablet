import requests, re, html, urllib.parse as U
H={"User-Agent":"Mozilla/5.0 (Linux; Android 10; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
def g(u):
    r=requests.get(u,headers=H,timeout=15); return r.status_code,r.text
print("=====")
s,t=g("https://tw.search.yahoo.com/search?p="+U.quote("今天 汽油 價格")); i=t.find('<h3'); 
b=re.sub(r'<svg.*?</svg>|style="[^"]*"|data-[\w-]+="[^"]*"','',t[i-1500:i+5200],flags=re.S)
for k in range(0,len(b),880): print("|"+b[k:k+880].replace("\n"," "))
s,t=g("https://tw.video.search.yahoo.com/search/video?p="+U.quote("鄧麗君 月亮代表我的心")); 
i=re.search(r'watch(\?|%3[fF])v(=|%3[dD])',t).start(); print("VIDEO",i)
b=t[i-1200:i+2600]
for k in range(0,len(b),880): print("|"+b[k:k+880].replace("\n"," "))
for q in ["行政院 最新","油價","美國總統"]:
    s,t=g("https://www.bing.com/news/search?q="+U.quote(q)+"&format=rss&setlang=zh-tw&cc=tw"); print("bnews",q,s,re.findall("<title>(.*?)</title>",t)[1:7])
