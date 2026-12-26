"""LAN-only source manager and read-only local media adapter for CatVod TV."""
from __future__ import annotations
import base64
import copy
import hashlib
import hmac
import json
import math
import mimetypes
import os
import re
import secrets
import archive_catalog
import commons_catalog
from recommendations import Recommendations
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, quote, urlsplit

MAX_BODY = 2 * 1024 * 1024
MEDIA_EXT = {".mp4", ".mkv", ".mov", ".webm", ".m4v", ".avi", ".ts", ".flv"}
RESERVED_KEY = "home-library"
SOURCE_KEY = re.compile(r"^[\w.:-]{1,100}$", re.UNICODE)


def http_url(value):
    if not isinstance(value, str) or not value or any(c.isspace() for c in value):
        return False
    try:
        u = urlsplit(value)
        return u.scheme in ("http", "https") and bool(u.hostname) and not u.username and not u.password and not u.fragment
    except ValueError:
        return False


def validate(document, allow_scripts=False):
    """Preserve approved source fields, but never fetch or execute remote source code on NAS."""
    if not isinstance(document, dict):
        raise ValueError("配置必须是 JSON 对象")
    config = copy.deepcopy(document)
    config.pop("notice", None)
    if "urls" in config:
        raise ValueError("请导入单个配置里的 sites，而不是多仓地址列表")
    sites = config.get("sites", [])
    if not isinstance(sites, list) or len(sites) > 500:
        raise ValueError("sites 必须是数组，最多 500 个")
    forbidden = ("spider", "jar", "parses", "rules", "headers", "hosts", "proxy", "doh", "service")
    if not allow_scripts and any(config.get(k) for k in forbidden):
        raise ValueError("包含执行脚本、解析、代理等高级配置。默认禁用；仅可导入审核过的自有来源")
    safe_fields = {"key","name","type","api","searchable","quickSearch","filterable","changeable","categories","style","timeout","lang","indexs","hide","danmaku"}
    seen = {RESERVED_KEY, archive_catalog.KEY, commons_catalog.KEY}
    for i, site in enumerate(sites):
        if not isinstance(site, dict):
            raise ValueError(f"第 {i+1} 个源必须是对象")
        key, name, kind, api = (site.get(k) for k in ("key", "name", "type", "api"))
        if not isinstance(key, str) or not SOURCE_KEY.fullmatch(key) or key in seen:
            raise ValueError(f"第 {i+1} 个源 key 无效、重复或保留")
        seen.add(key)
        if not isinstance(name, str) or not name.strip() or len(name) > 100:
            raise ValueError(f"{key}: 名称必须为 1–100 个字符")
        if type(kind) is not int or kind not in ([0, 1, 3, 4] if allow_scripts else [0, 1, 4]):
            raise ValueError(f"{key}: 不支持的 type")
        if kind != 3 and not http_url(api):
            raise ValueError(f"{key}: api 必须是完整 HTTP(S) 地址")
        if kind == 3 and (not isinstance(api, str) or not api.strip()):
            raise ValueError(f"{key}: 脚本 api 不能为空")
        if not allow_scripts and any(site.get(k) for k in ("jar", "playUrl", "header", "headers", "ext", "click")):
            raise ValueError(f"{key}: 高级配置默认禁用")
        if not allow_scripts:
            sites[i] = {k: v for k, v in site.items() if k in safe_fields}
    lives = config.get("lives", [])
    if not isinstance(lives, list) or len(lives) > 500:
        raise ValueError("lives 必须是数组，最多 500 个")
    for i, live in enumerate(lives):
        if not isinstance(live, dict) or not http_url(live.get("url")):
            raise ValueError("直播列表必须使用完整的授权 HTTP(S) 地址")
        if not allow_scripts and any(live.get(k) for k in ("jar", "api", "header", "headers", "ext", "click")):
            raise ValueError("直播高级配置默认禁用")
        if not allow_scripts:
            lives[i] = {k: v for k,v in live.items() if k in {"name","url","epg","logo"}}
    # Preserve only supported top-level fields; no notices/remote appearance or proxy controls by default.
    keys = ("sites", "lives") + (forbidden + ("flags",) if allow_scripts else ())
    return {k: config[k] for k in keys if k in config} | {"sites": sites, "archive_enabled": config.get("archive_enabled") is True, "commons_enabled": config.get("commons_enabled") is True}


