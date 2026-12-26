package com.maxxiewang.hometheater.lite;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CatalogClient {
    private static final int MAX_RESPONSE=4*1024*1024;
    static final class Site {
        final String key,name,api; final int type; final boolean searchable; final Map<String,String> headers;
        Site(String key,String name,String api,int type,boolean searchable) {
            this(key,name,api,type,searchable,Collections.emptyMap());
        }
        Site(String key,String name,String api,int type,boolean searchable,Map<String,String> headers) {
            this.key=key;this.name=name;this.api=api;this.type=type;this.searchable=searchable;this.headers=new LinkedHashMap<>(headers);
        }
    }
    static final class Category {
        final String id,name;
        Category(String id,String name){this.id=id;this.name=name;}
    }
    static final class Film {
        final Site site; final String id,title,pic,remarks,description,playFrom,playUrl,originalTitle,updated,category,year,area; final double rating;final int rank;
        Film(Site s,JSONObject o) {
            site=s;id=o.optString("vod_id");title=o.optString("vod_name","未命名");
            pic=resolve(s.api,o.optString("vod_pic"));
            remarks=o.optString("vod_remarks");description=o.optString("vod_content");
            playFrom=o.optString("vod_play_from");playUrl=o.optString("vod_play_url");originalTitle=o.optString("original_title");updated=o.optString("vod_time");category=o.optString("type_name");year=o.optString("vod_year");area=o.optString("vod_area");rating=rating(o.optDouble("vod_score",Double.NaN));rank=o.optInt("vod_rank",Integer.MAX_VALUE);
        }
    }
    static double rating(double v){return Double.isFinite(v)&&v>0&&v<=10?v:Double.NaN;}
    static final class Episode {
        final String name,id,flag;
        Episode(String name,String id,String flag){this.name=name;this.id=id;this.flag=flag;}
    }
    static final class Page {
        final List<Category> categories;final List<Film> films; final int page,pageCount;
        Page(List<Category> c,List<Film> f,int page,int count){categories=c;films=f;this.page=page;pageCount=count;}
    }
    static final class Config {
        final List<Site> sites; final int skipped; final String recommendations;
        Config(List<Site> sites,int skipped,String recommendations){this.sites=sites;this.skipped=skipped;this.recommendations=recommendations;}
    }

    static boolean http(String value) {
        try {
            URI u=URI.create(value);
            return ("http".equalsIgnoreCase(u.getScheme()) || "https".equalsIgnoreCase(u.getScheme()))
                    && u.getHost()!=null && u.getUserInfo()==null;
        } catch(Exception e){return false;}
    }
    static String resolve(String api,String pic) {
        if(pic.isEmpty())return "";
        try {String url=URI.create(api).resolve(pic).toString();return http(url)?url:"";}
        catch(Exception e){return "";}
    }
    static String encode(String value) {try {return URLEncoder.encode(value, "UTF-8");} catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}}
    static String makeUrl(String base,Map<String,String> params) throws IOException {
        if(!http(base))throw new IOException("仅支持 HTTP(S) 地址");
        String root=base.split("#",2)[0];StringBuilder b=new StringBuilder(root);
        boolean first=!root.contains("?");
        for(Map.Entry<String,String> e:params.entrySet()){
            if(first){b.append('?');first=false;} else if(!b.toString().endsWith("?")&&!b.toString().endsWith("&"))b.append('&');
            b.append(encode(e.getKey())).append('=').append(encode(e.getValue()));
        }
        return b.toString();
    }
    static byte[] bytes(String url,int limit) throws Exception {return bytes(url,limit,Collections.emptyMap());}
    static byte[] bytes(String url,int limit,Map<String,String> headers) throws Exception {return bytes(url,limit,headers,12000);}
    private static byte[] bytes(String url,int limit,Map<String,String> headers,int timeout) throws Exception {
        if(!http(url))throw new IOException("不支持此地址");
        HttpURLConnection c=(HttpURLConnection)URI.create(url).toURL().openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(timeout);c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Accept","*/*");c.setRequestProperty("User-Agent","HomeTheaterLite/0.6.0");
        for(Map.Entry<String,String> h:headers.entrySet())c.setRequestProperty(h.getKey(),h.getValue());
        try {
            int code=c.getResponseCode();
            if(code<200||code>=300)throw new IOException("HTTP "+code);
            if(!http(c.getURL().toString()))throw new IOException("不支持跳转地址");
            if(c.getContentLengthLong()>limit)throw new IOException("响应过大");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new IOException("请求已取消");
                    if(out.size()+n>limit)throw new IOException("响应过大");
                    out.write(buffer,0,n);
                }
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    static JSONObject get(String url,Map<String,String> params) throws Exception {return get(url,params,Collections.emptyMap());}
    static JSONObject get(String url,Map<String,String> params,Map<String,String> headers) throws Exception {
        String data=new String(bytes(makeUrl(url,params),MAX_RESPONSE,headers),StandardCharsets.UTF_8);
        return parseResponse(data);
    }
    private static JSONObject getSite(Site s,Map<String,String> params)throws Exception {
        String data=new String(bytes(makeUrl(s.api,params),MAX_RESPONSE,s.headers,CandidateSources.slowerCatalog(s)?28000:12000),StandardCharsets.UTF_8);
        return parseResponse(data);
    }
    // MacCMS XML: convert catalog and episode fields to the same internal JSON contract.
    // Never resolve external entities or DTDs, including malicious imported XML.
    static JSONObject parseResponse(String data) throws Exception {
        data=data.trim();
        if(data.startsWith("\uFEFF"))data=data.substring(1).trim();
        if(!data.startsWith("<"))return new JSONObject(data);
        if(data.toUpperCase(java.util.Locale.ROOT).contains("<!DOCTYPE") ||
           data.toUpperCase(java.util.Locale.ROOT).contains("<!ENTITY"))
            throw new IOException("XML 禁止 DTD/实体");
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        factory.setExpandEntityReferences(false);
        Element root=factory.newDocumentBuilder().parse(new InputSource(new StringReader(data))).getDocumentElement();
        JSONObject out=new JSONObject();JSONArray categories=new JSONArray(), films=new JSONArray();
        Element cls=child(root,"class");
        if(cls!=null)for(Element ty:children(cls,"ty"))categories.put(new JSONObject()
            .put("type_id",ty.getAttribute("id")).put("type_name",ty.getTextContent()));
        Element list=child(root,"list");
        if(list!=null){
            for(String key:new String[]{"page","pagecount","limit","total"}) {
                String v=list.getAttribute(key);if(v.isEmpty()&&key.equals("pagecount"))v=list.getAttribute("pageCount");
                if(!v.isEmpty())out.put(key,v);
            }
            for(Element video:children(list,"video")){
                JSONObject item=new JSONObject();
                String[][] fields={{"id","vod_id"},{"name","vod_name"},{"pic","vod_pic"},{"note","vod_remarks"},
                   {"des","vod_content"},{"tid","type_id"},{"type","type_name"},{"last","vod_time"},{"year","vod_year"}};
                for(String[] field:fields){Element v=child(video,field[0]);if(v!=null)item.put(field[1],v.getTextContent());}
                Element dl=child(video,"dl");
                if(dl!=null){
                    List<String> flags=new ArrayList<>(),lines=new ArrayList<>();
                    for(Element dd:children(dl,"dd")){
                        flags.add(dd.getAttribute("flag"));lines.add(dd.getTextContent().trim());
                    }
                    item.put("vod_play_from",join(flags)).put("vod_play_url",join(lines));
                }
                films.put(item);
            }
        }
        if(!root.getTagName().equals("rss")&&cls==null&&list==null)throw new IOException("不是兼容的 XML 影视目录");
        return out.put("class",categories).put("list",films);
    }
    static String join(List<String> rows){return joinWith("$$$",rows);}
    static String joinWith(String separator,List<String> rows){StringBuilder b=new StringBuilder();for(int i=0;i<rows.size();i++){if(i!=0)b.append(separator);b.append(rows.get(i));}return b.toString();}
    static List<Element> children(Element parent,String name){
        List<Element> result=new ArrayList<>();NodeList nodes=parent.getChildNodes();
        for(int i=0;i<nodes.getLength();i++){Node n=nodes.item(i);if(n instanceof Element && n.getNodeName().equals(name))result.add((Element)n);}
        return result;
    }
    static Element child(Element parent,String name){List<Element> found=children(parent,name);return found.isEmpty()?null:found.get(0);}
    static Config readConfig(String url) throws Exception {
        return parseConfig(get(url,Collections.emptyMap()),url);
    }
    static Config parseConfig(JSONObject o) throws Exception {return parseConfig(o,"");}
    static Config parseConfig(JSONObject o,String base) throws Exception {
        JSONArray list=o.optJSONArray("sites");
        if(list==null&&o.optJSONObject("api_site")!=null){
            list=new JSONArray();JSONObject map=o.optJSONObject("api_site");java.util.Iterator<String> it=map.keys();
            while(it.hasNext()&&list.length()<500){String k=it.next();JSONObject site=map.optJSONObject(k);if(site==null)continue;
                list.put(new JSONObject().put("key",k).put("name",site.optString("name",k)).put("api",site.optString("api")).put("type",1).put("searchable",1).put("header",site.opt("header")));
            }
        }
        if(list==null)throw new IOException("配置没有 sites 或 api_site");
        List<Site> sites=new ArrayList<>(); java.util.HashSet<String> keys=new java.util.HashSet<>();
        int skipped=0;
        for(int i=0;i<list.length() && i<500;i++){
            JSONObject s=list.optJSONObject(i);
            if(s==null){skipped++;continue;}
            int type=s.optInt("type",-1);String api=s.optString("api"),key=s.optString("key");
            if(!http(api)&&http(base))api=resolve(base,api);
            if((type!=0&&type!=1&&type!=4)||!http(api)||key.isEmpty()||!keys.add(key)){skipped++;continue;}
            sites.add(new Site(key,s.optString("name",key),api,type,s.optInt("searchable",1)==1,safeHeaders(s.has("header")?s.opt("header"):s.opt("headers"))));
        }
        if(sites.isEmpty())throw new IOException("没有兼容的点播源（type 0/1/4）");
        String rec=o.optString("recommendations_url");return new Config(sites,skipped,http(rec)?rec:"");
    }
    static Page page(Site s,String category,String keyword,int page) throws Exception {return page(s,category,keyword,page,true);}
    private static Page page(Site s,String category,String keyword,int page,boolean posters) throws Exception {
        Map<String,String> params=new LinkedHashMap<>();
        if(!keyword.isEmpty()){params.put("wd",keyword);params.put("quick","false");params.put("pg",Integer.toString(page));}
        else if(!category.isEmpty()){params.put("ac",s.type==0?"videolist":"detail");params.put("t",category);params.put("pg",Integer.toString(page));}
        else if(s.type==4){params.put("filter","true");}else{params.put("ac","list");params.put("pg",Integer.toString(page));}
        JSONObject data=getSite(s,params);
        if(data.optJSONArray("list")==null && data.optJSONArray("class")==null)
            throw new IOException("接口没有有效影视目录");
        Page result=parsePage(s,data,page);
        if(posters && s.type!=4 && !(CandidateSources.slowerCatalog(s)&&!keyword.isEmpty()) && !result.films.isEmpty() && result.films.get(0).pic.isEmpty()){
            Map<String,String> details=new LinkedHashMap<>();details.put("ac",s.type==0?"videolist":"detail");
            List<String> ids=new ArrayList<>();for(Film film:result.films){if(ids.size()>=40)break;ids.add(film.id);}
            try{
                details.put("ids",joinWith(",",ids));
                Page expanded=parsePage(s,getSite(s,details),page);
                Map<String,Film> byId=new LinkedHashMap<>();for(Film f:expanded.films)byId.put(f.id,f);
                List<Film> merged=new ArrayList<>();for(Film f:result.films)merged.add(byId.containsKey(f.id)?byId.get(f.id):f);
                result=new Page(result.categories,merged,result.page,result.pageCount);
            } catch(Exception ignored){} // Search results remain available even if posters fail.
        }
        return result;
    }
    static Page sourceHome(Site s) throws Exception {return sourceHome(s,"");}
    // Many MacCMS parent categories (e.g. 综艺) are empty. Prefer the actual
    // mainland subcategory, then try a bounded number of category fallbacks.
    static int genreRank(String name,String genre){
        if(name==null)return 0;
        String n=name.trim().toLowerCase(java.util.Locale.ROOT);
        for(String banned:new String[]{"伦理","情色","成人","福利","写真","三级片","adult","erotic"})
            if(n.contains(banned))return 0;
        if(genre.equals("综艺")){
            if(n.contains("综艺")&&(n.contains("大陆")||n.contains("内地")||n.contains("国产")))return 100;
            if(n.equals("综艺")||n.equals("综艺片")||n.equals("variety"))return 90;
            if(n.contains("综艺"))return 70;
        }else if(genre.equals("剧集")){
            if((n.contains("剧")||n.contains("电视"))&&(n.contains("大陆")||n.contains("内地")||n.contains("国产")))return 100;
            if(n.equals("剧集")||n.equals("电视剧")||n.equals("tv"))return 90;
            if(n.contains("剧")&&!n.contains("剧情片")&&!n.contains("短剧")&&!n.contains("喜剧片"))return 70;
        }else if(genre.equals("电影")){
            if(n.equals("电影")||n.equals("movie")||n.equals("movies"))return 100;
            if(n.contains("电影"))return 90;
            if(n.matches(".*(剧情片|喜剧片|动作片|科幻片|爱情片|悬疑片|恐怖片|战争片|犯罪片|冒险片|动画电影).*"))return 75;
        }
        return 0;
    }
    static List<Category> genreCategories(List<Category> categories,String genre){
        List<Category> result=new ArrayList<>();
        for(Category c:categories)if(genreRank(c.name,genre)>0)result.add(c);
        result.sort((a,b)->Integer.compare(genreRank(b.name,genre),genreRank(a.name,genre)));
        return result;
    }
    static Page homeIndex(Site s)throws Exception{return page(s,"","",1);}
    static Page sourceHome(Site s,String genre) throws Exception {return sourceHome(s,genre,homeIndex(s));}
    static Page sourceHome(Site s,String genre,Page result) throws Exception {
        if(genre.isEmpty())return newest(result);
        List<Category> candidates=genreCategories(result.categories,genre);
        Exception failure=null;Page empty=null;
        for(int i=0;i<Math.min(3,candidates.size());i++)try{
            Page p=page(s,candidates.get(i).id,"",1);
            if(!p.films.isEmpty())return newest(p);
            empty=p;
        }catch(Exception e){failure=e;}
        List<Film> matches=new ArrayList<>();
        for(Film f:result.films)if(genreRank(f.category,genre)>0)matches.add(f);
        if(!matches.isEmpty())return newest(new Page(result.categories,matches,1,1));
        if(empty!=null)return empty;
        if(failure!=null)throw failure;
        return new Page(result.categories,matches,1,1);
    }
    static Page newest(Page page){
        List<Film> rows=new ArrayList<>(page.films);
        // ISO-like timestamps sort chronologically; absent timestamps keep provider order.
        rows.sort((a,b)->{
            boolean va=a.updated.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}.*"),vb=b.updated.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}.*");
            if(va&&vb)return b.updated.compareTo(a.updated);
            if(va!=vb)return va?-1:1;
            return 0;
        });
        return new Page(page.categories,rows,page.page,page.pageCount);
    }
    static final class Trending {
        final List<Film> films; final boolean stale;
        Trending(List<Film> films,boolean stale){this.films=films;this.stale=stale;}
    }
    static Trending trending(String endpoint,String kind) throws Exception {
        Site metadata=new Site("tmdb-"+kind,kind.equals("tv")?"TMDB 热播剧集":"TMDB 热门电影",endpoint,9,false);
        Map<String,String> params=new LinkedHashMap<>();params.put("kind",kind);
        JSONObject data=get(endpoint,params);
        if(data.optJSONArray("list")==null)throw new IOException("热榜暂无数据");
        return new Trending(parsePage(metadata,data,1).films,data.optBoolean("stale",false));
    }
    static Page parsePage(Site s,JSONObject o,int page) {
        List<Category> cats=new ArrayList<>();List<Film> films=new ArrayList<>();
        JSONArray a=o.optJSONArray("class");if(a!=null)for(int i=0;i<a.length();i++){
            JSONObject row=a.optJSONObject(i);if(row!=null&&!row.optString("type_id").isEmpty())cats.add(new Category(row.optString("type_id"),row.optString("type_name")));
        }
        a=o.optJSONArray("list");if(a!=null)for(int i=0;i<Math.min(a.length(),200);i++){
            JSONObject row=a.optJSONObject(i);if(row!=null&&!row.optString("vod_id").isEmpty()){if(s.type==9&&!row.has("vod_rank"))try{row.put("vod_rank",i+1);}catch(Exception ignored){}films.add(new Film(s,row));}
        }
        return new Page(cats,films,page,Math.max(page,Math.min(10000,o.optInt("pagecount",page))));
    }
    static Film detail(Film summary) throws Exception {
        if(summary.site.type==9)throw new IOException("热榜仅用于查找已授权片源");
        Map<String,String> params=new LinkedHashMap<>();params.put("ac",summary.site.type==0?"videolist":"detail");params.put("ids",summary.id);
        Page p=parsePage(summary.site,getSite(summary.site,params),1);
        for(Film film:p.films)if(summary.id.equals(film.id))return film;
        throw new IOException("该影片无匹配详情");
    }
    static List<Episode> episodes(Film film) {
        List<Episode> result=new ArrayList<>();
        String[] flags=film.playFrom.split("\\$\\$\\$",-1);
        String[] lines=film.playUrl.split("\\$\\$\\$",-1);
        for(int i=0;i<lines.length;i++){
            String flag=i<flags.length?flags[i]:"线路"+(i+1);
            for(String part:lines[i].split("#")){
                if(part.trim().isEmpty())continue;
                int sep=part.indexOf('$');
                String title=sep>=0?part.substring(0,sep):"播放";
                String id=sep>=0?part.substring(sep+1):part;
                if(!id.trim().isEmpty())result.add(new Episode(title.trim().isEmpty()?"播放":title,id,flag));
            }
        }
        return result;
    }
    // Accept non-secret media request hints only. Never forward Cookie/Authorization or arbitrary headers.
    static Map<String,String> safeHeaders(Object raw){
        JSONObject o=null;try{if(raw instanceof JSONObject)o=(JSONObject)raw;else if(raw instanceof String)o=new JSONObject((String)raw);}catch(Exception ignored){}
        Map<String,String> result=new LinkedHashMap<>();if(o==null)return result;
        java.util.Iterator<String> keys=o.keys();while(keys.hasNext()){
            String key=keys.next();String lower=key.toLowerCase(java.util.Locale.ROOT);
            String name=lower.equals("user-agent")?"User-Agent":lower.equals("referer")?"Referer":lower.equals("origin")?"Origin":"";
            String value=o.optString(key,"");
            if(!name.isEmpty()&&!value.isEmpty()&&value.length()<=1024&&value.indexOf('\r')<0&&value.indexOf('\n')<0)result.put(name,value);
        }return result;
    }
    static String directUrl(Object v){
        if(v instanceof String)return http((String)v)?(String)v:"";
        if(v instanceof JSONArray){JSONArray a=(JSONArray)v;for(int i=0;i<a.length();i++){
            Object value=a.opt(i);if(value instanceof JSONObject)value=((JSONObject)value).opt("v");
            String url=directUrl(value);if(!url.isEmpty())return url;
        }}return "";
    }
    static final class Playback {
        final String url,mime;final Map<String,String> headers;
        Playback(String url,Map<String,String> headers){this(url,headers,"");}
        Playback(String url,Map<String,String> headers,String mime){this.url=url;this.headers=headers;this.mime=mime;}
    }
    static Playback resolvePlayback(Site s,Episode episode)throws Exception{
        if(s.type==9)throw new IOException("热榜仅提供影片信息");
        if(s.type==0||s.type==1){if(!http(episode.id))throw new IOException("当前线路不是直接 HTTP(S) 媒体地址");return new Playback(episode.id,s.headers);}
        Map<String,String> params=new LinkedHashMap<>();params.put("play",episode.id);params.put("flag",episode.flag);
        JSONObject result=getSite(s,params);
        if(result.optInt("parse",0)!=0||result.optInt("jx",0)!=0)throw new IOException("该线路要求网页解析；仅支持授权直连");
        String url=directUrl(result.opt("url"));if(url.isEmpty())throw new IOException("没有可直接播放的地址");
        Map<String,String> headers=new LinkedHashMap<>(s.headers);headers.putAll(safeHeaders(result.opt("header")));
        String mime=mediaMime(result.optString("mimeType",result.optString("format","")));return new Playback(url,headers,mime);
    }
    static String mediaMime(String hint){
        String v=hint.toLowerCase(java.util.Locale.ROOT);if(v.contains("mpegurl")||v.equals("hls")||v.equals("m3u8"))return "application/x-mpegURL";
        if(v.contains("dash+xml")||v.equals("dash")||v.equals("mpd"))return "application/dash+xml";
        if(v.equals("video/mp4")||v.equals("mp4"))return "video/mp4";return "";
    }
    static String playable(Site s,Episode e)throws Exception{return resolvePlayback(s,e).url;}
}
