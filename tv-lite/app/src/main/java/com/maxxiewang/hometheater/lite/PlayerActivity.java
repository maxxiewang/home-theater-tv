package com.maxxiewang.hometheater.lite;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends Activity {
    private ExoPlayer player;private PlayerView view;private String url;private long position;private boolean playWhenReady=true;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        url=getIntent().getStringExtra("url");
        if(!CatalogClient.http(url)){finish();return;}
        if(state!=null){position=state.getLong("position");playWhenReady=state.getBoolean("playWhenReady",true);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("title"));hide();
        view=new PlayerView(this);view.setUseController(true);view.setControllerShowTimeoutMs(6000);setContentView(view);
    }
    private void hide(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    private void init(){
        if(view==null||player!=null)return;
        player=new ExoPlayer.Builder(this).build();view.setPlayer(player);
        player.addListener(new Player.Listener(){
            @Override public void onPlayerError(PlaybackException error){
                Toast.makeText(PlayerActivity.this,"播放失败："+error.getErrorCodeName(),Toast.LENGTH_LONG).show();
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));player.seekTo(position);player.setPlayWhenReady(playWhenReady);player.prepare();
        view.requestFocus();view.showController();
    }
    @Override protected void onStart(){super.onStart();if(url!=null)init();}
    @Override protected void onStop(){if(player!=null){position=player.getCurrentPosition();playWhenReady=player.getPlayWhenReady();view.setPlayer(null);player.release();player=null;}super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){out.putLong("position",player==null?position:player.getCurrentPosition());out.putBoolean("playWhenReady",player==null?playWhenReady:player.getPlayWhenReady());super.onSaveInstanceState(out);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hide();}
}
