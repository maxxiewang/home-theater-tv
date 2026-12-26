package com.maxxiewang.hometheater.lite;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SearchCoverageTest{
    CatalogClient.Site site(String key){return new CatalogClient.Site(key,key,"https://example.test/catalog",1,true);}
    CatalogClient.Page page(CatalogClient.Site s,int number,int count,String... ids)throws Exception{
        org.json.JSONArray list=new org.json.JSONArray();
        for(String id:ids)list.put(new JSONObject().put("vod_id",id).put("vod_name","测试"+id));
        return CatalogClient.parsePage(s,new JSONObject().put("pagecount",count).put("list",list),number);
    }
    @Test public void fetchesUpToThreePagesAndStopsRepeatedPages()throws Exception{
        CatalogClient.Site s=site("a");SearchCoverage c=new SearchCoverage();
        assertEquals(2,c.accept(s,1,page(s,1,9,"1","2")).nextPage);
        SearchCoverage.Batch b=c.accept(s,2,page(s,2,9,"2","3"));assertEquals(1,b.films.size());assertEquals(3,b.nextPage);
        assertEquals(0,c.accept(s,3,page(s,3,9,"4")).nextPage);
        assertTrue(c.status(1,true).contains("4 条 · 1/1 源响应 · 3 页"));
        SearchCoverage d=new SearchCoverage();d.accept(s,1,page(s,1,9,"1"));
        assertEquals(0,d.accept(s,2,page(s,2,9,"1")).nextPage);
    }
    @Test public void stopsOnNoMorePagesAndKeepsFirstPageOnLaterFailure()throws Exception{
        CatalogClient.Site s=site("a");SearchCoverage c=new SearchCoverage();
        assertEquals(0,c.accept(s,1,page(s,1,1,"1")).nextPage);
        CatalogClient.Site s2=site("b");assertEquals(2,c.accept(s2,1,page(s2,1,2,"1")).nextPage);c.failed(s2,2);
        assertTrue(c.status(2,true).contains("2/2 源响应"));assertTrue(c.status(2,true).contains("1 后续页失败"));
    }
    @Test public void capsPerPageAndTotalAcrossSources()throws Exception{
        SearchCoverage c=new SearchCoverage();
        for(int j=0;j<8;j++){
            String[] ids=new String[50];for(int i=0;i<50;i++)ids[i]=Integer.toString(i);
            CatalogClient.Site s=site("s"+j);SearchCoverage.Batch b=c.accept(s,1,page(s,1,4,ids));
            assertTrue(b.films.size()<=40);if(j==7){assertEquals(20,b.films.size());assertEquals(0,b.nextPage);}
        }
        assertTrue(c.status(8,true).contains("300 条"));assertTrue(c.status(8,true).contains("已达结果上限"));
    }
}
