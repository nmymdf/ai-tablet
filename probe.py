import requests, urllib.parse as U, re, html
H={"User-Agent":"XiaoBao/1.7 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
def s(q):
    t=requests.get("https://tw.search.yahoo.com/search?p="+U.quote_plus(q),headers=H,timeout=20).text; o=[]
    for x in t.split('class="compTitle')[1:]:
        u=re.search(r'/RU=([^/"]+)/RK',x); h=re.search(r'<h3[^>]*>(.*?)</h3>',x,re.S)
        if u and h: o.append((U.unquote(u.group(1)),html.unescape(re.sub("<.*?>","",h.group(1)))[:50]))
    return o
for q in ["魷魚遊戲","黑暗榮耀","怪奇物語","模仿犯","The Crown","淚之女王"]:
    print("N",q,[r for r in s(q+" netflix 線上看 netflix.com/title") if "netflix.com" in r[0]][:3])
for q in ["泰德拉索","Severance","慢馬","Foundation"]:
    print("A",q,[r for r in s(q+" Apple TV tv.apple.com") if "tv.apple.com" in r[0]][:3])
r=requests.get("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=dQw4w9WgXcQ",headers=H,timeout=15); print(r.status_code,r.text[:200])
