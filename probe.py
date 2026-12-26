import requests, urllib.parse as U, re, html
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
t=requests.get("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus("卓別林 完整版 電影"),headers=H,timeout=20).text
S=t.split('data-referenceurl="')[1:]; print(len(S))
for x in S[:14]:
    print(x[:60],"|",re.findall(r'alt="([^"]+)"',x)[:1],"|",re.findall(r'>\s*(\d{1,2}:\d{2}(?::\d{2})?)\s*<',x)[:3])
print("|"+S[0][:1500].replace("\n"," "))
