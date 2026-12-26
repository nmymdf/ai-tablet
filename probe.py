import requests, re, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
for v in ["lPP9iA7Ts5I","CS1JE7Ec4gU","6n9ESFJTnHs","4jDKW2S4UF0"]:
    for u in (f"https://www.youtube.com/watch?v={v}",f"https://www.youtube.com/embed/{v}"):
        t=time.time(); r=requests.get(u,headers=H,timeout=20); x=r.text; i=[m.start() for m in re.finditer(r'lengthSeconds',x)]
        print(v,u[24:30],r.status_code,len(x),round(time.time()-t,1),i[:2],re.findall(r'lengthSeconds\\?":\\?"?(\d+)',x)[:2],re.findall(r'itemprop="duration" content="(.*?)"',x)[:1],re.findall(r'"approxDurationMs":"(\d+)',x)[:1],re.findall(r'"status":"(\w+)"',x)[:1])
