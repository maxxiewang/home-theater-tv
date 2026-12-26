package com.maxxiewang.hometheater.lite;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;
/** Search history/title suggestions; remote response shape follows the original FongMi Word adapter. */
final class SearchAssist {
    static List<String> parse(JSONObject obj,int limit){
        List<String> out=new ArrayList<>();JSONArray a=obj.optJSONArray("data");if(a==null)return out;
        LinkedHashSet<String> seen=new LinkedHashSet<>();
        for(int i=0;i<a.length()&&out.size()<limit;i++){
            JSONObject row=a.optJSONObject(i);
            String s=row==null?a.optString(i,""):row.optString("title",row.optString("name",""));
            add(out,seen,s,limit);
        }
        return out;
    }
    static List<String> local(String query,List<String> recent,Collection<String> known,int limit){
        List<String> out=new ArrayList<>();LinkedHashSet<String> seen=new LinkedHashSet<>();String q=Works.normal(query);
        for(String s:recent)if(q.isEmpty()||Works.normal(s).contains(q))add(out,seen,s,limit);
        // Prefix wins, then substring; a bare pinyin query can be handled remotely.
        for(String s:known)if(q.isEmpty()||Works.normal(s).startsWith(q))add(out,seen,s,limit);
        if(!q.isEmpty())for(String s:known)if(Works.normal(s).contains(q))add(out,seen,s,limit);
        return out;
    }
    static List<String> merge(List<String> local,List<String> remote,int limit){
        List<String> out=new ArrayList<>();LinkedHashSet<String> seen=new LinkedHashSet<>();
        if(remote.isEmpty()){for(String s:local)add(out,seen,s,limit);return out;}
        for(int i=0;i<Math.min(4,local.size());i++)add(out,seen,local.get(i),limit);
        for(String s:remote)add(out,seen,s,limit);for(String s:local)add(out,seen,s,limit);return out;
    }
    static List<String> remember(List<String> old,String value){
        List<String> out=new ArrayList<>();LinkedHashSet<String> seen=new LinkedHashSet<>();
        add(out,seen,value,30);for(String s:old)add(out,seen,s,30);return out;
    }
    static List<String> history(String raw){
        List<String> out=new ArrayList<>();LinkedHashSet<String> seen=new LinkedHashSet<>();try{JSONArray a=new JSONArray(raw);for(int i=0;i<a.length();i++)add(out,seen,a.optString(i),30);}catch(Exception ignored){}return out;
    }
    private static void add(List<String> out,Set<String> seen,String value,int limit){
        if(out.size()>=limit||value==null)return;String s=value.trim();if(s.isEmpty()||s.length()>120)return;
        String key=Works.normal(s);if(!key.isEmpty()&&seen.add(key))out.add(s);
    }
}
