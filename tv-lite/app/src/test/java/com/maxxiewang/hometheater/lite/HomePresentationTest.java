package com.maxxiewang.hometheater.lite;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class HomePresentationTest{
    private Works.Work work(String id,String title,String category,String date,int type,int rank,boolean art)throws Exception{
        return new Works.Work(new CatalogClient.Film(new CatalogClient.Site(type==9?"tmdb-tv":"mock","Test","https://example.test/vod",type,true),
            new JSONObject().put("vod_id",id).put("vod_name",title).put("type_name",category).put("vod_time",date).put("vod_rank",rank)
            .put("vod_year","2026").put("vod_pic",art?"https://example.test/poster.jpg":"").put("vod_score",2.0)));
    }
    @Test public void deterministicFeaturedNeverPromotesShortDramaOrUnknown()throws Exception{
        Works.Work a=work("a","远山","国产剧","2026-12-18",1,0,true),b=work("b","海岸","电影","2026-12-20",1,0,true);
        Works.Work c=work("c","短剧","短剧","2026-12-26",1,0,true),d=work("d","未知","其他","2026-12-26",1,0,true);
        List<Works.Work> all=Arrays.asList(a,b,c,d);assertEquals(b,HomePresentation.featured(all));Collections.reverse(all);assertEquals(b,HomePresentation.featured(all));
        assertEquals("short",TvShelves.key(c.primary(),""));assertEquals("最近更新",HomePresentation.label(b));
        assertFalse(HomePresentation.meta(b).contains("源评分"));assertFalse(HomePresentation.cardMeta(b).contains("来源"));
    }
    @Test public void metadataRespectsProviderRankNotSourceCount()throws Exception{
        Works.Work one=work("a","第一","剧集","",9,1,true),two=work("b","第二","剧集","",9,2,true),local=work("c","实况","国产剧","2026-12-26",1,0,true);
        assertEquals(one,HomePresentation.featured(Arrays.asList(two,local,one)));
        assertTrue(HomePresentation.meta(one).contains("TMDB 2.0"));
    }
    @Test public void missingImageDoesNotProduceFakeHero()throws Exception{
        assertNull(HomePresentation.featured(Collections.singletonList(work("a","无图","电影","2026-12-26",1,0,false))));
    }
}
