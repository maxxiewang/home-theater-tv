package com.maxxiewang.hometheater.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import org.json.JSONArray;
import java.util.ArrayList;
import androidx.media3.ui.PlayerView;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Media3 player with bounded failover for the same episode only and local resume. */
public class PlayerActivity extends Activity {
    private ExoPlayer player;private PlayerView view;private TextView banner,titleBar,timeLabel,seekHint;
    private LinearLayout panel;private SeekBar progress;private Button playButton,prevButton,nextButton,lineButton;
    private long pendingSeek=-1;private boolean dragging=false,firstReady=false;private final java.util.HashSet<Integer> handledKeys=new java.util.HashSet<>();
    private final Runnable commitSeek=()->applySeek();private final Runnable hideControls=()->{if(player!=null&&player.getPlayWhenReady()&&!dragging&&pendingSeek<0)hidePanel();};
    private List<Works.Choice> plan=Collections.emptyList();private String legacyUrl="";
    private long position;private boolean playWhenReady=true,active=false,ended=false;
    private int index=0,generation=0;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService resolver=Executors.newSingleThreadExecutor();
    private HistoryStore history;private PlaybackPrefs prefs;
    private final List<List<Works.Choice>> queue=new ArrayList<>();private int episodeIndex=0,ticks=0;private boolean introApplied=false;
    private AlertDialog errorDialog,controlDialog;
    private final Runnable watchdog=()->{
        if(active&&player!=null&&player.getPlaybackState()==Player.STATE_BUFFERING&&player.getPlayWhenReady())fallback("缓冲超过20秒");
    };
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(!active)return;
        if(++ticks%5==0)remember();
        if(player!=null&&!ended&&player.isPlaying()&&!plan.isEmpty()){
            long d=player.getDuration(),p=player.getCurrentPosition();int outro=prefs.outro(Works.key(plan.get(index).film));
            if(outro>0&&d>(outro+prefs.intro(Works.key(plan.get(index).film))+30)*1000L&&p>1000&&d-p<=outro*1000L)finishEpisode(true);
        }
        updatePanel();handler.postDelayed(this,1000);
    }};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);history=new HistoryStore(this);prefs=new PlaybackPrefs(this);
        String raw=getIntent().getStringExtra("plan");
        if(raw!=null)try{plan=Works.deserializePlan(raw);}catch(Exception ignored){}
        try{String q=getIntent().getStringExtra("queue");if(q!=null){JSONArray a=new JSONArray(q);for(int i=0;i<Math.min(60,a.length());i++){List<Works.Choice> v=Works.deserializePlan(a.getJSONArray(i).toString());if(!v.isEmpty())queue.add(v);}}}catch(Exception ignored){}
        if(queue.isEmpty()&&!plan.isEmpty())queue.add(plan);
        if(!queue.isEmpty()){episodeIndex=state==null?0:Math.min(queue.size()-1,state.getInt("episodeIndex",0));plan=queue.get(episodeIndex);}
        legacyUrl=getIntent().getStringExtra("url");
        if(plan.isEmpty()&&!CatalogClient.http(legacyUrl)){finish();return;}
        position=Math.max(0,getIntent().getLongExtra("position",0));
        if(state!=null){position=state.getLong("position",position);playWhenReady=state.getBoolean("playWhenReady",true);index=Math.max(0,Math.min(Math.max(0,plan.size()-1),state.getInt("index",0)));introApplied=state.getBoolean("introApplied",false);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("title"));hide();
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);view=new PlayerView(this);view.setUseController(false);view.setResizeMode(prefs.resizeMode());if(view.getSubtitleView()!=null)view.getSubtitleView().setFractionalTextSize(prefs.subtitleSize());view.setFocusable(true);view.setFocusableInTouchMode(true);root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        view.setOnClickListener(v->showPanel(true));buildPanel(root);
        banner=new TextView(this);banner.setTextSize(17);banner.setTextColor(0xffffffff);banner.setBackgroundColor(0xbf16212b);
        int pad=(int)(12*getResources().getDisplayMetrics().density);banner.setPadding(pad,pad,pad,pad);
        FrameLayout.LayoutParams l=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);l.topMargin=pad;root.addView(banner,l);setContentView(root);view.requestFocus();
    }
    private void hide(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String text,int size){TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(Color.WHITE);return t;}
    private GradientDrawable bg(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(8));if(stroke!=0)d.setStroke(dp(3),stroke);return d;}
    private Button control(String text,View.OnClickListener action){
        Button b=new Button(this);b.setText(text);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setTextSize(15);b.setFocusable(true);b.setFocusableInTouchMode(true);
        StateListDrawable d=new StateListDrawable();d.addState(new int[]{android.R.attr.state_focused},bg(0xff315845,0xff7ad8ab));d.addState(new int[]{},bg(0xff263744,0));b.setBackground(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));b.setLayoutParams(lp);b.setOnClickListener(v->{action.onClick(v);showPanel(false);});return b;
    }
    private void buildPanel(FrameLayout root){
        titleBar=label("",20);titleBar.setPadding(dp(20),dp(12),dp(20),dp(12));titleBar.setBackgroundColor(0xb9000000);
        root.addView(titleBar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(22),dp(12),dp(22),dp(14));panel.setBackgroundColor(0xe7111921);
        timeLabel=label("--:-- / --:--",16);panel.addView(timeLabel);
        progress=new SeekBar(this);progress.setMax(TvSeek.SCALE);progress.setFocusable(true);progress.setFocusableInTouchMode(true);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff7ad8ab));progress.setThumbTintList(android.content.res.ColorStateList.valueOf(0xff7ad8ab));
        progress.setOnFocusChangeListener((v,f)->{progress.setBackground(f?bg(0xff192b32,0xff7ad8ab):null);if(f)keepPanel();});
        panel.addView(progress,new LinearLayout.LayoutParams(-1,dp(44)));
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;handler.removeCallbacks(hideControls);}
            public void onProgressChanged(SeekBar b,int value,boolean fromUser){if(!fromUser||player==null||!canSeek())return;pendingSeek=TvSeek.fromProgress(value,player.getDuration());updatePanel();if(!dragging){handler.removeCallbacks(commitSeek);handler.postDelayed(commitSeek,200);}}
            public void onStopTrackingTouch(SeekBar b){dragging=false;applySeek();}
        });
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);buttons.setGravity(Gravity.CENTER);
        prevButton=control("上一集",v->moveEpisode(-1));buttons.addView(prevButton);
        buttons.addView(control("后退 10 秒",v->{shift(-10000);applySeek();}));
        playButton=control("暂停",v->togglePlay());buttons.addView(playButton);
        buttons.addView(control("快进 10 秒",v->{shift(10000);applySeek();}));
        nextButton=control("下一集",v->moveEpisode(1));buttons.addView(nextButton);
        lineButton=control("播放线路",v->chooseLine());buttons.addView(lineButton);buttons.addView(control("播放设置",v->showPlaybackSettings()));panel.addView(buttons);
        seekHint=label("遥控器：左右键快退/快进（长按加速） · 确认键播放/暂停 · 上下键显示/选择控制 · 返回隐藏控制栏",13);seekHint.setTextColor(0xffbdd0d9);panel.addView(seekHint);
        root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        panel.setVisibility(View.GONE);titleBar.setVisibility(View.GONE);
    }
    private boolean canSeek(){return player!=null&&player.getDuration()>0&&player.isCurrentMediaItemSeekable();}
    private boolean panelVisible(){return panel!=null&&panel.getVisibility()==View.VISIBLE;}
    private void showPanel(boolean focus){if(panel==null)return;panel.setVisibility(View.VISIBLE);titleBar.setVisibility(View.VISIBLE);updatePanel();if(focus){if(progress.isEnabled())progress.requestFocus();else playButton.requestFocus();}keepPanel();}
    private void keepPanel(){handler.removeCallbacks(hideControls);if(player!=null&&player.getPlayWhenReady()&&!dragging)handler.postDelayed(hideControls,6000);}
    private void hidePanel(){if(panel==null)return;handler.removeCallbacks(hideControls);panel.setVisibility(View.GONE);titleBar.setVisibility(View.GONE);view.requestFocus();}
    private void updatePanel(){
        if(panel==null)return;long d=player==null?-1:player.getDuration(),current=player==null?position:player.getCurrentPosition();
        long display=pendingSeek>=0?pendingSeek:current;
        String title=plan.isEmpty()?getIntent().getStringExtra("title"):plan.get(index).film.title+" · "+plan.get(index).ep.name;
        titleBar.setText((title==null?"正在播放":title)+"   |   "+line());
        timeLabel.setText(TvSeek.time(display)+" / "+TvSeek.time(d)+(pendingSeek>=0?"   正在定位":""));
        progress.setEnabled(canSeek());if(!dragging)progress.setProgress(TvSeek.toProgress(display,d));
        progress.setSecondaryProgress(TvSeek.toProgress(player==null?0:player.getBufferedPosition(),d));
        playButton.setText(player!=null&&player.getPlayWhenReady()?"暂停":"播放");playButton.setEnabled(player!=null);
        nextButton.setEnabled(episodeIndex+1<queue.size());prevButton.setEnabled(episodeIndex>0);lineButton.setEnabled(plan.size()>1);
    }
    private void shift(long delta){if(!canSeek()){if(player!=null)Toast.makeText(this,"当前线路暂不支持定位",Toast.LENGTH_SHORT).show();return;}
        long from=pendingSeek>=0?pendingSeek:player.getCurrentPosition();pendingSeek=TvSeek.shift(from,delta,player.getDuration());updatePanel();handler.removeCallbacks(commitSeek);handler.postDelayed(commitSeek,250);keepPanel();}
    private void applySeek(){handler.removeCallbacks(commitSeek);long target=pendingSeek;pendingSeek=-1;if(target>=0&&canSeek()){player.seekTo(target);position=target;}updatePanel();keepPanel();}
    private void togglePlay(){if(player==null)return;if(ended){ended=false;player.seekTo(0);}player.setPlayWhenReady(!player.getPlayWhenReady());playWhenReady=player.getPlayWhenReady();updatePanel();keepPanel();}
    private void moveEpisode(int delta){int n=episodeIndex+delta;if(n<0||n>=queue.size())return;remember();episodeIndex=n;plan=queue.get(n);index=0;position=0;introApplied=false;playWhenReady=true;startCandidate();}
    private void chooseLine(){
        if(plan.size()<2)return;String[] labels=new String[plan.size()];
        for(int i=0;i<plan.size();i++){Works.Choice c=plan.get(i);labels[i]=c.film.site.name+" · "+c.ep.flag;}
        showChoice("选择同集播放线路",labels,index,n->{if(n==index)return;remember();if(player!=null)playWhenReady=player.getPlayWhenReady();index=n;startCandidate();});
    }
    private interface ChoiceAction {void select(int index);}
    private void showChoice(String title,String[] labels,int checked,ChoiceAction action){
        if(controlDialog!=null&&controlDialog.isShowing())controlDialog.dismiss();
        handler.removeCallbacks(hideControls);
        controlDialog=new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(labels,checked,(d,n)->{d.dismiss();action.select(n);}).setNegativeButton("返回",null).create();
        controlDialog.setOnDismissListener(d->keepPanel());controlDialog.show();
    }
    private void showPlaybackSettings(){
        if(player==null)return;
        showChoice("播放设置",new String[]{"清晰度","音轨","字幕轨","字幕大小","播放倍速","画面比例"},-1,n->{
            if(n==0)chooseTrack(C.TRACK_TYPE_VIDEO);else if(n==1)chooseTrack(C.TRACK_TYPE_AUDIO);else if(n==2)chooseTrack(C.TRACK_TYPE_TEXT);else if(n==3)chooseSubtitleSize();else if(n==4)chooseSpeed();else chooseResize();
        });
    }
    private void chooseSpeed(){
        float[] speeds={.5f,.75f,1f,1.25f,1.5f,2f};String[] labels={"0.5×","0.75×","正常 1×","1.25×","1.5×","2×"};int current=-1;
        for(int i=0;i<speeds.length;i++)if(Math.abs(prefs.speed()-speeds[i])<.01)current=i;
        showChoice("播放倍速",labels,current,n->{prefs.setSpeed(speeds[n]);if(player!=null)player.setPlaybackSpeed(speeds[n]);});
    }
    private void chooseResize(){
        int[] modes={AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FILL};
        String[] labels={"原始比例 · 完整画面","等比放大 · 可能裁剪","铺满屏幕 · 可能拉伸"};int current=0;
        for(int i=0;i<modes.length;i++)if(view.getResizeMode()==modes[i])current=i;
        showChoice("画面比例",labels,current,n->{prefs.setResizeMode(modes[n]);view.setResizeMode(modes[n]);});
    }
    private void chooseSubtitleSize(){
        float[] sizes={.043f,.0533f,.070f};String[] labels={"小","正常","大"};int current=1;
        for(int i=0;i<sizes.length;i++)if(Math.abs(prefs.subtitleSize()-sizes[i])<.001)current=i;
        showChoice("字幕大小",labels,current,n->{prefs.setSubtitleSize(sizes[n]);if(view.getSubtitleView()!=null)view.getSubtitleView().setFractionalTextSize(sizes[n]);});
    }
    private static final class TrackPick{
        final Tracks.Group group;final int index;final boolean off;
        TrackPick(Tracks.Group group,int index,boolean off){this.group=group;this.index=index;this.off=off;}
    }
    private void chooseTrack(int type){
        final ExoPlayer activePlayer=player;if(activePlayer==null)return;
        List<String> labels=new ArrayList<>();List<TrackPick> options=new ArrayList<>();
        labels.add(type==C.TRACK_TYPE_VIDEO?"自动（按网络自适应）":"自动");options.add(new TrackPick(null,-1,false));
        if(type==C.TRACK_TYPE_TEXT){labels.add("关闭字幕");options.add(new TrackPick(null,-1,true));}
        int checked=type==C.TRACK_TYPE_TEXT&&activePlayer.getTrackSelectionParameters().disabledTrackTypes.contains(type)?1:0;
        for(Tracks.Group g:activePlayer.getCurrentTracks().getGroups())if(g.getType()==type)for(int i=0;i<g.length;i++){
            if(!g.isTrackSupported(i))continue;Format f=g.getTrackFormat(i);
            String label=type==C.TRACK_TYPE_VIDEO?TvTrackLabels.video(f.width,f.height,f.averageBitrate>0?f.averageBitrate:f.peakBitrate,f.codecs):type==C.TRACK_TYPE_AUDIO?TvTrackLabels.audio(f.language,f.channelCount,f.label):TvTrackLabels.audio(f.language,0,f.label);
            labels.add(label);options.add(new TrackPick(g,i,false));
            if(g.isTrackSelected(i)&&activePlayer.getTrackSelectionParameters().overrides.containsKey(g.getMediaTrackGroup()))checked=options.size()-1;
        }
        if(options.size()==(type==C.TRACK_TYPE_TEXT?2:1)){Toast.makeText(this,"当前线路没有可选的"+(type==C.TRACK_TYPE_VIDEO?"清晰度":type==C.TRACK_TYPE_AUDIO?"音轨":"字幕"),Toast.LENGTH_LONG).show();}
        showChoice(type==C.TRACK_TYPE_VIDEO?"清晰度（源实际提供）":type==C.TRACK_TYPE_AUDIO?"切换音轨":"切换字幕",labels.toArray(new String[0]),checked,n->{
            if(activePlayer!=player||player==null)return;TrackPick pick=options.get(n);
            TrackSelectionParameters.Builder b=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,pick.off);
            if(pick.group!=null)b.setOverrideForType(new TrackSelectionOverride(pick.group.getMediaTrackGroup(),pick.index));player.setTrackSelectionParameters(b.build());
        });
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if((errorDialog!=null&&errorDialog.isShowing())||(controlDialog!=null&&controlDialog.isShowing()))return super.dispatchKeyEvent(e);
        int k=e.getKeyCode();boolean lr=k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean mediaSeek=k==KeyEvent.KEYCODE_MEDIA_REWIND||k==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        boolean center=k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean arrows=k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN;
        if(e.getAction()==KeyEvent.ACTION_UP&&handledKeys.remove(k)){if(lr||mediaSeek)applySeek();return true;}
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return super.dispatchKeyEvent(e);
        boolean hidden=!panelVisible(),barFocus=getCurrentFocus()==progress;
        if(mediaSeek||(lr&&(hidden||barFocus||getCurrentFocus()==view||handledKeys.contains(k)))){
            showPanel(hidden);shift((k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_MEDIA_REWIND?-1:1)*TvSeek.step(e.getRepeatCount()));handledKeys.add(k);return true;
        }
        if((center&&(hidden||barFocus||getCurrentFocus()==view||handledKeys.contains(k)))||k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_PAUSE){
            if(e.getRepeatCount()==0){showPanel(hidden);if(player!=null){if(k==KeyEvent.KEYCODE_MEDIA_PLAY)player.play();else if(k==KeyEvent.KEYCODE_MEDIA_PAUSE)player.pause();else togglePlay();}}handledKeys.add(k);return true;
        }
        if(arrows&&hidden){showPanel(true);handledKeys.add(k);return true;}
        if(k==KeyEvent.KEYCODE_MEDIA_NEXT||k==KeyEvent.KEYCODE_MEDIA_PREVIOUS){if(e.getRepeatCount()==0)moveEpisode(k==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1);handledKeys.add(k);return true;}
        if(lr||arrows||center)keepPanel();return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){if(panelVisible()){hidePanel();return;}super.onBackPressed();}
    private String line(){return plan.isEmpty()?"直连":plan.get(index).film.site.name+" · "+plan.get(index).ep.flag+" ("+(index+1)+"/"+plan.size()+")";}
    private void remember(){
        if(player==null||plan.isEmpty()||ended||player.getPlaybackState()==Player.STATE_IDLE)return;
        long p=player.getCurrentPosition(),d=player.getDuration();
        if(p>=1000){position=p;history.save(plan.get(index),position,d);}
    }
    private void releasePlayer(){
        handler.removeCallbacks(watchdog);handler.removeCallbacks(commitSeek);pendingSeek=-1;dragging=false;firstReady=false;handledKeys.clear();
        if(player!=null){view.setPlayer(null);player.release();player=null;}
    }
    private void startCandidate(){
        if(!active||view==null)return;
        final int token=++generation;ended=false;releasePlayer();
        banner.setText("正在加载："+line());banner.setVisibility(View.VISIBLE);updatePanel();
        final Works.Choice target=plan.isEmpty()?null:plan.get(index);
        resolver.execute(()->{try{
            CatalogClient.Playback media=target==null?new CatalogClient.Playback(legacyUrl,Collections.emptyMap()):CatalogClient.resolvePlayback(target.film.site,target.ep);
            runOnUiThread(()->{if(active&&token==generation)playUrl(media,token);});
        }catch(Exception e){runOnUiThread(()->{if(active&&token==generation)fallback("线路地址不可用");});}});
    }
    private void playUrl(CatalogClient.Playback media,int token){
        String url=media.url;
        if(!CatalogClient.http(url)){fallback("无有效播放地址");return;}
        try{
            DefaultHttpDataSource.Factory dataSource=new DefaultHttpDataSource.Factory().setDefaultRequestProperties(media.headers);
            player=new ExoPlayer.Builder(this,new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new DefaultMediaSourceFactory(dataSource)).build();view.setPlayer(player);player.setPlaybackSpeed(prefs.speed());
            player.addListener(new Player.Listener(){
                @Override public void onPlayerError(PlaybackException error){
                    if(active&&token==generation)fallback("播放失败："+error.getErrorCodeName());
                }
                @Override public void onPlaybackStateChanged(int state){
                    if(!active||token!=generation||player==null)return;
                    handler.removeCallbacks(watchdog);
                    if(state==Player.STATE_BUFFERING&&player.getPlayWhenReady())handler.postDelayed(watchdog,20000);
                    if(state==Player.STATE_READY){
                        banner.setVisibility(View.GONE);updatePanel();if(!firstReady){firstReady=true;if(panelVisible()&&getCurrentFocus()==playButton&&progress.isEnabled())progress.requestFocus();}keepPanel();
                        if(!introApplied&&!plan.isEmpty()){introApplied=true;int intro=prefs.intro(Works.key(plan.get(index).film));long d=player.getDuration();
                            if(intro>0&&position<1000&&d>(intro+30)*1000L)player.seekTo(intro*1000L);
                        }
                    }
                    if(state==Player.STATE_ENDED)finishEpisode(false);
                }
                @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
                    if(token!=generation||player==null)return;
                    handler.removeCallbacks(watchdog);if(ready&&player.getPlaybackState()==Player.STATE_BUFFERING)handler.postDelayed(watchdog,20000);updatePanel();keepPanel();
                }
            });
            MediaItem.Builder item=new MediaItem.Builder().setUri(url);if(!media.mime.isEmpty())item.setMimeType(media.mime);player.setMediaItem(item.build());if(position>0)player.seekTo(position);
            player.setPlayWhenReady(playWhenReady);player.prepare();showPanel(true);
        }catch(Exception e){fallback("无法启动播放器");}
    }
    private void finishEpisode(boolean skippedOutro){
        if(ended||!active||player==null)return;ended=true;
        if(!plan.isEmpty()){long d=player.getDuration();if(d>1000){position=d;history.save(plan.get(index),d,d);}}
        if(prefs.autoNext()&&episodeIndex+1<queue.size()){
            int token=generation;handler.post(()->{if(active&&token==generation){episodeIndex++;plan=queue.get(episodeIndex);index=0;position=0;introApplied=false;playWhenReady=true;startCandidate();}});
        }else{player.pause();banner.setText(skippedOutro?"已跳过片尾":"本集播放完毕");banner.setVisibility(View.VISIBLE);showPanel(true);}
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
    @Override protected void onStart(){super.onStart();active=true;if(view!=null){startCandidate();handler.postDelayed(tick,1000);}}
    @Override protected void onStop(){remember();active=false;++generation;handler.removeCallbacks(tick);handler.removeCallbacks(watchdog);handler.removeCallbacks(hideControls);if(player!=null)playWhenReady=player.getPlayWhenReady();releasePlayer();if(errorDialog!=null)errorDialog.dismiss();if(controlDialog!=null)controlDialog.dismiss();super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){remember();out.putLong("position",position);out.putBoolean("playWhenReady",player==null?playWhenReady:player.getPlayWhenReady());out.putInt("index",index);out.putInt("episodeIndex",episodeIndex);out.putBoolean("introApplied",introApplied);super.onSaveInstanceState(out);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hide();}
    @Override protected void onDestroy(){active=false;handler.removeCallbacksAndMessages(null);resolver.shutdownNow();releasePlayer();super.onDestroy();}
}
