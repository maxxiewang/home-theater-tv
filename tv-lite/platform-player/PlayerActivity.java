package com.maxxiewang.hometheater.lite;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.Toast;
import android.widget.VideoView;

/** Android-platform playback fallback; build without any external player libraries. */
public class PlayerActivity extends Activity {
    private VideoView video;private int position;private boolean resume=true;private String url;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        url=getIntent().getStringExtra("url");
        if(!CatalogClient.http(url)){finish();return;}
        if(state!=null){position=state.getInt("position");resume=state.getBoolean("resume",true);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("title"));
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);
        video=new VideoView(this);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);
        frame.addView(video,p);setContentView(frame);
        MediaController controller=new MediaController(this);
        controller.setAnchorView(video);video.setMediaController(controller);
        video.setOnPreparedListener(mp->{video.seekTo(position);if(resume)video.start();else controller.show(5000);});
        video.setOnErrorListener((mp,what,extra)->{Toast.makeText(this,"设备无法播放此媒体（"+what+"/"+extra+"）",Toast.LENGTH_LONG).show();return true;});
        video.setFocusable(true);video.requestFocus();video.setOnClickListener(v->controller.show(5000));hide();
    }
    @Override protected void onStart(){super.onStart();if(video!=null)video.setVideoPath(url);}
    @Override protected void onStop(){if(video!=null){position=video.getCurrentPosition();resume=video.isPlaying();video.stopPlayback();}super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("position",video==null?position:video.getCurrentPosition());out.putBoolean("resume",video==null?resume:video.isPlaying());super.onSaveInstanceState(out);}
    private void hide(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hide();}
}
