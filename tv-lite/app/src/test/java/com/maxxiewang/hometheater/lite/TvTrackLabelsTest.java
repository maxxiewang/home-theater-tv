package com.maxxiewang.hometheater.lite;
import org.junit.Test;
import static org.junit.Assert.*;
public class TvTrackLabelsTest {
    @Test public void trackLabelsDoNotInventQualityOrLanguage(){
        assertEquals("画质未标明",TvTrackLabels.video(-1,-1,-1,null));
        assertEquals("1920×1080 · 5.0 Mbps · avc1",TvTrackLabels.video(1920,1080,5000000,"avc1"));
        assertEquals("未标明语言",TvTrackLabels.language("und"));
        assertTrue(TvTrackLabels.audio("zh-CN",2,"普通话").contains("2声道"));
    }
}
