import requests, urllib.parse as U, time
H={"User-Agent":"Mozilla/5.0 (Linux; Android 10; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36","Accept-Language":"zh-TW,zh;q=0.9,en;q=0.7"}
print("=====")
def c(tag,u,acc=True):
    h=dict(H); 
    if not acc: h["Accept"]=None
    try: r=requests.get(u,headers=h,timeout=15)
    except Exception as e: print(tag,repr(e)[:200]); return
    print(tag,r.status_code,len(r.text),r.text.count('<h3 class="title'),[(x.status_code,x.headers.get("location","")[:160]) for x in r.history],flush=True)
    if r.status_code!=200: print("  ",r.text[:300].replace("\n"," "))
for i in range(3):
    for q in ["今天 汽油 價格","台積電 法說會","新店 美食"]:
        c("tw  ",f"https://tw.search.yahoo.com/search?p={U.quote(q)}"); c("tw noaccept",f"https://tw.search.yahoo.com/search?p={U.quote(q)}",False); c("plus",f"https://tw.search.yahoo.com/search?p={U.quote_plus(q)}")
    time.sleep(3)
