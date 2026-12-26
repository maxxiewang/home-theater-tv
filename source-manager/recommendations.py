"""Optional TMDB trending metadata only; never provides playback URLs."""
import json
import re
import threading
import time
import urllib.request

NOTICE="This product uses the TMDB API but is not endorsed or certified by TMDB."
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        return None
opener=urllib.request.build_opener(NoRedirect())
class Recommendations:
    def __init__(self,token=""):
        self.token=token.strip()
        self.locks={kind:threading.RLock() for kind in ("movie","tv")}
        self.cache={}
    @property
    def enabled(self):return bool(self.token)
    def fetch(self,kind):
        if kind not in ("movie","tv"):raise ValueError("Invalid category")
        req=urllib.request.Request("https://api.themoviedb.org/3/trending/"+kind+"/day?language=zh-CN",
              headers={"Authorization":"Bearer "+self.token,"Accept":"application/json","User-Agent":"HomeTheater/0.3"})
        with opener.open(req,timeout=7) as r:
            data=r.read(2*1024*1024+1)
        if len(data)>2*1024*1024:raise ValueError("Metadata response too large")
        return json.loads(data)
    def get(self,kind):
        if not self.enabled:raise ValueError("TMDB_READ_TOKEN not configured")
        if kind not in ("movie","tv"):raise ValueError("Invalid category")
        with self.locks[kind]:
            old=self.cache.get(kind)
            if old and time.monotonic()-old[0]<900:return {"list":old[1],"stale":False,"attribution":NOTICE}
            try:
                rows=[]
                for x in self.fetch(kind).get("results",[])[:40]:
                    if x.get("adult"):continue
                    title=x.get("title" if kind=="movie" else "name")
                    if not title or not isinstance(title,str):continue
                    path=x.get("poster_path")
                    poster="https://image.tmdb.org/t/p/w342"+path if isinstance(path,str) and re.fullmatch(r"/[A-Za-z0-9_.-]+",path) else ""
                    date=x.get("release_date" if kind=="movie" else "first_air_date") or ""
                    rows.append({"vod_id":kind+":"+str(x.get("id")),"vod_name":title,"vod_pic":poster,
                                 "vod_remarks":str(date)[:4]+" · 查找片源","vod_content":str(x.get("overview") or "")[:1200],
                                 "original_title":x.get("original_title" if kind=="movie" else "original_name") or "",
                                 "metadata_only":True})
                self.cache[kind]=(time.monotonic(),rows)
                return {"list":rows,"stale":False,"attribution":NOTICE}
            except Exception:
                if old:return {"list":old[1],"stale":True,"attribution":NOTICE}
                raise
