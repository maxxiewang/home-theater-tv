package com.maxxiewang.hometheater.lite;
import org.json.*;
import org.junit.Test;
import java.util.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import static org.junit.Assert.*;
public class ExperienceTest {
    @Test public void acceptsMacCmsApiSiteAndOnlySafeHeaders() throws Exception{
        JSONObject cfg=new JSONObject("{\"api_site\":{\"demo\":{\"api\":\"https://example.test/vod\",\"name\":\"测试\",\"header\":{\"User-Agent\":\"Test\",\"Cookie\":\"secret\",\"Authorization\":\"Bearer secret\",\"Origin\":\"bad\\r\\nX: data\"}}}}");
        CatalogClient.Config c=CatalogClient.parseConfig(cfg);assertEquals(1,c.sites.size());assertEquals("Test",c.sites.get(0).headers.get("User-Agent"));assertEquals(1,c.sites.get(0).headers.size());
        assertEquals("https://example.test/ok.m3u8",CatalogClient.directUrl(new JSONArray("[{\"n\":\"HD\",\"v\":\"https://example.test/ok.m3u8\"}]")));
        assertEquals("",CatalogClient.directUrl("file:///etc/passwd"));
    }
    @Test public void tmdbMetadataRatingDoesNotClaimPlayback()throws Exception{
        JSONObject data=new JSONObject("{\"results\":[{\"id\":2,\"title\":\"热播测试\",\"original_title\":\"Test\",\"release_date\":\"2026-01-01\",\"vote_average\":8.3,\"vote_count\":100,\"poster_path\":\"/sample.jpg\"}]}");
        CatalogClient.Trending r=TmdbClient.parse("movie",data);CatalogClient.Film f=r.films.get(0);
        assertEquals(9,f.site.type);assertEquals("2026",f.year);assertEquals(8.3,f.rating,0.01);assertTrue(f.playUrl.isEmpty());
        try{CatalogClient.playable(f.site,new CatalogClient.Episode("x","https://example.test","x"));fail();}catch(IOException expected){}
    }
    @Test public void episodeQueueOrdersNumericLotsAndDoesNotMixEpisodes()throws Exception{
        CatalogClient.Site s=new CatalogClient.Site("a","a","https://example.test/vod",1,true);
        CatalogClient.Film f=new CatalogClient.Film(s,new JSONObject().put("vod_id","1").put("vod_name","剧集").put("vod_year","2026"));
        Works.Choice e3=new Works.Choice(f,new CatalogClient.Episode("第3集","https://example.test/3","line"));
        Works.Choice e2=new Works.Choice(f,new CatalogClient.Episode("第2集","https://example.test/2","line"));
        Works.Choice e1=new Works.Choice(f,new CatalogClient.Episode("第1集","https://example.test/1","line"));
        List<Works.Choice> reversed=Arrays.asList(e3,e2,e1);JSONArray queue=Works.episodeQueue(e1,reversed,reversed);
        assertEquals(3,queue.length());assertEquals("第2集",Works.deserializePlan(queue.getJSONArray(1).toString()).get(0).ep.name);
        assertEquals("第3集",Works.deserializePlan(queue.getJSONArray(2).toString()).get(0).ep.name);
    }
    @Test public void oneUseLanPairAndQrRoundtrip()throws Exception{
        CountDownLatch called=new CountDownLatch(1);String[] received={null,null};
        try(PairServer server=new PairServer(InetAddress.getByName("127.0.0.1"),(t,p)->{received[0]=t;received[1]=p;called.countDown();},10000)){
            String u=server.address();
            BitMatrix m=new QRCodeWriter().encode(u,BarcodeFormat.QR_CODE,320,320);
            int[] pixels=new int[320*320];for(int y=0;y<320;y++)for(int x=0;x<320;x++)pixels[y*320+x]=m.get(x,y)?0xff000000:0xffffffff;
            Result decoded=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(320,320,pixels))));
            assertEquals(u,decoded.getText());
            HttpURLConnection wrong=(HttpURLConnection)new URL(u+"wrong").openConnection();assertEquals(404,wrong.getResponseCode());wrong.disconnect();
            HttpURLConnection valid=(HttpURLConnection)new URL(u).openConnection();assertEquals(200,valid.getResponseCode());valid.disconnect();
            HttpURLConnection post=(HttpURLConnection)new URL(u).openConnection();post.setRequestMethod("POST");post.setDoOutput(true);post.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            try(OutputStream out=post.getOutputStream()){out.write("type=url&payload=https%3A%2F%2Fexample.test%2Fconfig.json".getBytes(StandardCharsets.UTF_8));}
            assertEquals(200,post.getResponseCode());post.disconnect();assertTrue(called.await(2,TimeUnit.SECONDS));assertEquals("url",received[0]);assertEquals("https://example.test/config.json",received[1]);
        }
    }

    @Test public void tvSeekClampsAndAccelerates(){
        assertEquals(10000,TvSeek.step(0));assertEquals(30000,TvSeek.step(5));assertEquals(60000,TvSeek.step(12));
        assertEquals(0,TvSeek.shift(5000,-10000,60000));assertEquals(60000,TvSeek.shift(55000,10000,60000));
        assertEquals(500,TvSeek.toProgress(3600000L,7200000L));assertEquals(3600000L,TvSeek.fromProgress(500,7200000L));
        assertEquals("--:--",TvSeek.time(-1));assertEquals("1:01:01",TvSeek.time(3661000));
    }
    @Test public void phoneSearchIsOneUseAndCannotChangeConfig()throws Exception{
        CountDownLatch got=new CountDownLatch(1);String[] received={null,null};
        try(PairServer server=new PairServer(InetAddress.getByName("127.0.0.1"),(kind,payload)->{received[0]=kind;received[1]=payload;got.countDown();},10000,true)){
            String u=server.address();
            HttpURLConnection wrong=(HttpURLConnection)new URL(u).openConnection();wrong.setRequestMethod("POST");wrong.setDoOutput(true);wrong.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            try(OutputStream out=wrong.getOutputStream()){out.write("type=url&payload=https%3A%2F%2Fexample.test".getBytes(StandardCharsets.UTF_8));}
            assertEquals(400,wrong.getResponseCode());wrong.disconnect();assertNull(received[0]);
            HttpURLConnection post=(HttpURLConnection)new URL(u).openConnection();post.setRequestMethod("POST");post.setDoOutput(true);post.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            try(OutputStream out=post.getOutputStream()){out.write(("type=search&payload="+URLEncoder.encode("测试影片","UTF-8")).getBytes(StandardCharsets.UTF_8));}
            assertEquals(200,post.getResponseCode());post.disconnect();assertTrue(got.await(2,TimeUnit.SECONDS));assertEquals("search",received[0]);assertEquals("测试影片",received[1]);
        }
    }
}
