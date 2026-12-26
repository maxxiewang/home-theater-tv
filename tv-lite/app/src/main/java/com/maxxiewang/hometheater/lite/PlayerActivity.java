package com.maxxiewang.hometheater.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Media3 player with bounded failover for the same episode only and local resume. */
public class PlayerActivity extends Activity {
    private ExoPlayer player;private PlayerView view;private TextView banner;
    private List<Works.Choice> plan=Collections.emptyList();private String legacyUrl="";
    private long position;private boolean playWhenReady=true,active=false,ended=false;
    private int index=0,generation=0;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService resolver=Executors.newSingleThreadExecutor();
    private HistoryStore history;
    private AlertDialog errorDialog;
    private final Runnable watchdog=()->{
        if(active&&player!=null&&player.getPlaybackState()==Player.STATE_BUFFERING&&player.getPlayWhenReady())fallback("缓冲超过20秒");
    };
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(!active)return;remember();handler.postDelayed(this,5000);
    }};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);history=new HistoryStore(this);
        String raw=getIntent().getStringExtra("plan");
        if(raw!=null)try{plan=Works.deserializePlan(raw);}catch(Exception ignored){}
        legacyUrl=getIntent().getStringExtra("url");
        if(plan.isEmpty()&&!CatalogClient.http(legacyUrl)){finish();return;}
        position=Math.max(0,getIntent().getLongExtra("position",0));
        if(state!=null){position=state.getLong("position",position);playWhenReady=state.getBoolean("playWhenReady",true);index=Math.max(0,Math.min(Math.max(0,plan.size()-1),state.getInt("index",0)));}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("title"));hide();
        FrameLayout root=new FrameLayout(this);view=new PlayerView(this);view.setUseController(true);view.setControllerShowTimeoutMs(6000);root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        banner=new TextView(this);banner.setTextSize(17);banner.setTextColor(0xffffffff);banner.setBackgroundColor(0xbf16212b);
        int pad=(int)(12*getResources().getDisplayMetrics().density);banner.setPadding(pad,pad,pad,pad);
        FrameLayout.LayoutParams l=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);l.topMargin=pad;root.addView(banner,l);setContentView(root);
    }
    private void hide(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    private String line(){return plan.isEmpty()?"直连":plan.get(index).film.site.name+" · "+plan.get(index).ep.flag+" ("+(index+1)+"/"+plan.size()+")";}
    private void remember(){
        if(player==null||plan.isEmpty()||player.getPlaybackState()==Player.STATE_IDLE)return;
        long p=player.getCurrentPosition(),d=player.getDuration();
        if(p>=1000){position=p;history.save(plan.get(index),position,d);}
    }
    private void releasePlayer(){
        handler.removeCallbacks(watchdog);
        if(player!=null){view.setPlayer(null);player.release();player=null;}
    }
    private void startCandidate(){
        if(!active||view==null)return;
        final int token=++generation;ended=false;releasePlayer();
        banner.setText("正在加载："+line());banner.setVisibility(View.VISIBLE);
        final Works.Choice target=plan.isEmpty()?null:plan.get(index);
        resolver.execute(()->{try{
            String url=target==null?legacyUrl:CatalogClient.playable(target.film.site,target.ep);
            runOnUiThread(()->{if(active&&token==generation)playUrl(url,token);});
        }catch(Exception e){runOnUiThread(()->{if(active&&token==generation)fallback("线路地址不可用");});}});
    }
    private void playUrl(String url,int token){
        if(!CatalogClient.http(url)){fallback("无有效播放地址");return;}
        try{
            player=new ExoPlayer.Builder(this).build();view.setPlayer(player);
            player.addListener(new Player.Listener(){
                @Override public void onPlayerError(PlaybackException error){
                    if(active&&token==generation)fallback("播放失败："+error.getErrorCodeName());
                }
                @Override public void onPlaybackStateChanged(int state){
                    if(!active||token!=generation||player==null)return;
                    handler.removeCallbacks(watchdog);
                    if(state==Player.STATE_BUFFERING&&player.getPlayWhenReady())handler.postDelayed(watchdog,20000);
                    if(state==Player.STATE_READY){banner.setVisibility(View.GONE);}
                    if(state==Player.STATE_ENDED){ended=true;remember();banner.setText("本集播放完毕");banner.setVisibility(View.VISIBLE);}
                }
                @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
                    if(token!=generation||player==null)return;
                    handler.removeCallbacks(watchdog);if(ready&&player.getPlaybackState()==Player.STATE_BUFFERING)handler.postDelayed(watchdog,20000);
                }
            });
            player.setMediaItem(MediaItem.fromUri(url));if(position>0)player.seekTo(position);
            player.setPlayWhenReady(playWhenReady);player.prepare();view.requestFocus();view.showController();
        }catch(Exception e){fallback("无法启动播放器");}
    }
    private void fallback(String reason){
        if(!active)return;
        if(player!=null){remember();playWhenReady=player.getPlayWhenReady();}
        ++generation;releasePlayer();
        if(!plan.isEmpty()&&index+1<plan.size()){
            index++;Toast.makeText(this,reason+"，正在换同一集的其他线路",Toast.LENGTH_SHORT).show();startCandidate();return;
        }
        banner.setText(reason+" · 可用线路已尝试完");banner.setVisibility(View.VISIBLE);
        if(errorDialog!=null&&errorDialog.isShowing())return;
        errorDialog=new AlertDialog.Builder(this).setTitle("暂时无法播放").setMessage(reason+"。已尝试 "+(plan.isEmpty()?1:plan.size())+" 条同集线路。")
          .setPositiveButton("重试",(d,w)->{index=0;startCandidate();}).setNegativeButton("返回选集",(d,w)->finish()).create();errorDialog.show();
    }
    @Override protected void onStart(){super.onStart();active=true;if(view!=null){startCandidate();handler.postDelayed(tick,5000);}}
    @Override protected void onStop(){remember();active=false;++generation;handler.removeCallbacks(tick);handler.removeCallbacks(watchdog);if(player!=null)playWhenReady=player.getPlayWhenReady();releasePlayer();if(errorDialog!=null)errorDialog.dismiss();super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){remember();out.putLong("position",position);out.putBoolean("playWhenReady",player==null?playWhenReady:player.getPlayWhenReady());out.putInt("index",index);super.onSaveInstanceState(out);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hide();}
    @Override protected void onDestroy(){active=false;handler.removeCallbacksAndMessages(null);resolver.shutdownNow();releasePlayer();super.onDestroy();}
}
