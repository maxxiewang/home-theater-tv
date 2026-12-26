package com.maxxiewang.hometheater.lite;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class TvShelvesTest {
    private CatalogClient.Film film(String title,String category,String id,int type,String site) throws Exception{
        return new CatalogClient.Film(new CatalogClient.Site(site,site,"https://example.test/vod",type,true),
            new JSONObject().put("vod_id",id).put("vod_name",title).put("type_name",category).put("vod_year","2026"));
    }
    @Test public void contentClassifiesByWorkNotProvider()throws Exception{
        assertEquals("movie",TvShelves.key(film("Test","动作片","1",1,"a"),""));
        assertEquals("series",TvShelves.key(film("Test","国产剧","2",1,"a"),""));
        assertEquals("variety",TvShelves.key(film("Test","大陆综艺","3",1,"b"),""));
        assertEquals("anime",TvShelves.key(film("Test","国产动漫","4",1,"c"),""));
        assertEquals("other",TvShelves.key(film("Test","","5",1,"d"),""));
        assertEquals("",TvShelves.key(film("Test","成人","6",1,"a"),""));
        assertEquals("continue",TvShelves.key(film("Test","动作片","7",1,"a"),"history:"));
    }
    @Test public void trendingDoesNotCollideAcrossMediaAndOrderIsStable()throws Exception{
        CatalogClient.Film m=film("M","电影","1",9,"tmdb-movie"),t=film("T","剧集","1",9,"tmdb-tv"),v=film("V","综艺","1",9,"tmdb-variety");
        assertEquals("trend-movie",TvShelves.key(m,""));assertEquals("trend-series",TvShelves.key(t,""));assertEquals("trend-variety",TvShelves.key(v,""));
        assertNotEquals(Works.key(m),Works.key(t));assertNotEquals(Works.key(t),Works.key(v));
        assertTrue(TvShelves.order("continue")<TvShelves.order("movie"));assertTrue(TvShelves.order("movie")<TvShelves.order("variety"));
    }
    @Test public void sameWorkDeduplicatesAcrossSources()throws Exception{
        CatalogClient.Film a=film("测试影片","动作片","1",1,"a"),b=film("测试影片","电影","2",1,"b");
        List<Works.Work> merged=Works.merge(Arrays.asList(a,b));
        // Both are classified into movie; a work still retains source alternatives.
        assertEquals(1,merged.size());assertEquals(2,merged.get(0).sources());
    }
}
