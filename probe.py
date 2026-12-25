import requests, urllib.parse as U, time, re, html
H={"User-Agent":"XiaoBao/1.2 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
def c(tag,u,pat,**h):
    try: r=requests.get(u,headers={**H,**h},timeout=15)
    except Exception as e: print(tag,repr(e)[:200]); return
    m=re.findall(pat,r.text,re.S); print(tag,r.status_code,len(r.text),len(m),[html.unescape(re.sub("<.*?>","",str(x)))[:60] for x in m[:4]],flush=True)
for q in ["今天 汽油 價格","台積電 法說會","新店 美食"]:
    e=U.quote_plus(q); c("yahoo",f"https://tw.search.yahoo.com/search?p={e}",r'<h3 class="title.*?aria-label="([^"]*)"'); c("yvideo",f"https://tw.video.search.yahoo.com/search/video?p={e}",r'data-referenceurl="(https://www.youtube.com/watch[^"]*)"')
    c("bnews",f"https://www.bing.com/news/search?q={e}&format=rss&setlang=zh-tw&cc=tw","<title>(.*?)</title>"); c("gnews",f"https://news.google.com/rss/search?q={e}+when:7d&hl=zh-TW&gl=TW&ceid=TW:zh-Hant","<title>(.*?)</title>")
    c("wiki",f"https://zh.wikipedia.org/w/api.php?action=query&list=search&srsearch={e}&format=json&srlimit=4",'"title":"(.*?)"')
for s in ["TWD=X","NVDA","GC=F"]: c("yfin",f"https://query1.finance.yahoo.com/v8/finance/chart/{s}?range=1d&interval=1d",'"regularMarketPrice":([\d.]+)')
c("twse","https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=tse_2330.tw&json=1&delay=0",'"z":"(.*?)"')
c("wx","https://api.open-meteo.com/v1/forecast?latitude=25&longitude=121.5&current=temperature_2m",'"temperature_2m":([\d.]+)')
c("cpc robots","https://tw.search.yahoo.com/robots.txt","(?m)^(.*)$"); print(requests.get("https://tw.search.yahoo.com/robots.txt",headers=H).text[:600])
