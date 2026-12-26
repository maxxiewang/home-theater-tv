package com.maxxiewang.hometheater.lite;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bounded multi-source paging. Repeated pages and unsupported pagination stop automatically. */
final class SearchCoverage {
    static final int MAX_PAGES=3, MAX_PER_PAGE=40, MAX_RESULTS=300;
    private final Map<String,Set<String>> seen=new HashMap<>();
    private final Set<String> initialOk=new HashSet<>(), initialFailed=new HashSet<>();
    private final Set<String> pending=new HashSet<>();
    private int total,pages,failedPages;
    static final class Batch {
        final List<CatalogClient.Film> films;final int nextPage;
        Batch(List<CatalogClient.Film> films,int nextPage){this.films=films;this.nextPage=nextPage;}
    }
    Batch accept(CatalogClient.Site site,int requested,CatalogClient.Page response) {
        pending.remove(site.key);
        if(requested==1)initialOk.add(site.key);
        pages++;
        Set<String> ids=seen.computeIfAbsent(site.key,k->new HashSet<>());
        List<CatalogClient.Film> included=new ArrayList<>();
        boolean fresh=false;
        for(CatalogClient.Film film:response.films){
            if(!site.key.equals(film.site.key)||film.id.isEmpty()||!ids.add(film.id))continue;
            fresh=true;
            if(included.size()<MAX_PER_PAGE&&total<MAX_RESULTS){included.add(film);total++;}
        }
        int next=0;
        if(fresh&&total<MAX_RESULTS&&requested<MAX_PAGES&&requested<response.pageCount){next=requested+1;pending.add(site.key);}
        return new Batch(included,next);
    }
    void failed(CatalogClient.Site site,int requested){
        pending.remove(site.key);
        if(requested==1)initialFailed.add(site.key);
        else failedPages++;
    }
    String status(int sources,boolean done){
        int waiting=Math.max(0,sources-initialOk.size()-initialFailed.size());
        return total+" 条 · "+initialOk.size()+"/"+sources+" 源响应 · "+pages+" 页"
            +(initialFailed.isEmpty()?"":" · "+initialFailed.size()+" 源失败")
            +(failedPages==0?"":" · "+failedPages+" 后续页失败")
            +(done&&waiting>0?" · "+waiting+" 源超时":"")
            +(done&&!pending.isEmpty()?" · "+pending.size()+" 源后续页未完成":"")
            +(total>=MAX_RESULTS?" · 已达结果上限":"")
            +(done?" · 完成（每源最多3页）":" · 搜索中");
    }
}
