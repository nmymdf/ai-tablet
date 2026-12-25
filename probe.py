import requests, urllib.parse as U, re, html
H={"User-Agent":"XiaoBao/1.2 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
t=requests.get("https://tw.search.yahoo.com/search?p="+U.quote_plus("今天 汽油 價格"),headers=H).text
i=[m.start() for m in re.finditer("/RU=https",t)]; print(len(i)); j=i[min(3,len(i)-1)]
b=re.sub(r'<svg.*?</svg>','',t[j-500:j+3600],flags=re.S)
for k in range(0,len(b),880): print("|"+b[k:k+880].replace("\n"," "))
s=re.split(r'class="compTitle',t); print(len(s))
for x in s[1:9]:
    u=re.search(r'href="([^"]*)"',x); d=re.search(r'class="compText[^>]*>(.*?)</div>',x,re.S); h3=re.search(r'<h3[^>]*>(.*?)</h3>',x,re.S)
    print("T",u and u.group(1)[:140],"|",h3 and html.unescape(re.sub("<.*?>","~",h3.group(1)))[:160],"|",d and html.unescape(re.sub("<.*?>","",d.group(1)))[:120])
t=requests.get("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus("鄧麗君 月亮代表我的心"),headers=H).text
j=t.find('data-referenceurl="https://www.youtube'); print("V|"+t[j:j+880].replace("\n"," "))
