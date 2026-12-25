import requests, re, html, urllib.parse as U
H={"User-Agent":"Mozilla/5.0 (Linux; Android 10; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
def g(u,**k):
    try: r=requests.get(u,headers=H,timeout=15,**k); return r.status_code,r.text
    except Exception as e: return 0,repr(e)
def T(x): return [html.unescape(re.sub('<.*?>','',t))[:70] for t in x]
for q in ["今天 汽油 價格","iPhone 18 價格","鼎泰豐 新店 營業時間","台灣 現任 行政院長","weather radar taiwan"]:
    e=U.quote(q); print("=====",q)
    for n,u in {"bing-tw":f"https://www.bing.com/search?q={e}&format=rss&setlang=zh-tw&cc=tw","bing-mkt":f"https://www.bing.com/search?q={e}&format=rss&mkt=zh-TW","bing-plain":f"https://www.bing.com/search?q={e}&format=rss"}.items():
        s,t=g(u); print(n,s,T(re.findall(r"<item><title>(.*?)</title>",t))[:6])
    s,t=g(f"https://www.bing.com/search?q={e}&mkt=zh-TW&setlang=zh-tw"); print("bing-html",s,len(t),T(re.findall(r'<h2[^>]*><a[^>]*>(.*?)</a>',t,re.S))[:6])
    s,t=g(f"https://html.duckduckgo.com/html/?q={e}&kl=tw-tzh"); print("ddg",s,len(t),T(re.findall(r'class="result__a"[^>]*>(.*?)</a>',t,re.S))[:6])
    s,t=g(f"https://lite.duckduckgo.com/lite/?q={e}&kl=tw-tzh"); print("ddglite",s,len(t),T(re.findall(r"class='result-link'>(.*?)</a>",t,re.S))[:6])
    s,t=g(f"https://tw.search.yahoo.com/search?p={e}"); print("yahoo",s,len(t),T(re.findall(r'<h3[^>]*>(.*?)</h3>',t,re.S))[:6])
q=U.quote("鄧麗君 月亮代表我的心")
for n,u in {"bvid":f"https://www.bing.com/videos/search?q={q}+youtube&format=rss","bvid2":f"https://www.bing.com/videos/search?q={q}+site%3Ayoutube.com","yv":f"https://tw.video.search.yahoo.com/search/video?p={q}"}.items():
    s,t=g(u); t=html.unescape(U.unquote(t)); print(n,s,len(t),list(dict.fromkeys(re.findall(r"watch\?v=([\w-]{11})",t)))[:9], t[:150].replace("\n"," "))
for b in("HEAD","main"): s,t=g(f"https://raw.githubusercontent.com/nmymdf/gold/{b}/data/bot.csv"); print("gold",b,s,t[-60:])
