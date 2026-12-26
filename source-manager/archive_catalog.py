"""Opt-in Internet Archive public-domain-labelled silent-film metadata adapter.

No video is downloaded or proxied by this service. Item labels are uploader
metadata, not a legal determination. The operator chooses whether to enable it.
"""
import json
import math
import re
import threading
import time
import urllib.parse
import urllib.request
from functools import lru_cache

KEY = "public-archive"
COLLECTION = "silent_films"
MARKS = {
    "https://creativecommons.org/publicdomain/mark/1.0/",
    "http://creativecommons.org/publicdomain/mark/1.0/",
}
ID = re.compile(r"^[A-Za-z0-9_.-]{1,150}$")
LIMIT = 40
MAX_JSON = 4 * 1024 * 1024
slots = threading.BoundedSemaphore(3)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None
opener = urllib.request.build_opener(NoRedirect())
@lru_cache(maxsize=256)
def _cached(path, bucket):
    with slots:
        req = urllib.request.Request("https://archive.org" + path,
            headers={"User-Agent": "HomeTheater/0.2 (metadata only)", "Accept": "application/json"})
        with opener.open(req, timeout=10) as response:
            data = response.read(MAX_JSON + 1)
        if len(data) > MAX_JSON:
            raise ValueError("Archive response too large")
        return json.loads(data)

def get(path):
    return _cached(path, int(time.monotonic()//120))

def values(v):
    return v if isinstance(v,list) else [v]

def allowed(d):
    meta = d.get("metadata", {})
    return (not d.get("is_dark") and meta.get("mediatype") == "movies"
            and COLLECTION in values(meta.get("collection"))
            and bool(MARKS.intersection(str(x) for x in values(meta.get("licenseurl"))))
            and not any(str(meta.get(k,"")).lower() in ("true","1","yes") for k in ("access-restricted-item","is_dark")))

def files(d):
    if not allowed(d):
        return []
    result=[]
    for f in d.get("files",[]):
        name=f.get("name","")
        if not isinstance(name,str) or not name.lower().endswith(".mp4") or any(c in name for c in ("#", "$", "\\", "\x00")):
            continue
        if name.startswith("/") or any(p in ("",".","..") for p in name.split("/")):continue
        if str(f.get("private", "")).lower() in ("true","1","yes"):continue
        result.append(name)
    return result[:20]

def item(identifier):
    if not ID.fullmatch(identifier):
        raise ValueError("Invalid archive identifier")
    d=get("/metadata/"+urllib.parse.quote(identifier,safe=""))
    return d if allowed(d) else None

def row(identifier,title,year="",content=""):
    return {"vod_id":identifier,"vod_name":str(title)[:240],"vod_pic":"https://archive.org/services/img/"+identifier,
            "vod_remarks":str(year)[:20]+" · PD标签","vod_content":str(content)[:1000],
            "type_id":"silent","type_name":"公版标记默片"}

def query(params):
    first=lambda k,default="":params.get(k,[default])[0]
    ids=first("ids")
    play=first("play")
    if play:
        identifier,sep,filename=play.partition("|")
        d=item(identifier) if sep else None
        if not d or filename not in files(d):return {"parse":0,"jx":0,"url":"","msg":"不可用或未标记公版"}
        return {"parse":0,"jx":0,"url":"https://archive.org/download/"+identifier+"/"+urllib.parse.quote(filename,safe="/")}
    if ids:
        identifier=ids.split(",")[0]
        d=item(identifier)
        if not d:return {"list":[]}
        m=d["metadata"];r=row(identifier,m.get("title",identifier),m.get("year",""),"Internet Archive：上传者标记公版，使用前核对权利及版本。")
        names=files(d)
        r.update(vod_play_from="Archive 直连",vod_play_url="#".join("版本"+str(i+1)+"$"+identifier+"|"+n for i,n in enumerate(names)))
        return {"list":[r]}
    # Escape Solr syntax by building a single quoted phrase.
    word=first("wd").strip()[:100].replace("\\"," ").replace('"'," ")
    q='collection:'+COLLECTION+' AND mediatype:movies AND ('+' OR '.join('licenseurl:"'+x+'"' for x in sorted(MARKS))+')'
    if word:q+=' AND (title:"'+word+'" OR creator:"'+word+'")'
    try:page=max(1,min(100,int(first("pg","1"))))
    except ValueError:page=1
    args={"q":q,"fl[]":["identifier","title","year"],"rows":LIMIT,"page":page,"output":"json","sort[]":"downloads desc"}
    response=get("/advancedsearch.php?"+urllib.parse.urlencode(args,doseq=True))["response"]
    rows=[]
    for m in response.get("docs",[]):
        identifier=m.get("identifier","")
        if isinstance(identifier,str) and ID.fullmatch(identifier):rows.append(row(identifier,m.get("title",identifier),m.get("year","")))
    total=int(response.get("numFound",0))
    return {"class":[{"type_id":"silent","type_name":"公版标记默片"}],"list":rows,"page":page,"pagecount":max(1,math.ceil(total/LIMIT)),"total":total,"limit":LIMIT}
