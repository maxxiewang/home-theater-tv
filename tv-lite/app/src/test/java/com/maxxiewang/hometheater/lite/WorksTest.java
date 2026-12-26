package com.maxxiewang.hometheater.lite;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class WorksTest {
    CatalogClient.Film film(String site,String id,String name,String year,String category)throws Exception{
        return new CatalogClient.Film(new CatalogClient.Site(site,site,"https://example.test/"+site,1,true),
             new JSONObject().put("vod_id",id).put("vod_name",name).put("vod_year",year).put("type_name",category));
    }
    @Test public void mergeSameTitleYearAndTypeNotRemakeOrSeason()throws Exception{
        CatalogClient.Film a=film("a","1","现在就出发 第四季","2026","大陆综艺");
        CatalogClient.Film b=film("b","99","现在就出发：第四季","2026","综艺");
        CatalogClient.Film remake=film("c","1","现在就出发 第四季","2024","综艺");
        CatalogClient.Film other=film("d","1","现在就出发 第三季","2026","综艺");
        List<Works.Work> grouped=Works.merge(Arrays.asList(a,b,remake,other,a));
        assertEquals(3,grouped.size());assertEquals(2,grouped.get(0).sources());assertEquals(2,grouped.get(0).films.size());
    }
    @Test public void separatesDifferentMediaAndUnknownYear()throws Exception{
        assertEquals(3,Works.merge(Arrays.asList(film("a","1","同名","2026","电影"),film("b","1","同名","2026","国产剧"),film("c","1","同名","","电影"))).size());
    }
    @Test public void fallbackSameEpisodeOnlyAndDeduplicated()throws Exception{
        CatalogClient.Film a=film("a","1","剧集A","2026","国产剧"),b=film("b","2","剧集A","2026","国产剧");
        Works.Choice first=new Works.Choice(a,new CatalogClient.Episode("第02集","https://example.test/a","A"));
        Works.Choice same=new Works.Choice(b,new CatalogClient.Episode("2集","https://example.test/b","B"));
        Works.Choice wrong=new Works.Choice(b,new CatalogClient.Episode("第3集","https://example.test/c","B"));
        List<Works.Choice> plan=Works.fallback(first,Arrays.asList(first,same,wrong,same));
        assertEquals(2,plan.size());assertEquals("B",plan.get(1).ep.flag);
        assertEquals(2,Works.deserializePlan(Works.serializePlan(plan)).size());
        assertFalse(Works.sameEpisode(new CatalogClient.Episode("第20261226期上","x","A"),new CatalogClient.Episode("第20261226期下","y","B")));
    }
    @Test public void serializesOnlyWorkSummary()throws Exception{
        Works.Work w=new Works.Work(film("a","1","电影","2026","电影"));
        w.add(film("b","2","电影","2026","电影"));
        Works.Work unpack=Works.readWork(Works.packageWork(w).toString());
        assertEquals(2,unpack.sources());assertEquals(w.key,unpack.key);
    }
}
