import requests, urllib.parse as U, re, html, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
def g(u,**k):
    try: return requests.get(u,headers=H,timeout=20,**k)
    except Exception as e: print("ERR",repr(e)[:150])
print("=====")
def show(q):
    r=g("https://tw.search.yahoo.com/search?p="+U.quote_plus(q)); t=r.text
    print(q,r.status_code,len(t),[x.status_code for x in r.history],"compTitle",t.count('class="compTitle'),"RU",t.count("/RU="),re.findall("<title>(.*?)</title>",t)[:1])
    return t
t=show("阿甘正傳 netflix netflix.com/title")
v=re.sub(r'(?s)<(script|style)[^>]*>.*?</\1>',' ',t); print("|"+re.sub(r'\s+',' ',re.sub('<[^>]*>',' ',v))[:700])
i=t.find("/RU="); print("|"+t[max(0,i-600):i+900].replace("\n"," "))
time.sleep(5); show("今天 天氣"); time.sleep(5); show("魷魚遊戲 netflix"); 
r=g("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus("卓別林 摩登時代 完整版")); print("video",r.status_code,len(r.text),r.text.count("data-referenceurl"))
for u in ["https://www.wikidata.org/w/api.php?action=wbsearchentities&search=湯姆漢克斯&language=zh&format=json&limit=2","https://apis.justwatch.com/graphql"]:
    r=g(u); print(u[:60],r.status_code,r.text[:200])
