import requests, json, time
H={"User-Agent":"XiaoBao/2.0 (personal home assistant; Android tablet)","Content-Type":"application/json"}
print("=====")
F="""fragment T on PopularTitlesConnection { edges { node { objectType content(country: $c, language: $l) { title originalReleaseYear runtime scoring { imdbScore } }
 offers(country: $c, platform: WEB) { monetizationType retailPrice(language: $l) standardWebURL package { technicalName clearName } } } } }"""
def q(titles):
    d=" ".join(f"$q{i}: String!" for i in range(len(titles)))
    body=" ".join(f"t{i}: popularTitles(country: $c, first: 2, filter: {{searchQuery: $q{i}, includeTitlesWithoutUrl: true}}) {{ ...T }}" for i in range(len(titles)))
    v={"c":"TW","l":"zh-TW"}; v.update({f"q{i}":t for i,t in enumerate(titles)})
    t=time.time(); r=requests.post("https://apis.justwatch.com/graphql",headers=H,json={"query":f"query S($c: Country!, $l: Language!, {d}) {{ {body} }} "+F,"variables":v},timeout=30)
    print(r.status_code,len(r.text),round(time.time()-t,2)); return r
T=["阿甘正傳","搶救雷恩大兵","浩劫重生","綠色奇蹟","羅馬假期","臥虎藏龍","摩登時代","Casablanca","魷魚遊戲","泰德拉索"]
r=q(T); j=r.json()
if j.get("errors"): print(json.dumps(j["errors"])[:900])
for i,t in enumerate(T):
    for e in ((j.get("data") or {}).get(f"t{i}") or {}).get("edges",[]):
        n=e["node"]; print(t,"|",n["objectType"],n["content"]["title"],n["content"]["originalReleaseYear"],n["content"]["scoring"], sorted({(o["package"]["technicalName"],o["monetizationType"],o["retailPrice"]) for o in n["offers"]},key=str)[:8])
        for o in n["offers"]:
            if o["package"]["technicalName"] in("netflix","itunes","appletvplus"): print("    ",o["package"]["technicalName"],o["monetizationType"],o["standardWebURL"][:130])
