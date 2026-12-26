package com.fongmi.android.tv.utils;
import org.junit.Test;
import static org.junit.Assert.*;
public class HomeShelfTest {
    @Test public void labelsClassifyCommonCatalogCategories() {
        assertEquals(HomeShelf.MOVIE, HomeShelf.classify("动作片"));
        assertEquals(HomeShelf.SERIES, HomeShelf.classify("国产剧"));
        assertEquals(HomeShelf.VARIETY, HomeShelf.classify("大陆综艺"));
        assertEquals(HomeShelf.ANIME, HomeShelf.classify("動漫"));
        assertEquals(HomeShelf.OTHER, HomeShelf.classify(""));
        assertEquals(HomeShelf.OTHER, HomeShelf.classify(null));
    }
}