class State:
    def __init__(self, data, allow_scripts=False):
        self.path = Path(data) / "sources.json"
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self.lock = threading.RLock()
        self.allow_scripts = allow_scripts
        if self.path.exists():
            self.doc = json.loads(self.path.read_text("utf-8"))
            self.doc["config"] = validate(self.doc["config"], allow_scripts)
        else:
            self.doc = {"token": secrets.token_urlsafe(24), "revision": 0, "config": {"sites": [], "lives": []}, "disabled": []}
            self._write(self.doc)

    def _write(self, doc):
        temp = self.path.with_suffix(".tmp")
        temp.write_text(json.dumps(doc, ensure_ascii=False, indent=2), "utf-8")
        os.chmod(temp, 0o600)
        os.replace(temp, self.path)

    def get(self):
        with self.lock:
            return copy.deepcopy(self.doc)

    def save(self, payload):
        config = validate(payload.get("config"), self.allow_scripts)
        disabled = payload.get("disabled", [])
        if not isinstance(disabled, list) or any(not isinstance(k, str) for k in disabled):
            raise ValueError("disabled 必须是 key 数组")
        disabled = sorted(set(disabled) & {s["key"] for s in config["sites"]})
        with self.lock:
            if payload.get("revision") != self.doc["revision"]:
                raise Conflict("配置已被修改，请刷新后重新编辑")
            next_doc = {**self.doc, "revision": self.doc["revision"] + 1, "config": config, "disabled": disabled}
            self._write(next_doc)
            self.doc = next_doc
            return self.get()


class Conflict(Exception):
    pass


class Library:
    def __init__(self, root):
        self.root = Path(root).resolve()
        self.lock = threading.RLock()
        self.until = 0
        self.items = {}

    def refresh(self):
        with self.lock:
            if time.monotonic() < self.until:
                return dict(self.items)
            found = {}
            if self.root.is_dir():
                for dirpath, dirs, files in os.walk(self.root, followlinks=False):
                    dirs[:] = sorted(d for d in dirs if not (Path(dirpath)/d).is_symlink() and not d.startswith("."))
                    for filename in sorted(files):
                        p = Path(dirpath) / filename
                        if p.suffix.lower() not in MEDIA_EXT or p.is_symlink() or not p.is_file():
                            continue
                        rel = p.relative_to(self.root)
                        key = hashlib.sha256(str(rel).encode()).hexdigest()[:24]
                        found[key] = p
                        if len(found) >= 10000:
                            break
                    if len(found) >= 10000:
                        break
            self.items = found
            self.until = time.monotonic() + 8
            return dict(found)

    def resolve(self, key):
        p = self.refresh().get(key)
        if p is None or not p.is_file() or p.is_symlink() or not p.resolve().is_relative_to(self.root):
            return None
        return p

    def category(self, p):
        rel = p.relative_to(self.root)
        return rel.parts[0] if len(rel.parts) > 1 else "电影"

    def poster(self, p):
        for candidate in (p.with_suffix(".jpg"), p.with_suffix(".png"), p.parent / "poster.jpg", p.parent / "poster.png"):
            if candidate.is_file() and not candidate.is_symlink() and candidate.resolve().is_relative_to(self.root):
                return candidate
        return None

    def vod(self, key, p, base, detail):
        cat = self.category(p)
        item = {"vod_id": key, "vod_name": p.stem, "type_name": cat, "type_id": cat,
                "vod_pic": f"{base}/poster/{key}" if self.poster(p) else "", "vod_remarks": p.suffix[1:].upper()}
        if detail:
            item.update(vod_content="NAS 本地媒体", vod_play_from="本地直连",
                        vod_play_url=f"播放${key}")
        return item

    def query(self, params, base):
        def first(key, default=""):
            return params.get(key, [default])[0]
        items = self.refresh()
        play = first("play")
        if play:
            p = self.resolve(play)
            if p is None:
                return {"code": 0, "msg": "本地文件已不存在", "url": ""}
            return {"parse": 0, "jx": 0, "flag": "本地直连",
                    "url": f"{base}/media/{play}/{quote(p.name, safe='')}"}
        cats = sorted({self.category(p) for p in items.values()})
        rows = sorted(items.items(), key=lambda pair: (self.category(pair[1]).casefold(), pair[1].name.casefold()))
        ids = first("ids")
        if ids:
            requested = set(ids.split(","))
            return {"list": [self.vod(k, p, base, True) for k,p in rows if k in requested]}
        keyword, category = first("wd").casefold(), first("t")
        if keyword:
            rows = [(k,p) for k,p in rows if keyword in p.stem.casefold()]
        if category:
            rows = [(k,p) for k,p in rows if category == self.category(p)]
        try:
            page = max(1, int(first("pg", "1")))
        except ValueError:
            page = 1
        page_size = 40
        start = (page-1)*page_size
        return {"class": [{"type_id": c, "type_name": c} for c in cats], "page": page,
                "pagecount": max(1, math.ceil(len(rows)/page_size)), "limit": page_size, "total": len(rows),
                "list": [self.vod(k,p,base,False) for k,p in rows[start:start+page_size]]}


