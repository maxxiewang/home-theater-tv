package com.maxxiewang.hometheater.lite;

import java.util.Locale;
/** Stable shelf classification and order, independent of Android and of provider order. */
final class TvShelves {
    static String key(CatalogClient.Film f,String prefix){
        if("history:".equals(prefix))return "continue";
        String category=f.category==null?"":f.category.toLowerCase(Locale.ROOT);
        for(String disallowed:new String[]{"伦理","情色","成人","福利","写真","三级片","adult","erotic"})if(category.contains(disallowed))return "";
        if(f.site.type==9){
            if(f.site.key.endsWith("variety")||category.contains("综艺"))return "trend-variety";
            if(f.site.key.endsWith("tv")||category.contains("剧集"))return "trend-series";
            return "trend-movie";
        }
        String family=Works.family(category);
        if(family.equals("anime"))return "anime";
        if(family.equals("movie"))return "movie";
        if(family.equals("series"))return "series";
        if(family.equals("variety"))return "variety";
        return "other";
    }
    static String label(String key){
        switch(key){
            case "continue":return "继续观看";
            case "trend-movie":return "电影热榜 · TMDB";
            case "trend-series":return "剧集热榜 · TMDB";
            case "trend-variety":return "综艺热榜 · TMDB";
            case "movie":return "电影 · 最新更新";
            case "series":return "剧集 · 最新更新";
            case "variety":return "综艺 · 最新更新";
            case "anime":return "动漫 · 最新更新";
            default:return "其他更新";
        }
    }
    static int order(String key){
        switch(key){
            case "continue":return 0;
            case "trend-movie":return 1;
            case "trend-series":return 2;
            case "trend-variety":return 3;
            case "movie":return 10;
            case "series":return 11;
            case "variety":return 12;
            case "anime":return 13;
            default:return 99;
        }
    }
}
