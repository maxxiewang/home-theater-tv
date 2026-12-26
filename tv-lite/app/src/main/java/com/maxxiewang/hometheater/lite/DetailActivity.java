package com.maxxiewang.hometheater.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One work, multiple source/line groups, local progress and explicit episode selection. */
public class DetailActivity extends Activity {
    private static final int BG=0xff101014, FG=0xfff4f4f5, ACCENT=0xffef454a;
    private final ExecutorService io=Executors.newFixedThreadPool(5);
    private final ExecutorService imageIo=Executors.newSingleThreadExecutor();
    private final List<Line> lines=new ArrayList<>();
    private final Set<String> requested=new HashSet<>();
    private final List<CatalogClient.Site> configured=new ArrayList<>();
    private Works.Work work;private HistoryStore history;private HistoryStore.Entry resume;private Favorites favorites;private PlaybackPrefs prefs;private Button favoriteButton;
    private TextView title,info,status,lineLabel;private ImageView poster;
    private LinearLayout lineButtons;private GridLayout episodeGrid;private Button resumeButton,moreButton,playButton;
    private Line selected;private int pending=0,checked=0,failed=0,discovering=0;
    private boolean closed=false,userSelected=false;
    static final class Line{
        final String label;final CatalogClient.Film source;final List<CatalogClient.Episode> episodes=new ArrayList<>();
        Line(String label,CatalogClient.Film source){this.label=label;this.source=source;}
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);history=new HistoryStore(this);favorites=new Favorites(this);prefs=new PlaybackPrefs(this);
        try{
            work=Works.readWork(getIntent().getStringExtra("work"));
            String raw=getIntent().getStringExtra("sites");if(raw!=null){JSONArray a=new JSONArray(raw);for(int i=0;i<Math.min(a.length(),40);i++)configured.add(Works.site(a.getJSONObject(i)));}
        }catch(Exception e){finish();return;}
        resume=history.find(work.key);
        LinearLayout root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(22),dp(12),dp(22),dp(8));
        LinearLayout nav=horizontal();Button back=button("返回",v->finish());nav.addView(back);TextView crumb=text("小迪影视   /   详情",15);crumb.setTextColor(0xffb3b3be);nav.addView(crumb);root.addView(nav);
        ScrollView detailScroll=new ScrollView(this);detailScroll.setVerticalScrollBarEnabled(false);LinearLayout content=vertical();content.setPadding(0,0,0,dp(12));detailScroll.addView(content);root.addView(detailScroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout summary=horizontal();summary.setGravity(Gravity.TOP);summary.setBackground(background(0xff19191f,0));
        LinearLayout copy=vertical();copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(dp(20),dp(9),dp(10),dp(9));
        CatalogClient.Film primary=work.primary();TextView category=text(primary.category.isEmpty()?"精选影视":primary.category,13);category.setTextColor(ACCENT);copy.addView(category);
        title=text(primary.title,30);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(title);
        info=text(work.subtitle()+"\n正在获取简介和线路…",15);info.setTextColor(0xffc9c9d1);info.setMaxLines(5);info.setEllipsize(android.text.TextUtils.TruncateAt.END);info.setPadding(0,dp(6),dp(4),dp(6));copy.addView(info);
        LinearLayout actions=horizontal();playButton=button("▶ 播放",v->startFirst());playButton.setEnabled(false);actions.addView(playButton);
        resumeButton=button("继续观看",v->resume());resumeButton.setEnabled(resume!=null&&!resume.finished());actions.addView(resumeButton);
        favoriteButton=button(favorites.get(work.key)==null?"＋ 收藏":"已收藏",v->toggleFavorite());actions.addView(favoriteButton);copy.addView(actions);
        LinearLayout secondary=horizontal();moreButton=button("找更多片源",v->discover());moreButton.setEnabled(!configured.isEmpty());secondary.addView(moreButton);
        secondary.addView(button("播放设置",v->playbackSettings()));secondary.addView(button("简介",v->new AlertDialog.Builder(this).setTitle(work.primary().title).setMessage(info.getText()).setPositiveButton("关闭",null).show()));copy.addView(secondary);
        summary.addView(copy,new LinearLayout.LayoutParams(0,-1,1.8f));
        FrameLayout art=new FrameLayout(this);poster=new ImageView(this);poster.setImageResource(R.drawable.logo);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);art.addView(poster,new FrameLayout.LayoutParams(-1,-1));
        View gradient=new View(this);gradient.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff19191f,0x0019191f}));art.addView(gradient,new FrameLayout.LayoutParams(dp(50),-1,Gravity.LEFT));summary.addView(art,new LinearLayout.LayoutParams(0,-1,1));
        content.addView(summary,new LinearLayout.LayoutParams(-1,dp(Math.max(240,Math.min(310,getResources().getConfiguration().screenHeightDp*0.58f)))));
        TextView heading=text("播放线路",20);heading.setTypeface(null,Typeface.BOLD);heading.setPadding(dp(4),dp(17),0,dp(3));content.addView(heading);
        status=text("正在获取各来源的详情…",13);status.setTextColor(0xffa7a7b1);content.addView(status);
        HorizontalScrollView lineScroll=new HorizontalScrollView(this);lineScroll.setHorizontalScrollBarEnabled(false);lineButtons=horizontal();lineScroll.addView(lineButtons);content.addView(lineScroll,new LinearLayout.LayoutParams(-1,dp(50)));
        lineLabel=text("选择一条线路",16);lineLabel.setPadding(dp(5),dp(8),0,dp(3));lineLabel.setTextColor(FG);content.addView(lineLabel);
        episodeGrid=new GridLayout(this);episodeGrid.setColumnCount(columns());content.addView(episodeGrid,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);back.requestFocus();
        loadPoster(work.poster());for(CatalogClient.Film f:new ArrayList<>(work.films))request(f);
    }
    private int columns(){return getResources().getConfiguration().screenWidthDp>=800?6:4;}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView text(String s,float size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(FG);return t;}
    private GradientDrawable background(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(7));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    private Button button(String label,View.OnClickListener listener){
        Button b=new Button(this);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setTextColor(FG);b.setFocusable(true);b.setFocusableInTouchMode(true);b.setPadding(dp(10),0,dp(10),0);
        StateListDrawable states=new StateListDrawable();states.addState(new int[]{android.R.attr.state_focused},background(0xff42424b,0xfff4f4f5));states.addState(new int[]{android.R.attr.state_pressed},background(0xff42424b,0xfff4f4f5));states.addState(new int[]{android.R.attr.state_selected},background(0xff3b2228,ACCENT));states.addState(new int[]{},background(0xff24242b,0));b.setBackground(states);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(40));p.setMargins(dp(3),dp(3),dp(3),dp(3));b.setLayoutParams(p);b.setOnClickListener(listener);return b;
    }
    private void loadPoster(String url){
        if(url.isEmpty())return;
        imageIo.execute(()->{try{
            byte[] data=CatalogClient.bytes(url,3*1024*1024);
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);
            o.inSampleSize=1;while(o.outWidth/o.inSampleSize>480||o.outHeight/o.inSampleSize>720)o.inSampleSize*=2;
            o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);
            if(b!=null)runOnUiThread(()->{if(!closed)poster.setImageBitmap(b);});
        }catch(Exception ignored){}});
    }
    private void request(CatalogClient.Film summary){
        String key=summary.site.key+"|"+summary.id;if(requested.size()>=30||!requested.add(key))return;
        pending++;refreshStatus();
        io.execute(()->{
            try{
                CatalogClient.Film detail=CatalogClient.detail(summary);
                if(!detail.id.equals(summary.id))throw new java.io.IOException("详情作品不匹配");
                List<CatalogClient.Episode> eps=CatalogClient.episodes(detail);
                runOnUiThread(()->{if(!closed){checked++;pending--;if(eps.isEmpty())failed++;else addLines(summary,detail,eps);refreshStatus();}});
            }catch(Exception e){runOnUiThread(()->{if(!closed){checked++;pending--;failed++;refreshStatus();}});}
        });
    }
    private void addLines(CatalogClient.Film summary,CatalogClient.Film detail,List<CatalogClient.Episode> eps){
        if(!detail.description.isEmpty()&&info.getText().toString().contains("正在获取简介"))
            info.setText(work.subtitle()+"\n"+android.text.Html.fromHtml(detail.description,android.text.Html.FROM_HTML_MODE_LEGACY));
        if(work.poster().isEmpty()&&!detail.pic.isEmpty())loadPoster(detail.pic);
        Map<String,Line> batch=new LinkedHashMap<>();for(CatalogClient.Episode ep:eps){
            String flag=ep.flag.isEmpty()?"默认":ep.flag;
            if(!batch.containsKey(flag))batch.put(flag,new Line(summary.site.name+" · "+flag,summary));if(batch.get(flag).episodes.size()<1000)batch.get(flag).episodes.add(ep);
        }
        for(Line line:batch.values()){
            lines.add(line);Button b=button(line.label,v->{userSelected=true;select(line);});b.setTag(line);lineButtons.addView(b);
            if(selected==null)select(line);
            else if(!userSelected&&resume!=null&&summary.site.key.equals(resume.siteKey)&&summary.id.equals(resume.id)&&contains(line,resume.episode))select(line);
        }
        Favorites.Entry tracked=favorites.get(work.key);
        if(tracked!=null&&tracked.siteKey.equals(summary.site.key)&&tracked.id.equals(summary.id)&&episodeCount(summary)>tracked.count)favorites.put(summary,episodeCount(summary));
    }
    private boolean contains(Line l,String ep){for(CatalogClient.Episode e:l.episodes)if(Works.episodeKey(e.name).equals(Works.episodeKey(ep)))return true;return false;}
    private void refreshStatus(){
        status.setText("来源 "+checked+"/"+(checked+pending)+" 已返回 · "+lines.size()+" 条线路"+(failed>0?" · "+failed+" 个来源无可用详情":"")+(discovering>0?" · 正在搜索其他来源…":""));
        if(pending==0&&discovering==0&&lines.isEmpty())lineLabel.setText("没有直连线路，可尝试搜索其他来源或更换配置。");
    }
    private void select(Line line){
        selected=line;playButton.setEnabled(!line.episodes.isEmpty());for(int i=0;i<lineButtons.getChildCount();i++){View v=lineButtons.getChildAt(i);v.setSelected(v.getTag()==line);}
        episodeGrid.removeAllViews();lineLabel.setText(line.label+" · "+line.episodes.size()+" 个播放选项");
        int width=Math.max(dp(85),(getResources().getDisplayMetrics().widthPixels-dp(40+6*columns()))/columns());
        for(CatalogClient.Episode ep:line.episodes){
            boolean seen=resume!=null&&Works.episodeKey(resume.episode).equals(Works.episodeKey(ep.name));
            Button b=button(ep.name+(seen&&!resume.finished()?" ↻":""),v->play(line,ep));b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width;p.height=dp(40);p.setMargins(dp(3),dp(3),dp(3),dp(3));b.setLayoutParams(p);episodeGrid.addView(b);
        }
    }
    private void startFirst(){
        if(selected==null||selected.episodes.isEmpty()){Toast.makeText(this,"正在加载线路",Toast.LENGTH_SHORT).show();return;}
        // Use the earliest known episode when labels can be ordered; otherwise keep source order.
        CatalogClient.Episode first=selected.episodes.get(0);long best=Works.episodeOrder(first);
        if(best>0)for(CatalogClient.Episode e:selected.episodes){long order=Works.episodeOrder(e);if(order>0&&order<best){best=order;first=e;}}
        play(selected,first);
    }
    private void resume(){
        if(resume==null||resume.finished())return;
        Line fallback=null;CatalogClient.Episode chosen=null;
        for(Line l:lines)for(CatalogClient.Episode ep:l.episodes)if(Works.episodeKey(ep.name).equals(Works.episodeKey(resume.episode))){
            if(fallback==null){fallback=l;chosen=ep;}
            if(l.source.site.key.equals(resume.siteKey)&&l.source.id.equals(resume.id)){play(l,ep);return;}
        }
        if(fallback!=null){play(fallback,chosen);return;}Toast.makeText(this,"上次观看的集数尚未找到",Toast.LENGTH_SHORT).show();
    }
    private int episodeCount(CatalogClient.Film f){int n=0;for(Line l:lines)if(l.source.site.key.equals(f.site.key)&&l.source.id.equals(f.id))n=Math.max(n,l.episodes.size());return n;}
    private void toggleFavorite(){
        if(favorites.get(work.key)!=null){favorites.remove(work.key);favoriteButton.setText("＋ 收藏");Toast.makeText(this,"已取消收藏",Toast.LENGTH_SHORT).show();}
        else {CatalogClient.Film f=selected==null?work.primary():selected.source;favorites.put(f,episodeCount(f));favoriteButton.setText("已收藏");Toast.makeText(this,"已收藏，可在首页查看更新",Toast.LENGTH_SHORT).show();}
    }
    private void playbackSettings(){
        LinearLayout body=vertical();body.setPadding(dp(20),0,dp(20),0);
        android.widget.CheckBox next=new android.widget.CheckBox(this);next.setText("自动连播下一集");next.setChecked(prefs.autoNext());
        android.widget.EditText intro=new android.widget.EditText(this);intro.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);intro.setHint("片头跳过秒数（本剧）");intro.setText(String.valueOf(prefs.intro(work.key)));
        android.widget.EditText outro=new android.widget.EditText(this);outro.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);outro.setHint("片尾跳过秒数（本剧）");outro.setText(String.valueOf(prefs.outro(work.key)));
        android.widget.Spinner speed=new android.widget.Spinner(this);String[] labels={"0.75×","1×","1.25×","1.5×","2×"};float[] values={.75f,1f,1.25f,1.5f,2f};
        speed.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));int current=1;for(int i=0;i<values.length;i++)if(values[i]==prefs.speed())current=i;speed.setSelection(current);
        body.addView(next);body.addView(text("片头秒数（0表示不跳过）",14));body.addView(intro);body.addView(text("片尾秒数（0表示不跳过）",14));body.addView(outro);body.addView(text("播放速度",14));body.addView(speed);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("播放设置 · "+work.primary().title).setView(body).setPositiveButton("保存",null).setNegativeButton("取消",null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            int a=Integer.parseInt(intro.getText().toString().trim()),b=Integer.parseInt(outro.getText().toString().trim());if(a<0||a>300||b<0||b>300)throw new IllegalArgumentException();
            prefs.save(work.key,next.isChecked(),a,b,values[speed.getSelectedItemPosition()]);dlg.dismiss();Toast.makeText(this,"播放设置已保存",Toast.LENGTH_SHORT).show();
        }catch(Exception e){intro.setError("请输入 0–300 秒");}}));dlg.show();
    }
    private void play(Line line,CatalogClient.Episode ep){
        Works.Choice primary=new Works.Choice(line.source,ep);List<Works.Choice> all=new ArrayList<>();
        for(Line l:lines)for(CatalogClient.Episode e:l.episodes)all.add(new Works.Choice(l.source,e));
        List<Works.Choice> plan=Works.fallback(primary,all);
        long pos=resume!=null&&!resume.finished()&&Works.episodeKey(ep.name).equals(Works.episodeKey(resume.episode))?resume.position:0;
        try{
            List<Works.Choice> selectedLine=new ArrayList<>();for(CatalogClient.Episode next:line.episodes)selectedLine.add(new Works.Choice(line.source,next));
            JSONArray queue=Works.episodeQueue(primary,all,selectedLine);
            startActivity(new Intent(this,PlayerActivity.class).putExtra("plan",Works.serializePlan(plan)).putExtra("queue",queue.toString()).putExtra("position",pos).putExtra("title",work.primary().title+" · "+ep.name));
        }catch(Exception e){Toast.makeText(this,"无法生成播放线路",Toast.LENGTH_LONG).show();}
    }
    private void discover(){
        if(discovering>0)return;moreButton.setEnabled(false);
        Set<String> existing=new HashSet<>();for(CatalogClient.Film f:work.films)existing.add(f.site.key);
        for(CatalogClient.Site s:configured){
            if(!s.searchable||existing.contains(s.key)||discovering>=24)continue;
            discovering++;
            io.execute(()->{try{
                CatalogClient.Page p=CatalogClient.page(s,"",work.primary().title,1);
                List<CatalogClient.Film> matches=new ArrayList<>();
                for(CatalogClient.Film f:p.films)if(Works.key(f).equals(work.key)){matches.add(f);if(matches.size()>=3)break;}
                runOnUiThread(()->{if(!closed)for(CatalogClient.Film f:matches)if(work.add(f))request(f);});
            }catch(Exception ignored){}finally{runOnUiThread(()->{if(!closed){discovering--;refreshStatus();if(discovering==0)moreButton.setEnabled(true);}});}});
        }refreshStatus();if(discovering==0){moreButton.setEnabled(true);Toast.makeText(this,"当前已检查全部可搜索来源",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onResume(){super.onResume();if(work!=null){resume=history.find(work.key);if(resumeButton!=null)resumeButton.setEnabled(resume!=null&&!resume.finished());}}
    @Override protected void onDestroy(){closed=true;io.shutdownNow();imageIo.shutdownNow();super.onDestroy();}
}
