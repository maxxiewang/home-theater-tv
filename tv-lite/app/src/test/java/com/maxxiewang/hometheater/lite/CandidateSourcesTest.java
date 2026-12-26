package com.maxxiewang.hometheater.lite;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class CandidateSourcesTest {
    CatalogClient.Site site(String key,String api){return new CatalogClient.Site(key,key,api,1,true);}
    @Test public void optInAndOptOutNeverReplaceOriginalConfig(){
        CatalogClient.Site original=site("original","https://a.example.test/api");
        CatalogClient.Site extra=site("extra-feifan","https://api.ffzyapi.com/api.php/provide/vod");
        CandidateSources.Selection off=CandidateSources.merge(Collections.singletonList(original),Collections.singletonList(extra),Collections.emptySet());
        assertEquals(Collections.singletonList(original),off.sites);assertTrue(off.extraKeys.isEmpty());
        CandidateSources.Selection on=CandidateSources.merge(Collections.singletonList(original),Collections.singletonList(extra),Collections.singleton(extra.key));
        assertEquals(Arrays.asList(original,extra),on.sites);assertTrue(on.extraKeys.contains(extra.key));assertTrue(CandidateSources.slowerCatalog(extra));assertFalse(CandidateSources.slowerCatalog(original));
    }
    @Test public void avoidsDuplicateKeysAndUrls(){
        CatalogClient.Site original=site("my-source","https://b.example.test/api/");
        CatalogClient.Site duplicate=site("duplicate","https://b.example.test/api");
        CatalogClient.Site conflict=site("my-source","https://c.example.test/api");
        assertEquals(1,CandidateSources.merge(Collections.singletonList(original),Arrays.asList(duplicate,conflict),new HashSet<>(Arrays.asList(duplicate.key,conflict.key))).sites.size());
    }
}
