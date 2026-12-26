package com.maxxiewang.hometheater.lite;

import org.json.JSONArray;
import org.json.JSONObject;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Conservative work identity: exact normalized name, explicit year and media class.
 * Missing dates are distinct from known years, rather than guessing which remake it is.
 */
final class Works {
    static String normal(String value){
        return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\p{Z}\\s]+","");
    }
    static String year(String value){
        if(value==null)return "";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?<![0-9])(18|19|20)[0-9]{2}(?![0-9])").matcher(value);
        return m.find()?m.group():"";
    }
    static String family(String value){
        String n=normal(value);
        if(n.contains("综艺"))return "variety";
        if(n.contains("动漫")||n.contains("动画")&&!n.contains("电影"))return "anime";
        if(n.contains("电影")||n.endsWith("片")||n.equals("movie"))return "movie";
        if(n.contains("剧")||n.equals("tv"))return "series";
        return "";
    }
    static String key(CatalogClient.Film f){
        String title=normal(f.title);
        if(title.isEmpty()||title.equals("未命名"))return "unique:"+f.site.key+":"+f.id;
        String kind=family(f.category);
        if(f.site.type==9){kind=f.site.key.endsWith("variety")?"variety":f.site.key.endsWith("tv")?"series":"movie";return "metadata:"+kind+":"+f.id;}
        return title+"|"+year(f.year)+"|"+kind;
    }
    static String fingerprint(CatalogClient.Site s){
        try{
            byte[] raw=MessageDigest.getInstance("SHA-256").digest(s.api.getBytes(StandardCharsets.UTF_8));
            StringBuilder b=new StringBuilder();for(byte x:raw)b.append(String.format(Locale.ROOT,"%02x",x&255));
            return b.toString();
        }catch(Exception e){throw new AssertionError(e);}
    }
    static final class Work {
        final String key;final List<CatalogClient.Film> films=new ArrayList<>();
        Work(CatalogClient.Film f){key=Works.key(f);add(f);}
        boolean add(CatalogClient.Film f){
            if(!key.equals(Works.key(f)))return false;
            for(CatalogClient.Film x:films)if(x.site.key.equals(f.site.key)&&x.id.equals(f.id))return false;
            if(films.size()>=30)return false;
            films.add(f);return true;
        }
        CatalogClient.Film primary(){return films.get(0);}
        String poster(){for(CatalogClient.Film f:films)if(!f.pic.isEmpty())return f.pic;return "";}
        String latest(){String s="";for(CatalogClient.Film f:films)if(f.updated.compareTo(s)>0)s=f.updated;return s;}
        int sources(){java.util.Set<String> names=new java.util.HashSet<>();for(CatalogClient.Film f:films)names.add(f.site.key);return names.size();}
        String subtitle(){
            CatalogClient.Film f=primary();String y=year(f.year);
            return (y.isEmpty()?"":y+" · ")+(f.site.type==9?"TMDB · 查找片源":sources()+" 个来源")+
              (Double.isFinite(f.rating)?" · "+(f.site.type==9?"TMDB":"源评分")+" "+String.format(Locale.ROOT,"%.1f",f.rating):"")+(f.remarks.isEmpty()?"":" · "+f.remarks);
        }
    }
    static List<Work> merge(List<CatalogClient.Film> films){
        LinkedHashMap<String,Work> grouped=new LinkedHashMap<>();
        for(CatalogClient.Film f:films){String k=key(f);if(grouped.containsKey(k))grouped.get(k).add(f);else grouped.put(k,new Work(f));}
        return new ArrayList<>(grouped.values());
    }
    static JSONObject siteJson(CatalogClient.Site s) throws Exception{
        return new JSONObject().put("key",s.key).put("name",s.name).put("api",s.api).put("type",s.type).put("searchable",s.searchable?1:0).put("header",new JSONObject(s.headers));
    }
    static CatalogClient.Site site(JSONObject o)throws Exception{
        int type=o.getInt("type");String api=o.getString("api");
        if((type!=0&&type!=1&&type!=4)||!CatalogClient.http(api))throw new IllegalArgumentException("不支持此来源");
        return new CatalogClient.Site(o.getString("key"),o.optString("name",o.getString("key")),api,type,o.optInt("searchable",1)==1,CatalogClient.safeHeaders(o.opt("header")));
    }
    static String bounded(String s,int max){return s.length()>max?s.substring(0,max):s;}
    static JSONObject summary(CatalogClient.Film f)throws Exception{
        if(f.id.length()>4096)throw new IllegalArgumentException("作品标识过长");
        return new JSONObject().put("vod_id",f.id).put("vod_name",bounded(f.title,240)).put("vod_pic",bounded(f.pic,4096))
            .put("vod_remarks",bounded(f.remarks,200)).put("vod_year",bounded(f.year,40)).put("type_name",bounded(f.category,100))
            .put("vod_time",bounded(f.updated,40)).put("original_title",bounded(f.originalTitle,240)).put("vod_area",bounded(f.area,100)).put("vod_score",Double.isFinite(f.rating)?f.rating:JSONObject.NULL);
    }
    static JSONObject packageWork(Work w)throws Exception{
        JSONArray a=new JSONArray();for(CatalogClient.Film f:w.films){
            if(f.site.type==9)continue;
            a.put(new JSONObject().put("site",siteJson(f.site)).put("film",summary(f)));
        }
        return new JSONObject().put("title",w.primary().title).put("films",a);
    }
    static Work readWork(String raw)throws Exception{
        JSONArray a=new JSONObject(raw).getJSONArray("films");Work w=null;
        for(int i=0;i<Math.min(30,a.length());i++){
            JSONObject row=a.getJSONObject(i);
            CatalogClient.Film f=new CatalogClient.Film(site(row.getJSONObject("site")),row.getJSONObject("film"));
            if(w==null)w=new Work(f);else w.add(f);
        }
        if(w==null)throw new IllegalArgumentException("未提供有效作品");return w;
    }
    static String episodeKey(String name){
        String n=normal(name);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(?:第)?0*([0-9]{1,4})(?:集|期|话|episode|ep)?$").matcher(n);
        if(m.matches())return "ep:"+m.group(1); // date-form labels and suffixes remain exact
        return n;
    }
    static boolean sameEpisode(CatalogClient.Episode a,CatalogClient.Episode b){
        String x=episodeKey(a.name),y=episodeKey(b.name);
        return !x.isEmpty()&&x.equals(y);
    }
    static final class Choice {
        final CatalogClient.Film film;final CatalogClient.Episode ep;
        Choice(CatalogClient.Film film,CatalogClient.Episode ep){this.film=film;this.ep=ep;}
    }
    static List<Choice> fallback(Choice primary,List<Choice> candidates){
        List<Choice> out=new ArrayList<>();out.add(primary);
        for(Choice c:candidates){
            if(out.size()>=6)break;
            if(!Works.key(primary.film).equals(Works.key(c.film))||!sameEpisode(primary.ep,c.ep))continue;
            boolean duplicate=false;
            for(Choice x:out)if(x.film.site.key.equals(c.film.site.key)&&x.ep.id.equals(c.ep.id)&&x.ep.flag.equals(c.ep.flag)){duplicate=true;break;}
            if(!duplicate)out.add(c);
        }
        return out;
    }
    // Common episode numbers and YYYYMMDD labels can be ordered safely; otherwise
    // preserve the provider's list order (special preview/part labels stay distinct).
    static long episodeOrder(CatalogClient.Episode episode){
        String n=normal(episode.name);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(?:第)?([0-9]{1,4}|[0-9]{8})(?:集|期|话|episode|ep)?$").matcher(n);
        if(!m.matches())return -1;
        try{return Long.parseLong(m.group(1));}catch(Exception e){return -1;}
    }
    static JSONArray episodeQueue(Choice primary,List<Choice> all,List<Choice> selectedLine)throws Exception{
        JSONArray queue=new JSONArray().put(new JSONArray(serializePlan(fallback(primary,all))));
        List<Choice> ordered=new ArrayList<>(selectedLine);
        boolean numeric=true;java.util.Set<Long> seen=new java.util.HashSet<>();
        for(Choice c:ordered){long n=episodeOrder(c.ep);if(n<0||!seen.add(n)){numeric=false;break;}}
        if(numeric)ordered.sort((a,b)->Long.compare(episodeOrder(a.ep),episodeOrder(b.ep)));
        int current=-1;for(int i=0;i<ordered.size();i++)if(ordered.get(i).ep.id.equals(primary.ep.id)&&ordered.get(i).ep.flag.equals(primary.ep.flag)){current=i;break;}
        if(current<0)return queue;
        for(int i=current+1;i<ordered.size()&&queue.length()<60;i++){
            String next=serializePlan(fallback(ordered.get(i),all));if(queue.toString().length()+next.length()>350000)break;
            queue.put(new JSONArray(next));
        }return queue;
    }
    static String serializePlan(List<Choice> choices)throws Exception{
        JSONArray a=new JSONArray();
        for(Choice c:choices){if(c.ep.id.length()>16000)throw new IllegalArgumentException("播放标识过长");a.put(new JSONObject().put("site",siteJson(c.film.site)).put("film",summary(c.film))
             .put("episode",new JSONObject().put("name",c.ep.name).put("id",c.ep.id).put("flag",c.ep.flag)));}
        return a.toString();
    }
    static List<Choice> deserializePlan(String raw)throws Exception{
        JSONArray a=new JSONArray(raw);List<Choice> out=new ArrayList<>();
        for(int i=0;i<Math.min(6,a.length());i++){
            JSONObject row=a.getJSONObject(i),ep=row.getJSONObject("episode");
            out.add(new Choice(new CatalogClient.Film(site(row.getJSONObject("site")),row.getJSONObject("film")),
              new CatalogClient.Episode(ep.getString("name"),ep.getString("id"),ep.optString("flag"))));
        }
        return out;
    }
}
