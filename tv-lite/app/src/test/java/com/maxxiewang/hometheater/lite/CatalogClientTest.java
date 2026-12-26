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
    @Test public void parsesMacCmsXmlAndDirectEpisode() throws Exception {
        CatalogClient.Site s=new CatalogClient.Site("x","X","https://example.test/api",0,true);
        String xml="<rss><class><ty id='1'>电影</ty></class><list page='1' pagecount='3'><video><id>9</id><name>测试影片</name><pic>/poster.png</pic><dl><dd flag='A'><![CDATA[播放$https://example.test/movie.m3u8]]></dd></dl></video></list></rss>";
        CatalogClient.Page p=CatalogClient.parsePage(s,CatalogClient.parseResponse(xml),1);
        assertEquals(3,p.pageCount);assertEquals("电影",p.categories.get(0).name);
        assertEquals("测试影片",p.films.get(0).title);
        assertEquals("https://example.test/movie.m3u8",CatalogClient.playable(s,CatalogClient.episodes(p.films.get(0)).get(0)));
    }
    @Test public void rejectsExternalEntityXml() throws Exception {
        try{CatalogClient.parseResponse("<!DOCTYPE rss [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><rss><list>&x;</list></rss>");fail();}
        catch(java.io.IOException expected){assertTrue(expected.getMessage().contains("DTD"));}
    }
    @Test public void metadataOnlyCannotPlay() throws Exception {
        CatalogClient.Site metadata=new CatalogClient.Site("tmdb-movie","TMDB","https://example.test/recommendations",9,false);
        CatalogClient.Film f=new CatalogClient.Film(metadata,new JSONObject("{\"vod_id\":\"movie:1\",\"vod_name\":\"热榜\",\"original_title\":\"Film\"}"));
        assertEquals("Film",f.originalTitle);
        try{CatalogClient.detail(f);fail();}catch(java.io.IOException expected){}
        try{CatalogClient.playable(metadata,new CatalogClient.Episode("播放","https://example.test/video.mp4",""));fail();}catch(java.io.IOException expected){}
    }
    @Test public void configSupportsOptionalMetadataEndpoint() throws Exception {
        CatalogClient.Config cfg=CatalogClient.parseConfig(new JSONObject("{\"sites\":[{\"key\":\"a\",\"type\":4,\"api\":\"https://example.test/vod\"}],\"recommendations_url\":\"https://example.test/recommendations\"}"));
        assertEquals("https://example.test/recommendations",cfg.recommendations);
    }
    @Test public void prefersMainlandVarietyLeafCategory(){
        List<CatalogClient.Category> input=java.util.Arrays.asList(
          new CatalogClient.Category("1","综艺"),new CatalogClient.Category("2","港台综艺"),new CatalogClient.Category("3","大陆综艺"),new CatalogClient.Category("4","成人综艺"));
        List<CatalogClient.Category> result=CatalogClient.genreCategories(input,"综艺");
        assertEquals(3,result.size());assertEquals("3",result.get(0).id);assertEquals("1",result.get(1).id);
    }
    @Test public void latestUpdateSortDoesNotInventDates() throws Exception {
        CatalogClient.Site site=new CatalogClient.Site("a","A","https://example.test/vod",1,true);
        CatalogClient.Page page=CatalogClient.parsePage(site,new JSONObject("{\"list\":[{\"vod_id\":\"1\",\"vod_time\":\"2026-12-24 11:00:00\"},{\"vod_id\":\"2\",\"vod_time\":\"2026-12-26 14:00:00\"},{\"vod_id\":\"3\"}]}"),1);
        assertEquals("2",CatalogClient.newest(page).films.get(0).id);
        assertEquals("3",CatalogClient.newest(page).films.get(2).id);
    }
}
