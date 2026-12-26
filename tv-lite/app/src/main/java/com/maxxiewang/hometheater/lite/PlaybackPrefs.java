package com.maxxiewang.hometheater.lite;
import android.content.Context;
import android.content.SharedPreferences;
final class PlaybackPrefs {
    private final SharedPreferences prefs;
    PlaybackPrefs(Context c){prefs=c.getSharedPreferences("playback_preferences",Context.MODE_PRIVATE);}
    boolean autoNext(){return prefs.getBoolean("auto_next",true);}
    int intro(String k){return prefs.getInt("intro:"+k,0);}
    int outro(String k){return prefs.getInt("outro:"+k,0);}
    float speed(){return prefs.getFloat("speed",1f);}
    void save(String k,boolean next,int intro,int outro,float speed){
        prefs.edit().putBoolean("auto_next",next).putInt("intro:"+k,Math.max(0,Math.min(300,intro)))
            .putInt("outro:"+k,Math.max(0,Math.min(300,outro))).putFloat("speed",speed).apply();
    }
}
