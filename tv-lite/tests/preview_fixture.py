"""Loopback-only synthetic VOD catalogue for screenshots. No actual films or remote sources."""
import hashlib, html, json, math, struct, sys, zlib
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from pathlib import Path
from urllib.parse import urlparse, parse_qs

BASE = "http://10.0.2.2:8765"
TITLES = {
    "1": ["远山来信","潮汐边缘","冬夜微光","风中的城","蓝色航线","月下航海","漫长夏日","荒野回声"],
    "2": ["城市漫游者","山海之间","雾中的房间","时光档案","第七封信","春日事务所","星河公路","一公里外"],
    "3": ["周末出发吧","好朋友的餐桌","一起去露营","未知的旅程","今天有喜事","城市漫步","冬日小屋","海边星期天"],
}
CATEGORIES = {"1":"电影","2":"国产剧","3":"大陆综艺"}
PALETTES = [(13,39,69,126,192,220),(23,46,55,200,155,95),(26,19,65,184,105,179),(25,54,48,176,207,137),(42,30,40,226,136,117),(21,36,62,138,159,203)]
def films(cat):
    result=[]
    for i,title in enumerate(TITLES[cat]):
        fid=cat+str(i)
        result.append({"vod_id":fid,"vod_name":title,"type_name":CATEGORIES[cat],
            "vod_year":"2026","vod_pic":BASE+"/art/"+fid+".png","vod_time":"2026-12-%02d 13:00:00"%(26-i-int(cat)),
            "vod_area":"中国大陆","vod_remarks":"第%d集"%(i+2) if cat!="1" else "高清",
            "vod_content":"一次关于生活、旅程与相遇的故事。此作品和海报均为本地界面测试构造的数据，不是真实片源。",
            "vod_play_from":"本地测试线路","vod_play_url":"第1集$"+BASE+"/not-a-real-video.mp4"})
    return result
DATA=sum([films(c) for c in TITLES],[])
def png(fid):
    i=int(fid);w,h=240,360;a=PALETTES[i%len(PALETTES)];rows=[]
    cx,cy=w*(.22+.16*(i%4)),h*(.19+.11*(i%3))
    for y in range(h):
        row=bytearray()
        for x in range(w):
            t=y/h; glow=max(0,1-math.hypot(x-cx,y-cy)/125)*.7
            ridge=0.45*h+math.sin(x/31+i)*30+math.cos(x/59+i)*20
            v=.22+.58*(1-t)+glow if y<ridge else .12+.28*(1-t)+glow*.15
            if (x-cx)**2+(y-cy)**2<24**2:v=.94
            if (y>ridge and y<ridge+2):v=.55
            row.extend(int(max(0,min(255,a[j]+(a[j+3]-a[j])*v))) for j in range(3))
        rows.append(b"\0"+row)
    def chunk(tag,b):return struct.pack(">I",len(b))+tag+b+struct.pack(">I",zlib.crc32(tag+b)&0xffffffff)
    return b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",w,h,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(b"".join(rows)))+chunk(b"IEND",b"")
class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        u=urlparse(self.path);q=parse_qs(u.query)
        if u.path.startswith("/art/"):
            data=png(Path(u.path).stem);typ="image/png"
        elif u.path in ("/one","/two"):
            rows=DATA
            if q.get("t"):rows=films(q["t"][0])
            if q.get("ids"):rows=[r for r in rows if r["vod_id"] in q["ids"][0].split(",")]
            page=int(q.get("pg",["1"])[0]);pagecount=1
            if q.get("wd"):
                if q["wd"][0] in ("pageprobe","abc"):
                    rows=DATA[(page-1)*2:page*2];pagecount=3
                else:rows=[r for r in rows if q["wd"][0] in r["vod_name"]]
            obj={"class":[{"type_id":k,"type_name":v} for k,v in CATEGORIES.items()],"list":rows,"page":page,"pagecount":pagecount}
            data=json.dumps(obj,ensure_ascii=False).encode();typ="application/json"
        else:self.send_error(404);return
        self.send_response(200);self.send_header("Content-Type",typ);self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data)
def preset_json():
    return json.dumps({"sites":[{"key":n,"name":"本地测试源 "+n,"api":BASE+"/"+n,"type":1,"searchable":1} for n in ("one","two")]},ensure_ascii=False)
def preset():
    print(preset_json())
def preferences():
    print('<?xml version="1.0" encoding="utf-8"?><map><string name="local_json">'+html.escape(preset_json())+'</string><boolean name="online_suggest" value="false"/></map>')
def history():
    f=DATA[8];key=f["vod_name"]+"|2026|series";entry={"key":key,"site":"one","fingerprint":hashlib.sha256((BASE+"/one").encode()).hexdigest(),"id":f["vod_id"],"title":f["vod_name"],"year":"2026","pic":f["vod_pic"],"category":f["type_name"],"episode":"第2集","position":1020000,"duration":2760000}
    print('<?xml version="1.0" encoding="utf-8"?><map><string name="entries">'+html.escape(json.dumps([entry],ensure_ascii=False))+'</string></map>')
if __name__=="__main__":
    if len(sys.argv)>1:{"preset":preset,"history":history,"preferences":preferences}[sys.argv[1]]()
    else:ThreadingHTTPServer(("127.0.0.1",8765),Handler).serve_forever()
