package com.maxxiewang.hometheater.lite;
import java.util.Locale;
/** Pure helpers for remote-key scrubbing, independent of rendering engine. */
final class TvSeek {
    static final int SCALE=1000;
    static long step(int repeat){return repeat<4?10000L:repeat<10?30000L:60000L;}
    static long shift(long p,long delta,long duration){if(duration<=0)return Math.max(0,p);return Math.min(duration,Math.max(0,p+delta));}
    static int toProgress(long p,long duration){if(duration<=0)return 0;return (int)Math.round((double)Math.min(duration,Math.max(0,p))*SCALE/duration);}
    static long fromProgress(int p,long duration){if(duration<=0)return 0;return Math.round((double)Math.min(SCALE,Math.max(0,p))*duration/SCALE);}
    static String time(long ms){if(ms<0)return "--:--";long s=ms/1000;return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60):String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);}
}