def playback_config(state, base, recommendations=False):
    src = copy.deepcopy(state["config"])
    local = {"key": RESERVED_KEY, "name": "NAS 影视库", "type": 4, "api": f"{base}/vod", "searchable": 1, "quickSearch": 1, "filterable": 0}
    active = [s for s in src["sites"] if s["key"] not in state["disabled"]]
    if src.pop("archive_enabled", False):
        active.append({"key":archive_catalog.KEY,"name":"开放档案馆（公版标记）","type":4,
                       "api":f"{base}/archive","searchable":1,"quickSearch":1,"filterable":0})
    if src.pop("commons_enabled", False):
        active.append({"key":commons_catalog.KEY,"name":"开放经典电影","type":4,
                       "api":f"{base}/commons","searchable":1,"quickSearch":1,"filterable":0})
    result={**src,"sites":active+[local]}
    if recommendations:result["recommendations_url"]=f"{base}/recommendations"
    return result


class Server(ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, address, state, library, password, public_base="", tmdb_token=""):
        if not password or len(password) < 12 or password == "change-this-to-a-long-unique-password":
            raise ValueError("ADMIN_PASSWORD 必须至少 12 个字符")
        if public_base and (not http_url(public_base) or urlsplit(public_base).path not in ("", "/") or urlsplit(public_base).query):
            raise ValueError("TV_BASE_URL 必须是 HTTP(S) 服务根地址")
        self.state, self.library, self.password = state, library, password
        self.recommendations = Recommendations(tmdb_token)
        self.public_base = public_base.rstrip("/")
        super().__init__(address, Handler)


