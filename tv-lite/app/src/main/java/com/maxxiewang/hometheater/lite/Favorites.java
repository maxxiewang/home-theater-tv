package com.maxxiewang.hometheater.lite;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
final class Favorites {
    private final SharedPreferences prefs;
    Favorites(Context c){prefs=c.getSharedPreferences("favorites",Context.MODE_PRIVATE);}
    static final class Entry{
        final String key,siteKey,fingerprint,id,title,year,category,pic;final int count;
        Entry(JSONObject o){key=o.optString("key");siteKey=o.optString("site");fingerprint=o.optString("fingerprint");id=o.optString("id");title=o.optString("title");year=o.optString("year");category=o.optString("category");pic=o.optString("pic");count=o.optInt("count");}
        CatalogClient.Film film(List<CatalogClient.Site> sites)throws Exception{for(CatalogClient.Site s:sites)if(s.key.equals(siteKey)&&Works.fingerprint(s).equals(fingerprint))
            return new CatalogClient.Film(s,new JSONObject().put("vod_id",id).put("vod_name",title).put("vod_year",year).put("vod_pic",pic).put("type_name",category));return null;}
    }
    private JSONArray array(){try{return new JSONArray(prefs.getString("items","[]"));}catch(Exception e){return new JSONArray();}}
    List<Entry> list(){List<Entry> out=new ArrayList<>();JSONArray a=array();for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null)out.add(new Entry(o));}return out;}
    Entry get(String key){for(Entry e:list())if(e.key.equals(key))return e;return null;}
    void put(CatalogClient.Film f,int episodeCount){try{
        String k=Works.key(f);JSONArray next=new JSONArray().put(new JSONObject().put("key",k).put("id",f.id).put("site",f.site.key).put("fingerprint",Works.fingerprint(f.site)).put("title",f.title).put("year",f.year).put("category",f.category).put("pic",f.pic).put("count",Math.max(0,episodeCount)));
        JSONArray old=array();for(int i=0;i<old.length()&&next.length()<200;i++){JSONObject o=old.optJSONObject(i);if(o!=null&&!k.equals(o.optString("key")))next.put(o);}
        prefs.edit().putString("items",next.toString()).apply();
    }catch(Exception ignored){}}
    void remove(String key){JSONArray a=array(),next=new JSONArray();for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&!key.equals(o.optString("key")))next.put(o);}prefs.edit().putString("items",next.toString()).apply();}
}
