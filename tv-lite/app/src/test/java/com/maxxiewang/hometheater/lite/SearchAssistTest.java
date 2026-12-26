package com.maxxiewang.hometheater.lite;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class SearchAssistTest {
    @Test public void originalProviderResponseAndDedup() throws Exception {
        JSONObject j=new JSONObject("{\"data\":[{\"title\":\"喜人奇妙夜\"},{\"name\":\"喜人奇妙夜\"},{\"name\":\"喜人奇妙夜第三季\"},\"喜人\"]}");
        assertEquals(Arrays.asList("喜人奇妙夜","喜人奇妙夜第三季","喜人"),SearchAssist.parse(j,10));
        assertTrue(SearchAssist.parse(new JSONObject("{\"code\":403}"),10).isEmpty());
    }
    @Test public void historyPrioritizesMatchesAndDoesNotDuplicate() {
        assertEquals(Arrays.asList("喜人奇妙夜","电影"),SearchAssist.remember(Arrays.asList("电影","喜人奇妙夜"),"喜人奇妙夜"));
        assertEquals(Arrays.asList("喜人奇妙夜","喜人奇妙夜第三季"),SearchAssist.local("喜人",Arrays.asList("喜人奇妙夜"),Arrays.asList("另一部","喜人奇妙夜第三季","喜人奇妙夜"),10));
    }
    @Test public void remoteSuggestionsAreNotHiddenByLoadedCatalog() {
        List<String> local=Arrays.asList("A","B","C","D","E","F","G","H"),remote=Arrays.asList("R1","R2","A");
        assertEquals(Arrays.asList("A","B","C","D","R1","R2"),SearchAssist.merge(local,remote,6));
        assertEquals(Arrays.asList("A","B"),SearchAssist.merge(local,Collections.emptyList(),2));
    }
}
