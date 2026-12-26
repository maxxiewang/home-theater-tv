"""Hand-selected public-domain-labelled early films from Wikimedia Commons metadata.
Catalog only. URLs reference Commons; this service does not download any media.
"""
import json
import math
from pathlib import Path
KEY = "commons-classics"
DATA = json.loads(Path(__file__).with_name("commons_films.json").read_text("utf-8"))
BY_ID = {str(row["id"]):row for row in DATA}
def entry(row, detail=False):
    duration = round(float(row.get("length") or 0)/60, 1)
    result={"vod_id":str(row["id"]),"vod_name":row["title"],"vod_pic":row["thumb"],
            "vod_remarks":str(row["year"])+" · "+str(duration)+" 分钟 · 公版标记",
            "type_id":"classic","type_name":"早期电影"}
    if detail:
        result.update(vod_content="来源：Wikimedia Commons；权利标记：Public domain。档案页："+row["page"],
                      vod_play_from="Commons 直连",vod_play_url="播放$"+str(row["id"]))
    return result
def query(params):
    first=lambda k,default="":params.get(k,[default])[0]
    if first("play"):
        r=BY_ID.get(first("play"))
        return {"parse":0,"jx":0,"url":r["url"] if r else ""}
    if first("ids"):
        return {"list":[entry(BY_ID[k],True) for k in first("ids").split(",") if k in BY_ID]}
    word=first("wd").casefold().strip()
    rows=[r for r in DATA if not word or word in (r["title"]+" "+r["original_title"]+" "+str(r["year"])).casefold()]
    try:page=max(1,int(first("pg","1")))
    except ValueError:page=1
    page_size=30
    return {"class":[{"type_id":"classic","type_name":"早期电影"}],"list":[entry(r) for r in rows[(page-1)*page_size:page*page_size]],"page":page,"pagecount":max(1,math.ceil(len(rows)/page_size)),"total":len(rows)}
