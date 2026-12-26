import json,urllib.request
def q(s):
    b={"query":"query S($c: Country!, $l: Language!, $q: String!) { popularTitles(country: $c, first: 6, filter: {searchQuery: $q, includeTitlesWithoutUrl: true}) { edges { node { objectType content(country: $c, language: $l) { title originalTitle originalReleaseYear } offers(country: $c, platform: WEB) { standardWebURL package { technicalName } } } } } }","variables":{"c":"TW","l":"zh-TW","q":s}}
    r=urllib.request.Request("https://apis.justwatch.com/graphql",json.dumps(b).encode(),{"Content-Type":"application/json","User-Agent":"XiaoBao/2.1 (personal home assistant; Android tablet)"})
    for e in json.load(urllib.request.urlopen(r))["data"]["popularTitles"]["edges"]:
        n=e["node"]; print(s,"|",n["objectType"],n["content"],[o["standardWebURL"] for o in (n["offers"] or []) if o["package"]["technicalName"] in("netflix",)][:1])
for s in("魷魚遊戲","Squid Game","后翼棄兵","怪奇物語","華燈初上","紙牌屋"): q(s)
