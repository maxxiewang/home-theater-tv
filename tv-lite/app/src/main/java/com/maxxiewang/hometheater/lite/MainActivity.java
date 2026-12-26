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
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int BG=Color.rgb(16,24,33), PANEL=Color.rgb(34,49,63), ACCENT=Color.rgb(122,216,171), FG=Color.rgb(226,238,246);
    private final ExecutorService io=Executors.newFixedThreadPool(3);
    private final ExecutorService searchPool=Executors.newFixedThreadPool(8);
    private final ExecutorService images=Executors.newFixedThreadPool(4);
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap b){return b.getByteCount();}
    };
    private volatile int generation=0;private volatile boolean dead=false;
    private List<CatalogClient.Site> sites=Collections.emptyList();
    private List<CatalogClient.Category> categories=Collections.emptyList();
    private int selected=0,page=1,pageCount=1;private String category="",categoryName="全部";
    private boolean searchMode=false;
    private EditText query;
    private Button sourceButton,categoryButton,prev,next,refreshButton,searchButton;
    private TextView status;private GridLayout grid;private ScrollView scroll;private int columns;

    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=vertical();root.setPadding(dp(20),dp(10),dp(20),dp(10));root.setBackgroundColor(BG);
        TextView heading=text("家庭影视  Lite",24);heading.setTextColor(ACCENT);heading.setTypeface(null,Typeface.BOLD);root.addView(heading);
        LinearLayout tools=horizontal();sourceButton=button("选择片源",this::chooseSource);
        categoryButton=button("全部",this::chooseCategory);refreshButton=button("刷新源",v->loadSaved());
        Button setup=button("设置地址",v->configure());tools.addView(sourceButton);tools.addView(categoryButton);tools.addView(refreshButton);tools.addView(setup);
        root.addView(tools);
        LinearLayout search=horizontal();query=new EditText(this);query.setSingleLine(true);query.setTextColor(FG);query.setHintTextColor(0xffa8b7c4);
        query.setHint("输入影片名，跨源搜索");query.setTextSize(16);query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((t,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){searchAll();return true;}return false;});
        search.addView(query,new LinearLayout.LayoutParams(0,dp(48),1));searchButton=button("搜索",v->searchAll());search.addView(searchButton);root.addView(search);
        status=text("请先设置 NAS 配置地址",15);status.setTextColor(0xffbac9d4);root.addView(status);
        scroll=new ScrollView(this);scroll.setFillViewport(false);grid=new GridLayout(this);
        int widthDp=getResources().getConfiguration().screenWidthDp;columns=widthDp>=960?6:widthDp>=700?5:4;
        grid.setColumnCount(columns);grid.setPadding(0,dp(4),0,dp(4));scroll.addView(grid,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=horizontal();footer.setGravity(Gravity.CENTER);
        prev=button("上一页",v->{if(page>1)loadPage(category,page-1);});
        next=button("下一页",v->{if(page<pageCount)loadPage(category,page+1);});
        footer.addView(prev);footer.addView(next);root.addView(footer);setContentView(root);
        controls();setup.requestFocus();
        String saved=getPreferences(MODE_PRIVATE).getString("config","");
        if(!saved.isEmpty())loadConfig(saved,false);else configure();
    }

    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String t,float size){TextView tv=new TextView(this);tv.setText(t);tv.setTextColor(FG);tv.setTextSize(size);return tv;}
    private GradientDrawable shape(int color,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(8));if(stroke!=0)d.setStroke(dp(3),stroke);return d;
    }
    private StateListDrawable focusBackground(){
        StateListDrawable d=new StateListDrawable();d.addState(new int[]{android.R.attr.state_focused},shape(0xff315845,ACCENT));
        d.addState(new int[]{android.R.attr.state_pressed},shape(0xff315845,ACCENT));d.addState(new int[]{},shape(PANEL,0));return d;
    }
    private Button button(String title,View.OnClickListener event){
        Button b=new Button(this);b.setText(title);b.setTextColor(FG);b.setTextSize(15);b.setAllCaps(false);
        b.setFocusable(true);b.setFocusableInTouchMode(true);b.setBackground(focusBackground());b.setPadding(dp(12),0,dp(12),0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(dp(3),dp(4),dp(3),dp(4));b.setLayoutParams(lp);b.setOnClickListener(event);return b;
    }
    private void controls(){
        sourceButton.setEnabled(!sites.isEmpty());categoryButton.setEnabled(!categories.isEmpty());
        searchButton.setEnabled(!sites.isEmpty());prev.setEnabled(!searchMode&&page>1);next.setEnabled(!searchMode&&page<pageCount);
    }
    private void configure(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("http://NAS:3083/…/config.json");input.setText(getPreferences(MODE_PRIVATE).getString("config",""));
        input.setSelectAllOnFocus(true);input.setPadding(dp(20),dp(12),dp(20),dp(12));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("电视配置地址").setMessage("从 NAS 片源管理后台复制完整电视配置地址；仅在可信局域网使用。").setView(input)
                .setPositiveButton("连接",null).setNegativeButton("取消",null).create();
        d.setOnShowListener(x->{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String url=input.getText().toString().trim();
            if(!CatalogClient.http(url)){input.setError("请输入完整 HTTP(S) 配置地址");return;}
            d.dismiss();loadConfig(url,true);
        });input.requestFocus();});
        d.show();
    }
    private void loadSaved(){String value=getPreferences(MODE_PRIVATE).getString("config","");if(value.isEmpty())configure();else loadConfig(value,true);}
    private void loadConfig(String address,boolean save){
        int token=++generation;status.setText("正在加载片源…");
        io.execute(()->{
            try{
                CatalogClient.Config cfg=CatalogClient.readConfig(address);
                runOnUiThread(()->{
                    if(stale(token))return;
                    String previous=sites.isEmpty()?"":sites.get(selected).key;
                    sites=cfg.sites;selected=0;
                    for(int i=0;i<sites.size();i++)if(sites.get(i).key.equals(previous)){selected=i;break;}
                    if(save)getPreferences(MODE_PRIVATE).edit().putString("config",address).apply();
                    category="";categoryName="全部";categories=Collections.emptyList();searchMode=false;
                    sourceButton.setText(sites.get(selected).name);categoryButton.setText("全部");controls();
                    if(cfg.skipped>0)Toast.makeText(this,"已跳过 "+cfg.skipped+" 个 Lite 不支持的来源",Toast.LENGTH_LONG).show();
                    loadPage("",1);
                });
            }catch(Exception e){failure(token,"配置加载失败",e);}
        });
    }
    private boolean stale(int token){return dead||token!=generation||isFinishing();}
    private void failure(int token,String title,Exception e){
        runOnUiThread(()->{if(!stale(token)){status.setText(title+"："+shortError(e));controls();}});
    }
    private String shortError(Exception e){
        String msg=e.getMessage();if(msg==null)return e.getClass().getSimpleName();
        // Avoid displaying token-bearing URLs in errors.
        if(msg.contains("http://")||msg.contains("https://"))return "网络请求失败";
        return msg.length()>100?msg.substring(0,100):msg;
    }
    private void chooseSource(View ignored){
        String[] titles=new String[sites.size()];for(int i=0;i<titles.length;i++)titles[i]=sites.get(i).name;
        new AlertDialog.Builder(this).setTitle("选择片源").setSingleChoiceItems(titles,selected,(dialog,which)->{
            dialog.dismiss();selected=which;sourceButton.setText(sites.get(selected).name);categories=Collections.emptyList();
            category="";categoryName="全部";categoryButton.setText("全部");loadPage("",1);
        }).setNegativeButton("取消",null).show();
    }
    private void chooseCategory(View ignored){
        List<CatalogClient.Category> list=new ArrayList<>();list.add(new CatalogClient.Category("","全部"));list.addAll(categories);
        String[] titles=new String[list.size()];for(int i=0;i<titles.length;i++)titles[i]=list.get(i).name;
        new AlertDialog.Builder(this).setTitle("分类").setItems(titles,(d,which)->{
            CatalogClient.Category cat=list.get(which);category=cat.id;categoryName=cat.name;categoryButton.setText(cat.name);loadPage(cat.id,1);
        }).show();
    }
    private void loadPage(String cat,int number){
        if(sites.isEmpty())return;
        CatalogClient.Site site=sites.get(selected);int token=++generation;searchMode=false;status.setText("正在加载 "+site.name+" …");
        prev.setEnabled(false);next.setEnabled(false);
        io.execute(()->{
            try{
                CatalogClient.Page first=CatalogClient.page(site,cat,"",number);
                String resolved=cat,resolvedName=categoryName;
                List<CatalogClient.Category> newCategories=first.categories;
                CatalogClient.Page result=first;
                if(cat.isEmpty()&&first.films.isEmpty()&&!first.categories.isEmpty()){
                    CatalogClient.Category start=first.categories.get(0);
                    resolved=start.id;resolvedName=start.name;result=CatalogClient.page(site,resolved,"",1);
                }
                final CatalogClient.Page p=result;final String c=resolved,n=resolvedName;
                runOnUiThread(()->{
                    if(stale(token))return;
                    if(!newCategories.isEmpty())categories=newCategories;else if(!p.categories.isEmpty())categories=p.categories;
                    category=c;categoryName=n;categoryButton.setText(n);page=p.page;pageCount=p.pageCount;
                    display(p.films,site.name+" · "+n+" · 第 "+page+"/"+pageCount+" 页 · "+p.films.size()+" 项");
                });
            }catch(Exception e){failure(token,"片源暂不可用",e);}
        });
    }
    private void searchAll(){
        String keyword=query.getText().toString().trim();if(keyword.isEmpty()){loadPage(category,1);return;}
        List<CatalogClient.Site> snapshot=new ArrayList<>();for(CatalogClient.Site site:sites)if(site.searchable)snapshot.add(site);
        if(snapshot.isEmpty()){status.setText("没有启用搜索的片源");return;}
        searchMode=true;int token=++generation;grid.removeAllViews();scroll.scrollTo(0,0);
        status.setText("跨 "+snapshot.size()+" 个片源搜索…");controls();
        io.execute(()->{
            CompletionService<List<CatalogClient.Film>> cs=new ExecutorCompletionService<>(searchPool);
            List<Future<List<CatalogClient.Film>>> pending=new ArrayList<>();
            for(CatalogClient.Site site:snapshot)pending.add(cs.submit(()->{
                if(dead||generation!=token)return Collections.emptyList();
                return CatalogClient.page(site,"",keyword,1).films;
            }));
            java.util.Set<String> seen=new java.util.HashSet<>();
            int finished=0,failed=0,shown=0;
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            try{
                while(finished<pending.size() && !dead && generation==token){
                    long left=end-System.nanoTime();if(left<=0)break;
                    Future<List<CatalogClient.Film>> f=cs.poll(Math.min(left,TimeUnit.MILLISECONDS.toNanos(250)),TimeUnit.NANOSECONDS);
                    if(f==null)continue;
                    finished++;
                    List<CatalogClient.Film> batch=new ArrayList<>();
                    try{
                        for(CatalogClient.Film film:f.get()){
                            if(shown<300 && batch.size()<40 && seen.add(film.site.key+"\u001f"+film.id)){
                                batch.add(film);shown++;
                            }
                        }
                    }catch(Exception e){failed++;}
                    final int complete=finished,errors=failed,total=shown;
                    runOnUiThread(()->{if(!stale(token)){
                        int width=cardWidth();
                        for(CatalogClient.Film film:batch)grid.addView(card(film,width));
                        status.setText("搜索："+keyword+" · "+total+" 项 · "+(complete-errors)+"/"+snapshot.size()+" 源成功"+(errors>0?" · "+errors+" 源失败":"")+" · 搜索中");
                    }});
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();}
            finally{for(Future<?> f:pending)if(!f.isDone())f.cancel(true);}
            final int count=finished,errors=failed,total=shown;
            runOnUiThread(()->{if(!stale(token))status.setText("搜索："+keyword+" · "+total+" 项 · "+(count-errors)+"/"+snapshot.size()+" 源成功"+(errors>0?" · "+errors+" 源失败":"")+(count<snapshot.size()?" · "+(snapshot.size()-count)+" 源超时":"")+(total==0?" · 暂无内容":"")+(total>=300?" · 已达300项上限":"")+" · 完成（每源首页）");});
        });
    }
    private int cardWidth(){return Math.max(dp(90),(getResources().getDisplayMetrics().widthPixels-dp(40+10*columns))/columns);}
    private void display(List<CatalogClient.Film> films,String label){
        grid.removeAllViews();status.setText(label+(films.isEmpty()?" · 暂无内容":""));
        int width=cardWidth();
        for(CatalogClient.Film film:films)grid.addView(card(film,width));
        scroll.scrollTo(0,0);controls();
    }
    private View card(CatalogClient.Film film,int width){
        LinearLayout box=vertical();box.setGravity(Gravity.TOP);box.setFocusable(true);box.setFocusableInTouchMode(true);
        box.setClickable(true);box.setBackground(focusBackground());box.setPadding(dp(5),dp(5),dp(5),dp(6));
        box.setContentDescription(film.title+", "+film.site.name);
        GridLayout.LayoutParams gp=new GridLayout.LayoutParams();gp.width=width;gp.height=-2;gp.setMargins(dp(5),dp(5),dp(5),dp(5));box.setLayoutParams(gp);
        ImageView image=new ImageView(this);image.setBackgroundColor(0xff263f46);image.setImageResource(R.drawable.logo);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(image,new LinearLayout.LayoutParams(-1,(int)(width*1.25f)));
        TextView title=text(film.title,15);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);box.addView(title);
        TextView small=text(film.site.name+(film.remarks.isEmpty()?"":" · "+film.remarks),11);small.setSingleLine(true);
        small.setEllipsize(android.text.TextUtils.TruncateAt.END);small.setTextColor(0xffb5c6cc);box.addView(small);
        box.setOnClickListener(v->openDetail(film));poster(film.pic,image);return box;
    }
    private void poster(String url,ImageView view){
        if(url.isEmpty())return;Bitmap cached=cache.get(url);if(cached!=null){view.setImageBitmap(cached);return;}
        int token=generation;
        images.execute(()->{
            if(dead||token!=generation)return;
            try{
                byte[] data=CatalogClient.bytes(url,3*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,o);if(o.outWidth<=0||o.outHeight<=0)return;
                o.inSampleSize=1;while(o.outWidth/o.inSampleSize>480||o.outHeight/o.inSampleSize>720)o.inSampleSize*=2;
                o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);
                if(b!=null){cache.put(url,b);runOnUiThread(()->{if(!stale(token))view.setImageBitmap(b);});}
            }catch(Exception ignored){}
        });
    }
    private void openDetail(CatalogClient.Film item){
        int token=generation;status.setText("正在读取详情："+item.title);
        io.execute(()->{try{
            CatalogClient.Film detail=CatalogClient.detail(item);List<CatalogClient.Episode> episodes=CatalogClient.episodes(detail);
            runOnUiThread(()->{if(stale(token))return;status.setText(item.title+" · "+episodes.size()+" 个播放选项");
                if(episodes.isEmpty()){Toast.makeText(this,"该影片无直连播放选项",Toast.LENGTH_LONG).show();return;}
                String[] choices=new String[episodes.size()];for(int i=0;i<choices.length;i++){CatalogClient.Episode ep=episodes.get(i);choices[i]=ep.flag+" · "+ep.name;}
                new AlertDialog.Builder(this).setTitle(detail.title+" · 选择线路/剧集").setItems(choices,(dialog,which)->play(detail,episodes.get(which),token)).setNegativeButton("取消",null).show();
            });
        }catch(Exception e){failure(token,"详情加载失败",e);}});
    }
    private void play(CatalogClient.Film film,CatalogClient.Episode ep,int token){
        status.setText("正在获取播放地址…");
        io.execute(()->{try{String url=CatalogClient.playable(film.site,ep);runOnUiThread(()->{
            if(stale(token))return;status.setText(film.title);startActivity(new Intent(this,PlayerActivity.class).putExtra("url",url).putExtra("title",film.title+" · "+ep.name));
        });}catch(Exception e){failure(token,"播放地址不可用",e);}});
    }
    @Override protected void onDestroy(){dead=true;generation++;io.shutdownNow();searchPool.shutdownNow();images.shutdownNow();super.onDestroy();}
}
