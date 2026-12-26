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
import java.util.List;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Optional platform decoder fallback (Media3 is the recommended client). */
public class PlayerActivity extends Activity {
    private VideoView video;private int position,index,serial;private boolean active=false,resume=true;
    private String url;private List<Works.Choice> plan=Collections.emptyList();private HistoryStore history;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);history=new HistoryStore(this);url=getIntent().getStringExtra("url");
        try{String raw=getIntent().getStringExtra("plan");if(raw!=null)plan=Works.deserializePlan(raw);}catch(Exception ignored){}
        if(plan.isEmpty()&&!CatalogClient.http(url)){finish();return;}
        position=(int)Math.min(Integer.MAX_VALUE,Math.max(0,getIntent().getLongExtra("position",0)));
        if(state!=null){position=state.getInt("position",position);resume=state.getBoolean("resume",true);index=state.getInt("index",0);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);setTitle(getIntent().getStringExtra("title"));
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);video=new VideoView(this);
        frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));setContentView(frame);
        MediaController controller=new MediaController(this);controller.setAnchorView(video);video.setMediaController(controller);
        video.setOnPreparedListener(mp->{video.seekTo(position);if(resume)video.start();else controller.show(5000);});
        video.setOnErrorListener((mp,what,extra)->{switchLine();return true;});
        video.setFocusable(true);video.requestFocus();video.setOnClickListener(v->controller.show(5000));hide();
    }
    private void remember(){if(video!=null&&!plan.isEmpty()&&video.getCurrentPosition()>1000){position=video.getCurrentPosition();history.save(plan.get(index),position,video.getDuration());}}
    private void startLine(){if(!active)return;int token=++serial;io.execute(()->{
        try{String media=plan.isEmpty()?url:CatalogClient.playable(plan.get(index).film.site,plan.get(index).ep);
          runOnUiThread(()->{if(active&&serial==token)video.setVideoPath(media);});}
        catch(Exception e){runOnUiThread(()->{if(active&&serial==token)switchLine();});}
    });}
    private void switchLine(){remember();if(index+1<plan.size()){index++;Toast.makeText(this,"更换同集线路",Toast.LENGTH_SHORT).show();startLine();}
        else Toast.makeText(this,"没有可用播放线路，请返回选集页",Toast.LENGTH_LONG).show();}
    @Override protected void onStart(){super.onStart();active=true;startLine();}
    @Override protected void onStop(){remember();active=false;serial++;if(video!=null){resume=video.isPlaying();video.stopPlayback();}super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){remember();out.putInt("position",position);out.putBoolean("resume",resume);out.putInt("index",index);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){io.shutdownNow();super.onDestroy();}
    private void hide(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hide();}
}
