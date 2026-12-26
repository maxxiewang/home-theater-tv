package com.fongmi.android.tv.utils;
import java.util.Locale;
/** A small deterministic grouping rule for native catalog rows; no source or player replacement. */
public enum HomeShelf {
    MOVIE, SERIES, VARIETY, ANIME, OTHER;
    public static HomeShelf classify(String category) {
        String value=category==null?"":category.trim().toLowerCase(Locale.ROOT);
        if(value.contains("综艺")||value.contains("綜藝")||value.contains("variety"))return VARIETY;
        if(value.contains("动漫")||value.contains("動漫")||value.contains("动画")&&!value.contains("电影")||value.contains("動畫")&&!value.contains("電影")||value.contains("anime"))return ANIME;
        if(value.contains("电影")||value.contains("電影")||value.endsWith("片")||value.equals("movie"))return MOVIE;
        if(value.contains("剧")||value.contains("劇")||value.equals("tv")||value.equals("series"))return SERIES;
        return OTHER;
    }
}
