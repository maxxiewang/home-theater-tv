package com.maxxiewang.hometheater.lite;

import org.json.JSONObject;
import org.junit.Test;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class CatalogClientTest {
    @Test public void filterUnsupportedAndPreserveOrder() throws Exception {
        CatalogClient.Config cfg=CatalogClient.parseConfig(new JSONObject("{\"sites\":[{\"key\":\"a\",\"name\":\"影院\",\"type\":4,\"api\":\"http://192.168.1.120:3083/token/vod\"},{\"key\":\"b\",\"type\":3,\"api\":\"csp_Script\"},{\"key\":\"c\",\"type\":1,\"api\":\"https://example.com/vod\"}]}"));
        assertEquals(2,cfg.sites.size());assertEquals(1,cfg.skipped);assertEquals("a",cfg.sites.get(0).key);
    }
    @Test public void parsesCategoriesAndMultipleEpisodes() throws Exception {
        CatalogClient.Site site=new CatalogClient.Site("a","A","http://example.test/vod",4,true);
        CatalogClient.Page page=CatalogClient.parsePage(site,new JSONObject("{\"class\":[{\"type_id\":\"1\",\"type_name\":\"电影\"}],\"list\":[{\"vod_id\":\"x\",\"vod_name\":\"测试\",\"vod_pic\":\"/poster.jpg\",\"vod_play_from\":\"线路一$$$线路二\",\"vod_play_url\":\"第一集$a#第二集$b$$$播放$c\"}],\"pagecount\":3}"),1);
        assertEquals(3,page.pageCount);assertEquals("电影",page.categories.get(0).name);
        CatalogClient.Film film=page.films.get(0);
        assertEquals("http://example.test/poster.jpg",film.pic);
        List<CatalogClient.Episode> episodes=CatalogClient.episodes(film);
        assertEquals(3,episodes.size());assertEquals("线路二",episodes.get(2).flag);assertEquals("c",episodes.get(2).id);
    }
    @Test public void buildsEncodedQueryRejectsLocalFile() throws Exception {
        Map<String,String> args=new LinkedHashMap<>();args.put("wd","测试 电影");args.put("pg","2");
        assertEquals("http://example.test/vod?key=a&wd=%E6%B5%8B%E8%AF%95+%E7%94%B5%E5%BD%B1&pg=2",CatalogClient.makeUrl("http://example.test/vod?key=a",args));
        assertFalse(CatalogClient.http("file:///etc/passwd"));assertFalse(CatalogClient.http("http://user:password@example.com/"));assertTrue(CatalogClient.http("http://192.168.1.120:3083/"));
    }
}
