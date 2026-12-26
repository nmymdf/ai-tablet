import requests, urllib.parse as U, re, html, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
S=requests.Session()
def v(q,extra=""):
    t=S.get("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus(q)+extra,headers=H,timeout=20).text; o=[]
    for x in t.split('data-referenceurl="')[1:]:
        m=re.match(r'https?://(?:www\.)?youtube\.com/watch\?v=([\w-]{11})',x); d=re.findall(r'>\s*(\d{1,2}:\d{2}(?::\d{2})?)\s*<',x); a=re.findall(r'alt="([^"]+)"',x)
        if m and d: 
            n=0
            for k in d[0].split(":"): n=n*60+int(k)
            o.append((n//60,html.unescape(re.sub("<.*?>","",html.unescape(a[0])))[:46] if a else ""))
    print(f"[{q}]{extra} yt={len(o)} long={[z for z in o if z[0]>=45][:5]}",flush=True); time.sleep(2)
for q in ["摩登時代 Modern Times 1936","卓別林 Charlie Chaplin","羅馬假期 Roman Holiday 1953","胡金銓 俠女","李小龍 電影"]:
    for e in ["","&length=long","&vdur=long","&dur=long"]: v(q,e)
    v(q+" site:youtube.com","&length=long"); v(q+" full movie site:youtube.com")
