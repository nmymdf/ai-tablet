import requests, urllib.parse as U, re, html, json, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
def g(u,**k):
    try: return requests.get(u,headers=H,timeout=20,**k)
    except Exception as e: print("ERR",repr(e)[:150])
print("=====")
for i in ["81040344","80025678","70143836","60000724","1","70153404","80192098"]:
    r=g(f"https://www.netflix.com/tw/title/{i}"); 
    if r is not None: print("NF",i,r.status_code,r.url[:70],len(r.text),[x.status_code for x in r.history],re.findall(r"<title[^>]*>(.*?)</title>",r.text)[:1])
def y(q):
    r=g("https://tw.search.yahoo.com/search?p="+U.quote_plus(q)); o=[]
    for x in r.text.split('class="compTitle')[1:]:
        u=re.search(r'/RU=([^/"]+)/RK',x); h=re.search(r'<h3[^>]*>(.*?)</h3>',x,re.S)
        if u and h: o.append((U.unquote(u.group(1))[:110],html.unescape(re.sub("<.*?>","",h.group(1)))[:45]))
    return r.status_code,o
t=time.time()
for q in ["阿甘正傳","搶救雷恩大兵","浩劫重生","綠色奇蹟","羅馬假期","臥虎藏龍","少年Pi的奇幻漂流","摩登時代"]:
    s,o=y(q+" netflix netflix.com/title"); print("N",q,s,[r for r in o if "netflix.com" in r[0]][:2])
    s,o=y(q+" Apple TV tv.apple.com"); print("A",q,s,[r for r in o if "tv.apple.com" in r[0]][:2])
print("16 queries",time.time()-t)
for p in ["term=tom+hanks&attribute=actorTerm&entity=movie","term=湯姆漢克斯&media=movie","term=阿甘正傳&media=movie","term=forrest+gump&media=movie"]:
    r=g("https://itunes.apple.com/search?country=tw&limit=6&"+p); print("IT",p,r.status_code,[(x.get("trackName"),x.get("trackPrice"),x.get("trackRentalPrice"),x.get("trackViewUrl","")[:80]) for x in r.json().get("results",[])][:5])
r=g("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus("卓別林 摩登時代 完整版"))
j=r.text.find('data-referenceurl="https://www.youtube'); b=r.text[j-300:j+2600]
for k in range(0,len(b),880): print("|"+b[k:k+880].replace("\n"," "))
