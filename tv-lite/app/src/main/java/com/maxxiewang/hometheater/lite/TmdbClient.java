package com.maxxiewang.hometheater.lite;
import org.json.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** User-owned TMDB read token, sent only to the fixed official HTTPS host. Metadata, never media. */
final class TmdbClient {
    static final String NOTICE="This product uses the TMDB API but is not endorsed or certified by TMDB.";
    private final String token;
    private final Map<String,Cache> cache=new java.util.concurrent.ConcurrentHashMap<>();
    private static class Cache{final long time;final CatalogClient.Trending data;Cache(CatalogClient.Trending d){time=System.currentTimeMillis();data=d;}}
    TmdbClient(String token){this.token=token==null?"":token.trim();}
    boolean enabled(){return !token.isEmpty();}
    private static String route(String kind){
        if(kind.equals("movie")||kind.equals("tv"))return "/3/trending/"+kind+"/day?language=zh-CN";
        if(kind.equals("variety"))return "/3/discover/tv?language=zh-CN&include_adult=false&sort_by=popularity.desc&with_genres=10764%7C10767&page=1";
        throw new IllegalArgumentException("无效榜单");
    }
    private JSONObject fetch(String kind)throws Exception{
        if(!enabled())throw new IOException("未配置 TMDB Read Access Token");
        if(token.length()>4096||token.indexOf('\r')>=0||token.indexOf('\n')>=0)throw new IOException("Token 格式无效");
        HttpURLConnection c=(HttpURLConnection)java.net.URI.create("https://api.themoviedb.org"+route(kind)).toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(10000);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
        try{int status=c.getResponseCode();if(status!=200)throw new IOException("TMDB HTTP "+status);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>2*1024*1024)throw new IOException("榜单响应过大");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static CatalogClient.Trending parse(String kind,JSONObject data)throws Exception{
        boolean movie=kind.equals("movie");CatalogClient.Site site=new CatalogClient.Site("tmdb-"+kind,movie?"TMDB 电影":kind.equals("variety")?"TMDB 综艺":"TMDB 剧集","https://api.themoviedb.org/",9,false);
        List<CatalogClient.Film> rows=new ArrayList<>();JSONArray a=data.optJSONArray("results");
        if(a==null)throw new IOException("榜单响应无结果");
        for(int i=0;i<Math.min(40,a.length());i++){
            JSONObject r=a.optJSONObject(i);if(r==null||r.optBoolean("adult",false))continue;
            String title=r.optString(movie?"title":"name",""),id=r.optString("id","");if(title.isEmpty()||id.isEmpty())continue;
            String poster=r.optString("poster_path","");poster=poster.matches("/[A-Za-z0-9_.-]+")?"https://image.tmdb.org/t/p/w342"+poster:"";
            double rating=r.optInt("vote_count",0)>0?r.optDouble("vote_average",Double.NaN):Double.NaN;
            JSONObject row=new JSONObject().put("vod_id",(movie?"movie:":"tv:")+id).put("vod_name",title).put("original_title",r.optString(movie?"original_title":"original_name"))
                .put("vod_pic",poster).put("vod_year",Works.year(r.optString(movie?"release_date":"first_air_date"))).put("type_name",movie?"电影":kind.equals("variety")?"综艺":"剧集")
                .put("vod_rank",i+1).put("vod_content",r.optString("overview")).put("vod_score",Double.isFinite(rating)?rating:JSONObject.NULL);
            rows.add(new CatalogClient.Film(site,row));
        }return new CatalogClient.Trending(rows,false);
    }
    CatalogClient.Trending trending(String kind)throws Exception {
        Cache old=cache.get(kind);if(old!=null&&System.currentTimeMillis()-old.time<15*60*1000)return old.data;
        try{CatalogClient.Trending result=parse(kind,fetch(kind));cache.put(kind,new Cache(result));return result;}
        catch(Exception e){if(old!=null)return new CatalogClient.Trending(old.data.films,true);throw e;}
    }
}
