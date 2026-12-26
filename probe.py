import requests, urllib.parse as U, re, html, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
t=requests.get("https://tw.video.search.yahoo.com/search/video?p="+U.quote_plus("Modern Times 1936 Chaplin full movie youtube"),headers=H,timeout=20).text
for x in t.split('data-referenceurl="')[1:26]:
    txt=re.sub(r"\s+"," ",re.sub("<[^>]*>","|",html.unescape(x[x.find('alt='):]))); print(x[:46],"||",re.sub(r"(\| ?)+","|",txt)[:230])
