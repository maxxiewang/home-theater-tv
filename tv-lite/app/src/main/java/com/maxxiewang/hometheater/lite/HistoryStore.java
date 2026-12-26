package com.maxxiewang.hometheater.lite;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class HistoryStore {
    private final SharedPreferences preferences;
    HistoryStore(Context c){preferences=c.getSharedPreferences("watch_history",Context.MODE_PRIVATE);}
    static final class Entry {
        final String key,siteKey,siteFingerprint,id,title,year,pic,category,episode;
        final long position,duration;
        Entry(JSONObject o){
            key=o.optString("key");siteKey=o.optString("site");siteFingerprint=o.optString("fingerprint");id=o.optString("id");
            title=o.optString("title");year=o.optString("year");pic=o.optString("pic");category=o.optString("category");episode=o.optString("episode");
            position=o.optLong("position");duration=o.optLong("duration");
        }
        boolean finished(){return duration>0&&position>=duration-15000;}
        CatalogClient.Film film(List<CatalogClient.Site> sites)throws Exception{
            for(CatalogClient.Site s:sites)if(s.key.equals(siteKey)&&Works.fingerprint(s).equals(siteFingerprint))
                return new CatalogClient.Film(s,new JSONObject().put("vod_id",id).put("vod_name",title)
                  .put("vod_year",year).put("vod_pic",pic).put("type_name",category).put("vod_remarks",episode+" · "+(position/60000)+"分钟"));
            return null;
        }
    }
    private JSONArray stored(){try{return new JSONArray(preferences.getString("entries","[]"));}catch(Exception e){return new JSONArray();}}
    List<Entry> list(){List<Entry> out=new ArrayList<>();JSONArray a=stored();for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null)out.add(new Entry(o));}return out;}
    Entry find(String key){for(Entry e:list())if(e.key.equals(key))return e;return null;}
    synchronized void save(Works.Choice choice,long position,long duration){
        if(position<1000)return;
        CatalogClient.Film f=choice.film;String k=Works.key(f);
        try{
            JSONObject row=new JSONObject().put("key",k).put("site",f.site.key).put("fingerprint",Works.fingerprint(f.site))
              .put("id",f.id).put("title",f.title).put("year",f.year).put("pic",f.pic).put("category",f.category)
              .put("episode",choice.ep.name).put("position",position).put("duration",Math.max(0,duration));
            JSONArray old=stored(),next=new JSONArray().put(row);
            for(int i=0;i<old.length()&&next.length()<100;i++){
                JSONObject o=old.optJSONObject(i);if(o!=null&&!k.equals(o.optString("key")))next.put(o);
            }
            preferences.edit().putString("entries",next.toString()).apply();
        }catch(Exception ignored){}
    }
    void clear(){preferences.edit().remove("entries").apply();}
}
