import subprocess, time, urllib.parse as U
UA="Mozilla/5.0 (Linux; Android 10; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
print("=====")
def c(tag,q,*h):
    r=subprocess.run(["curl","-sS","-m","15","-A",UA,"-H","Accept-Language: zh-TW,zh;q=0.9,en;q=0.7",*h,"-w","\n%{http_code} %{http_version} %{size_download}","https://tw.search.yahoo.com/search?p="+q],capture_output=True,text=True).stdout
    print(tag, r.split("\n")[-1], r.count('<h3 class="title'), flush=True)
a="今天 汽油 價格"
for i in range(3):
    c("pct20",U.quote(a)); c("plus",U.quote_plus(a)); c("h1 plus",U.quote_plus(a),"--http1.1"); c("h2 accept html",U.quote(a),"-H","Accept: text/html,application/xhtml+xml,*/*;q=0.8"); c("gzip+plus h2",U.quote_plus(a),"--compressed"); c("other q",U.quote("台積電 法說會")); time.sleep(4)