class Handler(BaseHTTPRequestHandler):
    server_version = "HomeTheater/1.0"
    sys_version = ""

    def log_message(self, format, *args):
        # Standard access logging includes secret token paths; omit.
        return

    def _send(self, content, status=200, content_type="application/json; charset=utf-8", headers=None):
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(content)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        if headers:
            for k,v in headers.items():
                self.send_header(k,v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(content)

    def json(self, obj, status=200):
        self._send(json.dumps(obj, ensure_ascii=False).encode(), status)

    def admin(self):
        expected = "Basic " + base64.b64encode(f"admin:{self.server.password}".encode()).decode()
        if not hmac.compare_digest(self.headers.get("Authorization","").encode(), expected.encode()):
            self._send(b"Authentication required", 401, "text/plain", {"WWW-Authenticate": 'Basic realm="Home Theater"'})
            return False
        return True

    def base(self):
        if self.server.public_base:
            return self.server.public_base
        host = self.headers.get("Host", "")
        if not re.fullmatch(r"(?:[A-Za-z0-9.-]+|\[[0-9a-fA-F:]+\])(?::[0-9]{1,5})?", host):
            raise ValueError("无效的 Host")
        return f"http://{host}"

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        path = urlsplit(self.path)
        if path.path == "/health":
            return self.json({"ok": True})
        if path.path in ("/", "/api/state"):
            if not self.admin():
                return
            if path.path == "/":
                return self._send(Path(__file__).with_name("index.html").read_bytes(), content_type="text/html; charset=utf-8",
                                  headers={"Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self' https:; img-src 'self'; frame-ancestors 'none'; base-uri 'none'"})
            doc = self.server.state.get()
            doc["config_url"] = f"{self.base()}/{doc['token']}/config.json"
            doc["allow_scripts"] = self.server.state.allow_scripts
            doc["local_count"] = len(self.server.library.refresh())
            doc["tmdb_configured"] = self.server.recommendations.enabled
            return self.json(doc)
        parts = path.path.strip("/").split("/")
        state = self.server.state.get()
        if len(parts) < 2 or not hmac.compare_digest(parts[0].encode(), state["token"].encode()):
            return self.json({"error":"Not found"}, 404)
        base = f"{self.base()}/{state['token']}"
        if parts[1:] == ["config.json"]:
            return self.json(playback_config(state, base, self.server.recommendations.enabled))
        if parts[1:] == ["commons"] and state["config"].get("commons_enabled", False):
            return self.json(commons_catalog.query(parse_qs(path.query)))
        if parts[1:] == ["recommendations"] and self.server.recommendations.enabled:
            kind = parse_qs(path.query).get("kind",["movie"])[0]
            if kind not in ("movie","tv"):return self.json({"error":"Invalid category"},400)
            try:return self.json(self.server.recommendations.get(kind))
            except Exception:return self.json({"error":"TMDB 目录暂不可用"},502)
        if parts[1:] == ["archive"] and state["config"].get("archive_enabled"):
            try:
                return self.json(archive_catalog.query(parse_qs(path.query)))
            except Exception:
                return self.json({"error":"开放档案馆网络或目录暂不可用"},502)
        if parts[1:] == ["vod"]:
            return self.json(self.server.library.query(parse_qs(path.query), base))
        if len(parts) >= 3 and parts[1] in ("media","poster"):
            item = self.server.library.resolve(parts[2])
            if item and parts[1] == "poster":
                item = self.server.library.poster(item)
            if item:
                return self.stream(item)
        return self.json({"error":"Not found"},404)

    def do_POST(self):
        if urlsplit(self.path).path != "/api/state":
            return self.json({"error":"Not found"},404)
        if not self.admin():
            return
        # Reject form POST and cross-origin browser writes; no permissive CORS.
        if self.headers.get("Content-Type","").split(";")[0].strip() != "application/json":
            return self.json({"error":"JSON required"},415)
        origin = self.headers.get("Origin")
        if origin:
            expected = {self.base(), "http://"+self.headers.get("Host",""), "https://"+self.headers.get("Host","")}
            if origin not in expected:
                return self.json({"error":"Cross-origin request refused"},403)
        try:
            size = int(self.headers.get("Content-Length","0"))
            if not 0 < size <= MAX_BODY:
                return self.json({"error":"配置过大或为空"},413)
            payload = json.loads(self.rfile.read(size))
            if not isinstance(payload,dict):
                raise ValueError("配置必须是对象")
            doc = self.server.state.save(payload)
            return self.json({"revision":doc["revision"]})
        except Conflict as e:
            return self.json({"error":str(e)},409)
        except (ValueError, TypeError, KeyError) as e:
            return self.json({"error":str(e)},400)

    def stream(self, item):
        try:
            f = item.open("rb")
        except OSError:
            return self.json({"error":"Not found"},404)
        with f:
            size = os.fstat(f.fileno()).st_size
            start, end = 0, size-1
            value = self.headers.get("Range")
            if value:
                m = re.fullmatch(r"bytes=(\d*)-(\d*)", value)
                if not m or not any(m.groups()) or size == 0:
                    return self._send(b"",416,headers={"Content-Range":f"bytes */{size}"})
                try:
                    a,b = m.groups()
                    if a:
                        start = int(a); end = min(end,int(b)) if b else end
                    else:
                        start = max(0,size-int(b))
                    if not 0 <= start <= end:
                        raise ValueError
                except ValueError:
                    return self._send(b"",416,headers={"Content-Range":f"bytes */{size}"})
            self.send_response(206 if value else 200)
            self.send_header("Accept-Ranges","bytes")
            self.send_header("Content-Type",mimetypes.guess_type(item.name)[0] or "application/octet-stream")
            self.send_header("Content-Length",str(end-start+1))
            self.send_header("Cache-Control","private, no-store")
            if value:
                self.send_header("Content-Range",f"bytes {start}-{end}/{size}")
            self.end_headers()
            if self.command == "HEAD":
                return
            f.seek(start)
            remaining = end-start+1
            try:
                while remaining:
                    data=f.read(min(1024*1024,remaining))
                    if not data:
                        break
                    self.wfile.write(data); remaining -= len(data)
            except (BrokenPipeError, ConnectionResetError):
                pass


def main():
    state = State(os.environ.get("DATA_DIR", "/data"), os.environ.get("ALLOW_SCRIPT_SOURCES") == "1")
    library = Library(os.environ.get("MEDIA_DIR", "/media"))
    server = Server((os.environ.get("BIND_HOST", "0.0.0.0"), int(os.environ.get("PORT", "8080"))), state, library, os.environ.get("ADMIN_PASSWORD",""), os.environ.get("TV_BASE_URL",""), os.environ.get("TMDB_READ_TOKEN",""))
    print(f"Home Theater source manager listening on {server.server_port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
