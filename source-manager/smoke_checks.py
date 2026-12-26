"""Integration checks for admin, config, TV catalog, playback and range requests."""
import base64
import json
import tempfile
import threading
import unittest
from unittest.mock import patch
import archive_catalog
import urllib.error
import urllib.request
from pathlib import Path
from server import Library, Server, State, playback_config, validate

PASSWORD = "local-smoke-password"
AUTH = "Basic " + base64.b64encode(f"admin:{PASSWORD}".encode()).decode()


class Integration(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.media = self.root / "media"
        (self.media / "电影").mkdir(parents=True)
        self.sample = bytes(range(32))
        (self.media/"电影"/"样片.mp4").write_bytes(self.sample)
        (self.media/"电影"/"样片.jpg").write_bytes(b"poster")
        (self.root/"outside.mp4").write_bytes(b"secret")
        (self.media/"outside.mp4").symlink_to(self.root/"outside.mp4")
        self.state = State(self.root/"data")
        self.library = Library(self.media)
        self.server = Server(("127.0.0.1",0),self.state,self.library,PASSWORD)
        self.base = f"http://127.0.0.1:{self.server.server_port}"
        self.thread = threading.Thread(target=self.server.serve_forever,daemon=True)
        self.thread.start()
        self.token = self.state.get()["token"]
        self.tv = "/"+self.token

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
        self.tmp.cleanup()

    def request(self,path,auth=False,body=None,headers=None,method=None):
        h = dict(headers or {})
        if auth:
            h["Authorization"]=AUTH
        if body is not None:
            h.setdefault("Content-Type","application/json")
            body=json.dumps(body).encode()
        req=urllib.request.Request(self.base+path,data=body,headers=h,method=method)
        try:
            r=urllib.request.urlopen(req,timeout=3)
        except urllib.error.HTTPError as e:
            r=e
        with r:
            return r.status,r.headers,r.read()

    def get_json(self,path,auth=False):
        status,_,raw=self.request(path,auth)
        self.assertEqual(status,200)
        return json.loads(raw)

    def test_auth_and_access(self):
        self.assertEqual(self.request("/")[0],401)
        self.assertEqual(self.request("/api/state")[0],401)
        self.assertEqual(self.request("/bad/config.json")[0],404)
        self.assertEqual(self.request("/health")[0],200)
        self.assertEqual(self.request("/",True)[0],200)
        state=self.get_json("/api/state",True)
        self.assertEqual(state["local_count"],1)
        self.assertEqual(state["config_url"],self.base+self.tv+"/config.json")
        self.assertEqual(self.get_json(self.tv+"/config.json")["sites"][0]["type"],4)

    def test_import_order_disable_persist_conflict_and_csrf(self):
        config={"sites":[{"key":"a","name":"授权甲","type":1,"api":"https://example.com/catalog"},{"key":"b","name":"授权乙","type":4,"api":"https://example.org/catalog"}],"notice":"ad"}
        body={"revision":0,"config":config,"disabled":["a"]}
        self.assertEqual(self.request("/api/state",False,body)[0],401)
        self.assertEqual(self.request("/api/state",True,body,{"Origin":"https://other.example"})[0],403)
        self.assertEqual(self.request("/api/state",True,body,{"Origin":self.base})[0],200)
        config_tv=self.get_json(self.tv+"/config.json")
        self.assertEqual([x["key"] for x in config_tv["sites"]],["b","home-library"])
        self.assertNotIn("notice",config_tv)
        self.assertEqual(self.request("/api/state",True,body)[0],409)
        body.update(revision=1,disabled=[])
        body["config"]["sites"].reverse()
        self.assertEqual(self.request("/api/state",True,body)[0],200)
        self.assertEqual([x["key"] for x in self.get_json(self.tv+"/config.json")["sites"]],["b","a","home-library"])
        saved=State(self.root/"data").get()
        self.assertEqual(saved["revision"],2)
        self.assertEqual(saved["token"],self.token)

    def test_catalog_search_detail_play_posters_and_ranges(self):
        home=self.get_json(self.tv+"/vod?filter=true")
        self.assertEqual(home["total"],1)
        self.assertEqual(home["class"],[{"type_id":"电影","type_name":"电影"}])
        vod=home["list"][0]
        key=vod["vod_id"]
        self.assertEqual(self.get_json(self.tv+"/vod?wd=%E6%A0%B7%E7%89%87")["list"][0]["vod_id"],key)
        self.assertEqual(self.get_json(self.tv+"/vod?wd=missing")["total"],0)
        detail=self.get_json(self.tv+"/vod?ac=detail&ids="+key)["list"][0]
        self.assertEqual(detail["vod_play_url"],"播放$"+key)
        play=self.get_json(self.tv+"/vod?play="+key)
        self.assertEqual(play["parse"],0)
        self.assertEqual(play["jx"],0)
        media=play["url"].removeprefix(self.base)
        self.assertTrue(media.endswith(".mp4"))
        self.assertEqual(self.request(media)[2],self.sample)
        code,h,data=self.request(media,headers={"Range":"bytes=4-9"})
        self.assertEqual((code,data),(206,self.sample[4:10]))
        self.assertEqual(h["Content-Range"],"bytes 4-9/32")
        self.assertEqual(self.request(media,headers={"Range":"bytes=-4"})[2],self.sample[-4:])
        self.assertEqual(self.request(media,headers={"Range":"bytes=32-"})[0],416)
        code,h,data=self.request(media,method="HEAD")
        self.assertEqual((code,h["Content-Length"],data),(200,"32",b""))
        self.assertEqual(self.request(vod["vod_pic"].removeprefix(self.base))[2],b"poster")
        self.assertEqual(self.request(self.tv+"/media/unknown/../outside.mp4")[0],404)

    def test_opt_in_archive_and_rights_checks(self):
        self.assertEqual(self.request(self.tv+"/archive")[0],404)
        fixture={"metadata":{"mediatype":"movies","collection":["silent_films"],"licenseurl":"https://creativecommons.org/publicdomain/mark/1.0/","title":"测试影片"},"files":[{"name":"sample.mp4"},{"name":"private.mp4","private":"true"},{"name":"../secret.mp4"}]}
        self.assertEqual(self.request("/api/state",True,{"revision":0,"config":{"sites":[],"archive_enabled":True}})[0],200)
        self.assertEqual([x["key"] for x in self.get_json(self.tv+"/config.json")["sites"]],["public-archive","home-library"])
        def response(path):
            if path.startswith("/advancedsearch.php?"):
                self.assertIn("licenseurl",path)
                return {"response":{"numFound":1,"docs":[{"identifier":"testmovie","title":"测试影片"}]}}
            return fixture
        with patch.object(archive_catalog,"get",side_effect=response):
            self.assertEqual(self.get_json(self.tv+"/archive?wd=film")["total"],1)
            self.assertEqual(self.get_json(self.tv+"/archive?ids=testmovie")["list"][0]["vod_play_url"],"版本1$testmovie|sample.mp4")
            self.assertEqual(self.get_json(self.tv+"/archive?play=testmovie%7Csample.mp4")["url"],"https://archive.org/download/testmovie/sample.mp4")
            self.assertEqual(self.get_json(self.tv+"/archive?play=testmovie%7Cprivate.mp4")["url"],"")
            fixture["metadata"]["licenseurl"]="https://example.com/restricted"
            self.assertEqual(self.get_json(self.tv+"/archive?ids=testmovie"),{"list":[]})
            self.assertEqual(self.get_json(self.tv+"/archive?play=testmovie%7Csample.mp4")["url"],"")
        self.assertEqual(State(self.root/"data").get()["config"]["archive_enabled"],True)

    def test_commons_catalog_search_and_links(self):
        self.assertEqual(self.request(self.tv+"/commons")[0],404)
        self.assertEqual(self.request("/api/state",True,{"revision":0,"config":{"sites":[],"commons_enabled":True}})[0],200)
        config=self.get_json(self.tv+"/config.json")
        self.assertIn("commons-classics",[s["key"] for s in config["sites"]])
        listing=self.get_json(self.tv+"/commons?wd=%E5%B0%8F%E7%8C%AB")
        self.assertEqual(listing["total"],1)
        key=listing["list"][0]["vod_id"]
        detail=self.get_json(self.tv+"/commons?ids="+key)["list"][0]
        self.assertIn("commons.wikimedia.org",detail["vod_content"])
        play=self.get_json(self.tv+"/commons?play="+key)
        self.assertTrue(play["url"].startswith("https://upload.wikimedia.org/"))
        self.assertEqual(self.request("/api/state",True,{"revision":1,"config":{"sites":[],"commons_enabled":False}})[0],200)
        self.assertEqual(self.request(self.tv+"/commons")[0],404)
    def test_tmdb_metadata_only_and_no_key_disclosure(self):
        self.assertEqual(self.request(self.tv+"/recommendations")[0],404)
        self.server.recommendations.token="never-disclose-test"
        config=self.get_json(self.tv+"/config.json")
        self.assertIn("recommendations_url",config)
        self.assertNotIn("never-disclose-test",json.dumps(config))
        self.assertNotIn("never-disclose-test",json.dumps(self.get_json("/api/state",True)))
        with patch.object(self.server.recommendations,"fetch",return_value={"results":[{"id":1,"title":"榜单片名","poster_path":"/abc.jpg","release_date":"2026-01-01","adult":False},{"id":2,"title":"不适合","adult":True}]}):
            r=self.get_json(self.tv+"/recommendations?kind=movie")
            self.assertEqual(len(r["list"]),1)
            self.assertTrue(r["list"][0]["metadata_only"])
            self.assertNotIn("vod_play_url",r["list"][0])
            self.assertIn("TMDB",r["attribution"])
        self.assertEqual(self.request(self.tv+"/recommendations?kind=person")[0],400)

    def test_reject_invalid_and_script_defaults(self):
        configs=[{"sites":[{"key":"home-library","type":1,"name":"fake","api":"https://example.com"}]},
                 {"sites":[{"key":"x","type":3,"name":"script","api":"https://example.com/a.js"}]},
                 {"sites":[{"key":"x","type":1,"name":"bad","api":"file:///etc/passwd"}]},
                 {"sites":[],"spider":"https://example.com/a.jar"},
                 {"sites":[],"lives":"invalid"}]
        for conf in configs:
            self.assertEqual(self.request("/api/state",True,{"revision":0,"config":conf})[0],400)
        self.assertEqual(self.state.get()["revision"],0)
        self.assertEqual(validate({"sites":[{"key":"x","name":"trusted","type":3,"api":"csp_Example"}]},True)["sites"][0]["type"],3)

if __name__=="__main__":
    unittest.main(verbosity=2)
