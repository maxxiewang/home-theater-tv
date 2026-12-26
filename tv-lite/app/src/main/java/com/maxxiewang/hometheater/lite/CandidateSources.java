package com.maxxiewang.hometheater.lite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Optional source overlay: keep user configuration intact; opt in and opt out independently. */
final class CandidateSources {
    static final class Selection {
        final List<CatalogClient.Site> sites;final Set<String> extraKeys;
        Selection(List<CatalogClient.Site> sites,Set<String> extraKeys){this.sites=sites;this.extraKeys=extraKeys;}
    }
    static Selection merge(List<CatalogClient.Site> base,List<CatalogClient.Site> candidates,Set<String> enabled){
        List<CatalogClient.Site> all=new ArrayList<>(base);Set<String> keys=new HashSet<>(),apis=new HashSet<>(),extra=new HashSet<>();
        for(CatalogClient.Site site:base){keys.add(site.key);apis.add(normalApi(site.api));}
        for(CatalogClient.Site site:candidates){
            String api=normalApi(site.api);
            if(!enabled.contains(site.key)||keys.contains(site.key)||apis.contains(api))continue;
            all.add(site);keys.add(site.key);apis.add(api);extra.add(site.key);
        }
        return new Selection(Collections.unmodifiableList(all),Collections.unmodifiableSet(extra));
    }
    private static String normalApi(String raw){return raw.replaceAll("/+$","");}
    static boolean slowerCatalog(CatalogClient.Site s){
        return ("extra-ruyi".equals(s.key)&&"https://cj.rycjapi.com/api.php/provide/vod".equals(normalApi(s.api)))
            ||("extra-feifan".equals(s.key)&&"https://api.ffzyapi.com/api.php/provide/vod".equals(normalApi(s.api)))
            ||("extra-subo".equals(s.key)&&"https://subocaiji.com/api.php/provide/vod".equals(normalApi(s.api)))
            ||("extra-jisu".equals(s.key)&&"https://jszyapi.com/api.php/provide/vod".equals(normalApi(s.api)));
    }
}
