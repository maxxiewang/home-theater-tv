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
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.content.pm.PackageManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int BG=0xff0c0f16, PANEL=0xff202631, ACCENT=0xffb6cfff, FG=0xfff2f5fa;
    private final ExecutorService io=Executors.newFixedThreadPool(3);
    private final ExecutorService searchPool=Executors.newFixedThreadPool(8);
    private final ExecutorService images=Executors.newFixedThreadPool(4);
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap b){return b.getByteCount();}
    };
    private volatile int generation=0;private volatile boolean dead=false;
    private List<CatalogClient.Site> sites=Collections.emptyList(),baseSites=Collections.emptyList();
    private java.util.Set<String> extensionKeys=Collections.emptySet();
    private List<CatalogClient.Category> categories=Collections.emptyList();
    private int selected=0,page=1,pageCount=1;private String category="",categoryName="全部";
    private boolean searchMode=false,homeMode=false;
    private String recommendations="";
    private final java.util.Map<String,String> sourceHealth=new java.util.LinkedHashMap<>();
    private Button homeButton,healthButton,scopeButton;
    private String searchScope="";
    private final java.util.Map<String,WorkCard> cards=new java.util.LinkedHashMap<>();
    private HistoryStore history;private Favorites favorites;private TmdbClient tmdb;private PairServer pairing;private AlertDialog pairDialog;
    private int minYear=0;private double minRating=0;private String areaFilter="";
    private static final int PICK_CONFIG=410, VOICE_SEARCH=411, VOICE_PERMISSION=412;
    private LinearLayout sidebar,searchPane,browseBar,footer,shelves,content;
    private TextView screenTitle,heroTitle,heroMeta,heroDescription,heroEyebrow;private ImageView heroPoster,heroBackdrop;private FrameLayout hero;
    private Button heroAction,settingsButton,searchNav,firstKey,onlineSuggestButton;private Works.Work heroWork;private String heroUrl="",currentSection="首页";private boolean searchingUi=false;
    private final Map<String,Button> navigation=new java.util.LinkedHashMap<>();
    private final Map<String,Rail> rails=new java.util.LinkedHashMap<>();
    private boolean imagePassPending;private String historyStamp="";
    private final java.util.Set<String> loadingImages=new java.util.HashSet<>(), failedImages=new java.util.HashSet<>();
    private final java.util.Map<String,java.util.List<ImageView>> imageWaiters=new java.util.HashMap<>();
    private final java.util.LinkedHashSet<String> knownTitles=new java.util.LinkedHashSet<>();
    private List<String> recentSearches=new ArrayList<>(),lastLocalSuggestions=Collections.emptyList();
    private LinearLayout searchAssistPane;private GridLayout suggestionGrid;private TextView suggestStatus;
    private boolean composingSearch=false,onlineSuggestions=true;
    private final Handler suggestHandler=new Handler(Looper.getMainLooper());
    private final ExecutorService suggestIo=Executors.newFixedThreadPool(2);
    private long suggestTicket=0;private Runnable pendingSuggestion;private Future<?> suggestFuture;
    private SpeechRecognizer speech;private boolean listening=false;private long speechSession;
    private int cardCount;private int screenWidthDp;private boolean heroPinned;
    private final Map<String,List<HomeGroup>> homeCache=new java.util.HashMap<>();
    private final Map<String,Long> homeCacheTime=new java.util.HashMap<>();
    private static final class Rail {final String key;final LinearLayout container,items;final HorizontalScrollView scrolling;Rail(String key,LinearLayout container,LinearLayout items,HorizontalScrollView scrolling){this.key=key;this.container=container;this.items=items;this.scrolling=scrolling;}}
    private static final class HomeGroup {
        final String name,key,info;final List<CatalogClient.Film> films;final boolean ok,metadata;
        HomeGroup(String key,String name,String info,List<CatalogClient.Film> films,boolean ok,boolean metadata){
            this.key=key;this.name=name;this.info=info;this.films=films;this.ok=ok;this.metadata=metadata;
        }
    }
    private EditText query;
    private Button sourceButton,categoryButton,prev,next,refreshButton,searchButton,voiceButton,phoneSearchButton;
    private TextView status;private GridLayout grid;private ScrollView scroll;private int columns;

    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);history=new HistoryStore(this);favorites=new Favorites(this);tmdb=new TmdbClient(getPreferences(MODE_PRIVATE).getString("tmdb_token",""));recentSearches=SearchAssist.history(getPreferences(MODE_PRIVATE).getString("search_history","[]"));onlineSuggestions=getPreferences(MODE_PRIVATE).getBoolean("online_suggest",true);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        screenWidthDp=getResources().getConfiguration().screenWidthDp;
        columns=screenWidthDp>=900?7:screenWidthDp>=720?6:5;
        cardCount=columns;
        LinearLayout root=vertical();root.setGravity(Gravity.TOP);root.setBackgroundColor(BG);
        root.setPadding(dp(24),dp(12),dp(20),dp(5));root.setClipChildren(false);root.setClipToPadding(false);
        sidebar=horizontal();sidebar.setGravity(Gravity.CENTER_VERTICAL);sidebar.setClipChildren(false);
        ImageView brand=new ImageView(this);brand.setImageResource(R.drawable.brand_lockup);brand.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.setContentDescription("小迪影视");brand.setPadding(0,0,dp(13),0);sidebar.addView(brand,new LinearLayout.LayoutParams(dp(135),dp(42)));
        searchNav=nav("搜索",()->showSearchAssist());
        homeButton=nav("首页",()->loadHome(false));
        nav("电影",()->loadHome(false,"电影"));nav("剧集",()->loadHome(false,"剧集"));nav("综艺",()->loadHome(false,"综艺"));
        View spacer=new View(this);sidebar.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        settingsButton=nav("我的",this::showMy);
        root.addView(sidebar,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout body=vertical();body.setClipChildren(false);body.setClipToPadding(false);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        screenTitle=text("首页",23);screenTitle.setTypeface(null,Typeface.BOLD);screenTitle.setPadding(dp(5),dp(5),0,dp(4));body.addView(screenTitle);
        browseBar=horizontal();sourceButton=button("选择片源",this::chooseSource);categoryButton=button("全部",this::chooseCategory);refreshButton=button("刷新",v->loadSaved());
        browseBar.addView(sourceButton);browseBar.addView(categoryButton);browseBar.addView(refreshButton);healthButton=button("片源状态",v->showHealth());browseBar.addView(healthButton);body.addView(browseBar);
        searchPane=horizontal();query=new EditText(this);query.setSingleLine(true);query.setTextColor(FG);query.setHintTextColor(0xffa8a8b4);query.setTextSize(17);
        query.setHint("片名、拼音");query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((t,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){searchAll();return true;}return false;});
        searchPane.addView(query,new LinearLayout.LayoutParams(0,dp(48),1));
        voiceButton=button("语音",v->voiceSearch());phoneSearchButton=button("手机",v->pairSearch());searchPane.addView(voiceButton);searchPane.addView(phoneSearchButton);
        scopeButton=button("全部源",v->chooseSearchScope());searchPane.addView(scopeButton);searchPane.addView(button("筛选",v->filterDialog()));searchButton=button("搜索",v->searchAll());searchPane.addView(searchButton);body.addView(searchPane);
        searchAssistPane=buildSearchAssist();body.addView(searchAssistPane,new LinearLayout.LayoutParams(-1,-2));
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence q,int start,int count,int after){}
            public void onTextChanged(CharSequence q,int start,int before,int count){if(composingSearch)requestSuggestions(q.toString());}
            public void afterTextChanged(android.text.Editable ignored){}
        });
        status=text("正在加载影视首页",12);status.setTextColor(0xff9e9ea7);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setPadding(dp(5),0,dp(2),dp(3));body.addView(status);
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);scroll.setOnScrollChangeListener((v,x,y,ox,oy)->scheduleVisibleImages());
        content=vertical();content.setClipChildren(false);content.setClipToPadding(false);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        hero=buildHero();content.addView(hero,new LinearLayout.LayoutParams(-1,dp(Math.max(132,Math.min(190,getResources().getConfiguration().screenHeightDp*0.29f)))));
        shelves=vertical();shelves.setClipChildren(false);shelves.setClipToPadding(false);content.addView(shelves);
        grid=new GridLayout(this);grid.setColumnCount(columns);grid.setClipChildren(false);grid.setClipToPadding(false);grid.setPadding(0,dp(4),0,dp(4));content.addView(grid);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        footer=horizontal();footer.setGravity(Gravity.CENTER);prev=button("上一页",v->{if(page>1)loadPage(category,page-1);});next=button("下一页",v->{if(page<pageCount)loadPage(category,page+1);});footer.addView(prev);footer.addView(next);body.addView(footer);
        setContentView(root);selectSection("首页");controls();homeButton.requestFocus();
        loadStartupSources(false);
    }

    private LinearLayout buildSearchAssist(){
        LinearLayout root=horizontal();root.setGravity(Gravity.TOP);root.setPadding(dp(4),dp(7),dp(4),dp(8));
        LinearLayout keys=vertical();keys.setPadding(0,0,dp(12),0);TextView kTitle=text("遥控器键盘 · 拼音 / 英文",16);kTitle.setTypeface(null,Typeface.BOLD);keys.addView(kTitle);
        GridLayout keyboard=new GridLayout(this);keyboard.setColumnCount(7);
        int keyWidth=dp(getResources().getConfiguration().screenWidthDp>=850?48:39);
        String[] letters="A B C D E F G H I J K L M N O P Q R S T U V W X Y Z 0 1 2 3 4 5 6 7 8 9".split(" ");
        for(String letter:letters){Button key=button(letter,v->{int cursor=Math.max(0,query.getSelectionStart());query.getText().insert(cursor,letter.toLowerCase(java.util.Locale.ROOT));query.setSelection(Math.min(query.length(),cursor+1));});key.setTextSize(16);key.setPadding(0,0,0,0);GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=keyWidth;lp.height=dp(40);lp.setMargins(dp(2),dp(2),dp(2),dp(2));key.setLayoutParams(lp);keyboard.addView(key);if(firstKey==null)firstKey=key;}
        keys.addView(keyboard);
        LinearLayout edit=horizontal();edit.addView(button("删除",v->{int c=query.getSelectionStart();if(c>0)query.getText().delete(c-1,c);}));edit.addView(button("清空",v->query.setText("")));edit.addView(button("搜索",v->searchAll()));keys.addView(edit);root.addView(keys,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout suggest=vertical();suggestStatus=text("搜索历史 / 热门",16);suggestStatus.setTypeface(null,Typeface.BOLD);suggest.addView(suggestStatus);
        onlineSuggestButton=button(onlineSuggestions?"联网联想：开":"联网联想：关",v->{onlineSuggestions=!onlineSuggestions;getPreferences(MODE_PRIVATE).edit().putBoolean("online_suggest",onlineSuggestions).apply();onlineSuggestButton.setText(onlineSuggestions?"联网联想：开":"联网联想：关");requestSuggestions(query.getText().toString());});
        suggest.addView(onlineSuggestButton);suggestionGrid=new GridLayout(this);suggestionGrid.setColumnCount(2);suggest.addView(suggestionGrid);root.addView(suggest,new LinearLayout.LayoutParams(0,-2,1));return root;
    }
    private void showSearchAssist(){
        if(sites.isEmpty()){configure();return;}
        ++generation;homeMode=false;searchMode=true;composingSearch=true;searchingUi=true;selectSection("搜索");clearGrid();controls();
        status.setText("选择字母或使用语音、手机搜索；联想可关闭。");requestSuggestions(query.getText().toString());if(firstKey!=null)firstKey.requestFocus();
    }
    private void renderSuggestions(List<String> suggestions,String label){
        if(!composingSearch||dead)return;View focused=getCurrentFocus();String previous=focused instanceof Button&&focused.getParent()==suggestionGrid?String.valueOf(((Button)focused).getText()):"";
        suggestStatus.setText(label);suggestionGrid.removeAllViews();
        int width=dp(Math.max(96,(getResources().getConfiguration().screenWidthDp-44-(getResources().getConfiguration().screenWidthDp>=850?385:320)-64)/2));
        Button focus=null;for(String word:suggestions){Button b=button(word,v->submitSearch(word));b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setTextSize(14);
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=width;lp.height=dp(40);lp.setMargins(dp(3),dp(2),dp(3),dp(2));b.setLayoutParams(lp);suggestionGrid.addView(b);if(word.equals(previous))focus=b;}
        if(focus!=null)focus.requestFocus();else if(!previous.isEmpty()&&firstKey!=null)firstKey.requestFocus();
    }
    private void stopSuggestions(){++suggestTicket;if(pendingSuggestion!=null)suggestHandler.removeCallbacks(pendingSuggestion);if(suggestFuture!=null)suggestFuture.cancel(true);}
    private void requestSuggestions(String raw){
        stopSuggestions();final long ticket=suggestTicket;final String keyword=raw.trim();lastLocalSuggestions=SearchAssist.local(keyword,recentSearches,knownTitles,12);
        renderSuggestions(lastLocalSuggestions,keyword.isEmpty()?"搜索历史 / 本地推荐":"本地联想");
        if(!onlineSuggestions||!composingSearch)return;
        pendingSuggestion=()->{if(ticket!=suggestTicket||!composingSearch)return;suggestFuture=suggestIo.submit(()->{
            try{
                JSONObject data=keyword.isEmpty()?CatalogClient.get("https://api.web.360kan.com/v1/rank",Collections.singletonMap("cat","1"),Collections.singletonMap("Referer","https://www.360kan.com/rank/general")):CatalogClient.get("https://suggest.video.iqiyi.com/",suggestParams(keyword));
                List<String> remote=SearchAssist.parse(data,12);runOnUiThread(()->{if(ticket==suggestTicket&&composingSearch&&!dead){renderSuggestions(SearchAssist.merge(lastLocalSuggestions,remote,12),keyword.isEmpty()?"搜索历史 / 热门词":"搜索联想");}});
            }catch(Exception ignored){/* local suggestions still work */}
        });};
        suggestHandler.postDelayed(pendingSuggestion,300);
    }
    private static Map<String,String> suggestParams(String keyword){Map<String,String> params=new java.util.LinkedHashMap<>();params.put("if","mobile");params.put("key",keyword);return params;}
    private void rememberSearch(String value){recentSearches=SearchAssist.remember(recentSearches,value);getPreferences(MODE_PRIVATE).edit().putString("search_history",new JSONArray(recentSearches).toString()).apply();}
    private Button nav(String label,Runnable action){
        Button b=button(label,v->action.run());b.setId(View.generateViewId());b.setGravity(Gravity.CENTER);b.setTextSize(16);
        b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(13),0,dp(13),0);StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(0xffe9efff,0));
        bg.addState(new int[]{android.R.attr.state_selected},shape(0xff273144,0));
        bg.addState(new int[]{},shape(Color.TRANSPARENT,0));b.setBackground(bg);
        b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_focused},new int[]{android.R.attr.state_selected},new int[]{}},new int[]{BG,ACCENT,0xffa7b1c2}));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(38));lp.setMargins(dp(2),0,dp(2),0);b.setLayoutParams(lp);
        sidebar.addView(b);navigation.put(label,b);return b;
    }
    private void selectSection(String label){
        currentSection=label;screenTitle.setText(label);
        String tab=navigation.containsKey(label)?label:"我的";
        for(Map.Entry<String,Button> e:navigation.entrySet())e.getValue().setSelected(e.getKey().equals(tab));
    }
    private void showMy(){
        new AlertDialog.Builder(this).setTitle("我的").setItems(new String[]{"继续观看 / 历史","我的收藏","扩展片源","热榜（TMDB）","设置"},(d,n)->{
            if(n==0)showHistory();else if(n==1)showFavorites(true);else if(n==2)showCandidateSources();else if(n==3){if(tmdb.enabled()||!recommendations.isEmpty())loadHome(true);else tmdbSettings();}else showSettings();
        }).setNegativeButton("返回",null).show();
    }
    private List<CatalogClient.Site> candidateCatalog(){
        try(InputStream in=getAssets().open("candidate-sources.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>65536)throw new java.io.IOException("候选目录过大");out.write(buf,0,n);}
            return CatalogClient.parseConfig(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8))).sites;
        }catch(Exception e){return Collections.emptyList();}
    }
    private java.util.Set<String> enabledCandidates(){
        java.util.Set<String> keys=new java.util.HashSet<>();
        try{JSONArray a=new JSONArray(getPreferences(MODE_PRIVATE).getString("enabled_candidate_sources","[]"));for(int i=0;i<a.length();i++)keys.add(a.getString(i));}catch(Exception ignored){}
        return keys;
    }
    private void refreshCandidateOverlay(){
        CandidateSources.Selection s=CandidateSources.merge(baseSites,candidateCatalog(),enabledCandidates());sites=s.sites;extensionKeys=s.extraKeys;
    }
    private void showCandidateSources(){
        List<CatalogClient.Site> candidates=candidateCatalog();
        if(candidates.isEmpty()){Toast.makeText(this,"没有可用扩展目录",Toast.LENGTH_SHORT).show();return;}
        java.util.Set<String> enabled=enabledCandidates();
        String[] labels=new String[candidates.size()];boolean[] checked=new boolean[candidates.size()];
        for(int i=0;i<candidates.size();i++){CatalogClient.Site c=candidates.get(i);labels[i]=c.name+" · 目录检索通过 / 播放未验证";checked[i]=enabled.contains(c.key);}
        new AlertDialog.Builder(this).setTitle("扩展片源 · 仅限已获授权使用")
            .setMultiChoiceItems(labels,checked,(dialog,which,value)->checked[which]=value)
            .setPositiveButton("启用所选（已授权）",(d,w)->applyCandidateChoice(candidates,checked))
            .setNeutralButton("全部启用（已授权）",(d,w)->{java.util.Arrays.fill(checked,true);applyCandidateChoice(candidates,checked);})
            .setNegativeButton("取消",null).show();
    }
    private void applyCandidateChoice(List<CatalogClient.Site> candidates,boolean[] checked){
        JSONArray keys=new JSONArray();for(int i=0;i<candidates.size();i++)if(checked[i])keys.put(candidates.get(i).key);
        getPreferences(MODE_PRIVATE).edit().putString("enabled_candidate_sources",keys.toString()).apply();
        refreshCandidateOverlay();searchScope="";scopeButton.setText("全部源");sourceHealth.clear();homeCache.clear();homeCacheTime.clear();
        selected=0;category="";categoryName="全部";categories=Collections.emptyList();
        if(!sites.isEmpty()){sourceButton.setText(sites.get(0).name);categoryButton.setText("全部");controls();loadHome(false);}
        else loadStartupSources(false);
        Toast.makeText(this,"扩展源参与全源搜索，不影响首页加载",Toast.LENGTH_LONG).show();
    }
    private void showSettings(){
        new AlertDialog.Builder(this).setTitle("设置 · 小迪影视").setItems(new String[]{"选择片源 / 分类","配置片源","检查片源状态","刷新首页","配置 TMDB 热榜","关于"},(d,n)->{
            if(n==0){if(!sites.isEmpty())chooseSource(null);else configure();}
            else if(n==1)configure();else if(n==2)showHealth();else if(n==3)loadSaved();else if(n==4)tmdbSettings();
            else new AlertDialog.Builder(this).setTitle("关于 小迪影视").setMessage("仅播放已获授权的直连媒体。\nThis product uses the TMDB API but is not endorsed or certified by TMDB.\n热榜仅提供影片信息，不代表可播放。").setPositiveButton("关闭",null).show();
        }).setNegativeButton("取消",null).show();
    }
    private FrameLayout buildHero(){
        FrameLayout frame=new FrameLayout(this);frame.setBackground(shape(0xff151c2a,0));frame.setClipToOutline(true);
        heroBackdrop=new ImageView(this);heroBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);heroBackdrop.setAlpha(0.50f);
        frame.addView(heroBackdrop,new FrameLayout.LayoutParams(-1,-1));
        View fade=new View(this);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{BG,0xe818202e,0x48141b28}));
        frame.addView(fade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout scene=horizontal();scene.setGravity(Gravity.CENTER_VERTICAL);scene.setPadding(dp(16),dp(9),dp(18),dp(9));frame.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout copy=vertical();copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(0,0,dp(14),0);scene.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        heroEyebrow=text("发现好片",12);heroEyebrow.setTextColor(ACCENT);heroEyebrow.setTypeface(null,Typeface.BOLD);copy.addView(heroEyebrow);
        heroTitle=text("正在加载",28);heroTitle.setTypeface(null,Typeface.BOLD);heroTitle.setSingleLine(true);heroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(heroTitle);
        heroMeta=text("",12);heroMeta.setTextColor(0xffb6c1d2);heroMeta.setSingleLine(true);heroMeta.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(heroMeta);
        heroDescription=text("正在获取影视目录…",13);heroDescription.setTextColor(0xffc6cedd);heroDescription.setMaxLines(2);heroDescription.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(heroDescription);
        heroAction=button("查看详情  ›",v->{if(heroWork!=null)openOrLookup(heroWork);});heroAction.setId(View.generateViewId());heroAction.setTextSize(13);heroAction.setMinHeight(0);heroAction.setMinimumHeight(0);heroAction.setIncludeFontPadding(false);heroAction.setEnabled(false);
        LinearLayout.LayoutParams cta=new LinearLayout.LayoutParams(dp(126),dp(32));cta.topMargin=dp(4);copy.addView(heroAction,cta);
        heroPoster=new ImageView(this);heroPoster.setBackground(shape(0xff202938,0));heroPoster.setClipToOutline(true);heroPoster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int h=Math.max(112,Math.min(170,(int)(getResources().getConfiguration().screenHeightDp*0.29f)-18));
        scene.addView(heroPoster,new LinearLayout.LayoutParams(dp(h*2f/3f),dp(h)));return frame;
    }
    private void openOrLookup(Works.Work work){if(work.primary().site.type==9)lookupRecommendation(work.primary());else openWork(work);}
    private void updateHero(Works.Work w){
        if(!homeMode||w==null)return;heroWork=w;hero.setVisibility(View.VISIBLE);CatalogClient.Film f=w.primary();
        heroEyebrow.setText(f.site.type==9?"热榜 · 影片资料":HomePresentation.label(w));
        heroTitle.setText(f.title);heroMeta.setText(HomePresentation.meta(w));String desc=android.text.Html.fromHtml(f.description==null?"":f.description,android.text.Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();
        heroDescription.setText(desc.isEmpty()?"查看影片、选集与播放线路":desc);
        heroAction.setEnabled(true);heroAction.setText(f.site.type==9?"查找片源  ›":"查看详情  ›");
        String url=w.poster();if(!url.equals(heroUrl)){heroUrl=url;heroPoster.setImageDrawable(null);heroBackdrop.setImageDrawable(null);poster(url,heroPoster);poster(url,heroBackdrop);}
    }
    private void chooseHero(){
        if(heroPinned)return;
        List<Works.Work> candidates=new ArrayList<>();for(Map.Entry<String,WorkCard> entry:cards.entrySet())
            if(!entry.getKey().startsWith("history:")&&entry.getValue().box.getVisibility()==View.VISIBLE)candidates.add(entry.getValue().work);
        Works.Work best=HomePresentation.featured(candidates);if(best!=null)updateHero(best);
        hero.setVisibility(best!=null||candidates.isEmpty()?View.VISIBLE:View.GONE);
    }
    private Rail railFor(String key){
        Rail r=rails.get(key);if(r!=null)return r;
        LinearLayout container=vertical();container.setPadding(0,dp(8),0,dp(2));container.setClipChildren(false);container.setClipToPadding(false);
        TextView title=text(TvShelves.label(key),18);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(5),0,0,dp(4));container.addView(title);
        HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.setHorizontalScrollBarEnabled(false);hsv.setClipToPadding(false);hsv.setPadding(dp(5),dp(4),dp(13),dp(4));hsv.setOnScrollChangeListener((v,x,y,ox,oy)->scheduleVisibleImages());
        LinearLayout row=horizontal();row.setGravity(Gravity.TOP);row.setClipChildren(false);row.setClipToPadding(false);hsv.addView(row,new HorizontalScrollView.LayoutParams(-2,-2));container.addView(hsv);
        r=new Rail(key,container,row,hsv);int pos=0;for(int i=0;i<shelves.getChildCount();i++)if(TvShelves.order(String.valueOf(shelves.getChildAt(i).getTag()))<=TvShelves.order(key))pos++;
        container.setTag(key);shelves.addView(container,pos);rails.put(key,r);return r;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String t,float size){TextView tv=new TextView(this);tv.setText(t);tv.setTextColor(FG);tv.setTextSize(size);return tv;}
    private GradientDrawable shape(int color,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(8));if(stroke!=0)d.setStroke(dp(2),stroke);return d;
    }
    private StateListDrawable focusBackground(){
        StateListDrawable d=new StateListDrawable();d.addState(new int[]{android.R.attr.state_focused},shape(0xff344158,ACCENT));
        d.addState(new int[]{android.R.attr.state_pressed},shape(0xff344158,ACCENT));d.addState(new int[]{},shape(PANEL,0));return d;
    }
    private Button button(String title,View.OnClickListener event){
        Button b=new Button(this);b.setText(title);b.setTextColor(FG);b.setTextSize(15);b.setAllCaps(false);
        b.setFocusable(true);b.setFocusableInTouchMode(true);b.setBackground(focusBackground());b.setPadding(dp(12),0,dp(12),0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(dp(3),dp(4),dp(3),dp(4));b.setLayoutParams(lp);b.setOnClickListener(event);return b;
    }
    private void controls(){
        sourceButton.setEnabled(!sites.isEmpty());categoryButton.setEnabled(!homeMode&&!searchMode&&!categories.isEmpty());
        hero.setVisibility(homeMode?View.VISIBLE:View.GONE);shelves.setVisibility(homeMode?View.VISIBLE:View.GONE);grid.setVisibility(homeMode||composingSearch?View.GONE:View.VISIBLE);searchAssistPane.setVisibility(composingSearch?View.VISIBLE:View.GONE);
        searchPane.setVisibility(searchingUi?View.VISIBLE:View.GONE);browseBar.setVisibility(!homeMode&&!searchMode?View.VISIBLE:View.GONE);footer.setVisibility(!homeMode&&!searchMode?View.VISIBLE:View.GONE);
        homeButton.setEnabled(true);healthButton.setEnabled(!sites.isEmpty());screenTitle.setVisibility(homeMode?View.GONE:View.VISIBLE);status.setVisibility(homeMode?View.GONE:View.VISIBLE);
        searchButton.setEnabled(!sites.isEmpty());voiceButton.setEnabled(!sites.isEmpty());phoneSearchButton.setEnabled(!sites.isEmpty());scopeButton.setEnabled(!sites.isEmpty());prev.setEnabled(!homeMode&&!searchMode&&page>1);next.setEnabled(!homeMode&&!searchMode&&page<pageCount);
    }
    private void configure(){
        String[] options={"手机扫码配置","输入配置地址（TVBox / CatVod / LunaTV / NAS）","从 U 盘或设备导入 JSON","粘贴 JSON 配置","手动添加单个影视 API","配置 TMDB 热榜"};
        new AlertDialog.Builder(this).setTitle("配置片源 · 无需 NAS").setItems(options,(d,n)->{
            if(n==0)pairPhone();else if(n==1)configureUrl();else if(n==2)pickFile();else if(n==3)pasteConfig();else if(n==4)addApi();else tmdbSettings();
        }).setNegativeButton("取消",null).show();
    }
    private void tmdbSettings(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("你的 TMDB API Read Access Token");input.setText(getPreferences(MODE_PRIVATE).getString("tmdb_token",""));
        new AlertDialog.Builder(this).setTitle("TMDB 电影 / 剧集 / 综艺榜")
            .setMessage("个人可在 themoviedb.org/settings/api 申请 Read Access Token，保存在电视私有设置，仅请求官方 HTTPS 元数据；无需 NAS，不代表可直接播放。留空关闭。")
            .setView(input).setPositiveButton("保存",(d,n)->{String token=input.getText().toString().trim();
                getPreferences(MODE_PRIVATE).edit().putString("tmdb_token",token).apply();tmdb=new TmdbClient(token);homeCache.clear();homeCacheTime.clear();controls();
                if(!token.isEmpty())loadHome(true);else if(!sites.isEmpty())loadHome(false);
            }).setNegativeButton("取消",null).show();
    }
    private Intent speechIntent(){
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3);i.putExtra(RecognizerIntent.EXTRA_PROMPT,"请说要搜索的影视名称");return i;
    }
    private void voiceSearch(){
        if(listening){stopSpeech();return;}
        try{if(SpeechRecognizer.isRecognitionAvailable(this)){
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},VOICE_PERMISSION);return;}
            startSpeech();return;
        }}catch(Exception ignored){}
        systemVoice();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==VOICE_PERMISSION){if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startSpeech();else systemVoice();}
    }
    private void startSpeech(){
        stopSpeech();try{
            speech=SpeechRecognizer.createSpeechRecognizer(this);final long session=++speechSession;listening=true;voiceButton.setText("停止");status.setText("正在等待麦克风…");
            speech.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(listening&&session==speechSession)status.setText("请说片名…");}
                public void onBeginningOfSpeech(){} public void onRmsChanged(float v){}public void onBufferReceived(byte[] b){}public void onEndOfSpeech(){if(listening&&session==speechSession)status.setText("正在识别…");}
                public void onError(int error){if(!listening||session!=speechSession)return;stopSpeech();new AlertDialog.Builder(MainActivity.this).setTitle("电视语音暂不可用").setMessage("可尝试系统语音界面，或用手机输入法语音发送片名。").setPositiveButton("系统语音",(d,n)->systemVoice()).setNeutralButton("手机搜索",(d,n)->pairSearch()).setNegativeButton("取消",null).show();}
                public void onResults(Bundle b){if(!listening||session!=speechSession)return;ArrayList<String> words=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);stopSpeech();if(words!=null&&!words.isEmpty())submitSearch(words.get(0));else status.setText("没有识别到片名");}
                public void onPartialResults(Bundle b){} public void onEvent(int type,Bundle b){}
            });speech.startListening(speechIntent());
        }catch(Exception e){stopSpeech();systemVoice();}
    }
    private void stopSpeech(){++speechSession;listening=false;if(speech!=null){try{speech.cancel();speech.destroy();}catch(Exception ignored){}speech=null;}if(voiceButton!=null)voiceButton.setText("语音");}
    private void systemVoice(){
        try{startActivityForResult(speechIntent(),VOICE_SEARCH);}
        catch(Exception e){new AlertDialog.Builder(this).setTitle("电视未提供应用语音识别").setMessage("遥控器小T按键由电视系统处理。可用手机键盘的语音输入，将片名直接发送给电视。").setPositiveButton("手机扫码搜索",(d,n)->pairSearch()).setNegativeButton("取消",null).show();}
    }
    private void submitSearch(String text){
        if(text==null||text.trim().isEmpty()||sites.isEmpty()||dead)return;
        String value=text.trim();if(value.length()>120)value=value.substring(0,120);query.setText(value);
        searchScope="";scopeButton.setText("全部源");searchAll();searchButton.requestFocus();
    }
    private void pairSearch(){
        closePair();
        try{
            java.net.InetAddress address=PairServer.privateAddress();
            if(address==null){Toast.makeText(this,"请让手机和电视连接同一个可信局域网",Toast.LENGTH_LONG).show();return;}
            pairing=new PairServer(address,(type,payload)->runOnUiThread(()->{
                closePair();if(pairDialog!=null)pairDialog.dismiss();if(!dead&&!isFinishing()&&type.equals("search"))submitSearch(payload);
            }),5*60*1000L,true);
            String url=pairing.address();LinearLayout body=vertical();body.setGravity(Gravity.CENTER_HORIZONTAL);body.setPadding(dp(18),dp(6),dp(18),dp(6));
            Bitmap qr=QrCode.bitmap(url,320);
            if(qr!=null){ImageView image=new ImageView(this);image.setImageBitmap(qr);body.addView(image,new LinearLayout.LayoutParams(dp(170),dp(170)));}
            TextView link=text(url,15);link.setTextColor(0xff7ad8ab);body.addView(link);
            body.addView(text("手机扫码，用手机输入法的麦克风说出影片名，再点搜索。仅本次有效，不需要安装手机应用。",14));
            pairDialog=new AlertDialog.Builder(this).setTitle("手机扫码搜索").setView(body).setNegativeButton("关闭",null).create();
            pairDialog.setOnDismissListener(d->closePair());pairDialog.show();
        }catch(Exception e){closePair();Toast.makeText(this,"暂时无法开启扫码搜索",Toast.LENGTH_LONG).show();}
    }
    private void pairPhone(){
        closePair();
        try{
            java.net.InetAddress address=PairServer.privateAddress();
            if(address==null){Toast.makeText(this,"请先让电视连接可信家庭 Wi-Fi 或有线局域网",Toast.LENGTH_LONG).show();return;}
            pairing=new PairServer(address,(type,payload)->runOnUiThread(()->{
                closePair();if(pairDialog!=null)pairDialog.dismiss();if(dead||isFinishing())return;
                String desc=type.equals("url")?"配置站点："+(CatalogClient.http(payload)?java.net.URI.create(payload).getHost():"地址格式无效"):"JSON 配置 "+payload.length()+" 字符";
                new AlertDialog.Builder(this).setTitle("收到手机配置").setMessage(desc+"\n确认替换当前配置？").setPositiveButton("确认",(d,n)->{
                    if(type.equals("url")){if(CatalogClient.http(payload))loadConfig(payload,true);else status.setText("配置地址无效");}else loadLocal(payload,true);
                }).setNegativeButton("取消",null).show();
            }),5*60*1000L);
            String url=pairing.address();LinearLayout body=vertical();body.setGravity(Gravity.CENTER_HORIZONTAL);body.setPadding(dp(18),dp(6),dp(18),dp(6));
            Bitmap qr=QrCode.bitmap(url,320);
            if(qr!=null){ImageView image=new ImageView(this);image.setImageBitmap(qr);body.addView(image,new LinearLayout.LayoutParams(dp(170),dp(170)));}
            TextView link=text(url,15);link.setTextColor(0xff7ad8ab);body.addView(link);
            TextView intro=text("手机和电视连同一个可信 Wi-Fi，扫码或浏览器打开地址。5分钟内有效、一次使用；提交后电视确认。",14);intro.setTextColor(0xffdce8f0);body.addView(intro);
            pairDialog=new AlertDialog.Builder(this).setTitle("手机扫码配置（无需 NAS）").setView(body).setNegativeButton("关闭",null).create();pairDialog.setOnDismissListener(d->closePair());pairDialog.show();
        }catch(Exception e){closePair();Toast.makeText(this,"暂时无法开启配对，仍可直接输入或U盘导入",Toast.LENGTH_LONG).show();}
    }
    private void closePair(){if(pairing!=null){pairing.close();pairing=null;}}
    private void filterDialog(){
        LinearLayout box=vertical();box.setPadding(dp(20),0,dp(20),0);
        android.widget.Spinner year=new android.widget.Spinner(this);String[] years={"不限年份","今年","近三年"};year.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,years));
        int current=java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);year.setSelection(minYear==0?0:minYear==current?1:2);
        android.widget.Spinner score=new android.widget.Spinner(this);String[] scores={"不限评分","6分及以上","7分及以上","8分及以上"};score.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,scores));score.setSelection(minRating==0?0:(int)minRating-5);
        android.widget.Spinner area=new android.widget.Spinner(this);String[] areas={"不限地区","大陆","中国香港","中国台湾","美国","韩国","日本"};area.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,areas));int choice=0;for(int i=1;i<areas.length;i++)if(areas[i].equals(areaFilter))choice=i;area.setSelection(choice);
        box.addView(year);box.addView(score);box.addView(area);
        new AlertDialog.Builder(this).setTitle("筛选已加载作品").setMessage("只筛选当前已加载结果。未提供年份、评分或地区的数据，在对应筛选启用时不计入。").setView(box).setPositiveButton("应用",(d,n)->{
            minYear=year.getSelectedItemPosition()==0?0:year.getSelectedItemPosition()==1?current:current-2;
            minRating=score.getSelectedItemPosition()==0?0:score.getSelectedItemPosition()+5;
            areaFilter=area.getSelectedItemPosition()==0?"":areas[area.getSelectedItemPosition()];applyFilters();Toast.makeText(this,"当前可见 "+visibleCount()+" 部",Toast.LENGTH_SHORT).show();
        }).setNeutralButton("清除",(d,n)->{minYear=0;minRating=0;areaFilter="";applyFilters();}).setNegativeButton("取消",null).show();
    }
    private boolean passes(Works.Work w){
        CatalogClient.Film f=w.primary();if(minYear>0){String y=Works.year(f.year);if(y.isEmpty()||Integer.parseInt(y)<minYear)return false;}
        if(minRating>0&&(!Double.isFinite(f.rating)||f.rating<minRating))return false;
        if(!areaFilter.isEmpty()&&!f.area.contains(areaFilter)&&!(areaFilter.equals("中国香港")&&f.area.contains("香港"))&&!(areaFilter.equals("中国台湾")&&f.area.contains("台湾")))return false;
        return true;
    }
    private void applyFilters(){for(java.util.Map.Entry<String,WorkCard> e:cards.entrySet())e.getValue().box.setVisibility(e.getKey().startsWith("history:")||e.getKey().startsWith("favorite:")||passes(e.getValue().work)?View.VISIBLE:View.GONE);
        if(homeMode){heroPinned=false;chooseHero();refreshRailFocus();}}
    private void refreshRailFocus(){
        View firstContent=null;
        for(int j=0;j<shelves.getChildCount();j++){Rail rail=rails.get(String.valueOf(shelves.getChildAt(j).getTag()));if(rail==null)continue;
            boolean first=true;View last=null;for(int i=0;i<rail.items.getChildCount();i++){
                View card=rail.items.getChildAt(i);card.setNextFocusLeftId(View.NO_ID);card.setNextFocusRightId(View.NO_ID);
                if(card.getVisibility()!=View.VISIBLE)continue;
                if(first){card.setNextFocusLeftId(card.getId());first=false;if(firstContent==null)firstContent=card;}
                last=card;
            }if(last!=null)last.setNextFocusRightId(last.getId());rail.container.setVisibility(first?View.GONE:View.VISIBLE);
        }
        View target=heroAction.isEnabled()?heroAction:firstContent;
        for(Button nav:navigation.values())nav.setNextFocusDownId(target==null?View.NO_ID:target.getId());
        if(firstContent!=null){heroAction.setNextFocusDownId(firstContent.getId());}
        Button active=navigation.get(currentSection);heroAction.setNextFocusUpId(active!=null?active.getId():homeButton.getId());
    }
    private int visibleCount(){int n=0;for(WorkCard c:cards.values())if(c.box.getVisibility()==View.VISIBLE)n++;return n;}
    private void configureUrl(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…/config.json");input.setText(getPreferences(MODE_PRIVATE).getString("config",""));
        input.setSelectAllOnFocus(true);input.setPadding(dp(20),dp(12),dp(20),dp(12));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("点播配置地址").setMessage("直接填入获授权的 TVBox/CatVod 配置；NAS 地址同样支持。仅加载兼容的 HTTP 接口，不执行第三方脚本。").setView(input)
                .setPositiveButton("连接",null).setNegativeButton("取消",null).create();
        d.setOnShowListener(x->{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String url=input.getText().toString().trim();
            if(!CatalogClient.http(url)){input.setError("请输入完整 HTTP(S) 配置地址");return;}
            d.dismiss();loadConfig(url,true);
        });input.requestFocus();});d.show();
    }
    private void pickFile(){
        try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_CONFIG);}
        catch(Exception e){Toast.makeText(this,"这台电视没有文件选择器，可使用配置地址或粘贴 JSON",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==VOICE_SEARCH){if(result==RESULT_OK&&data!=null){ArrayList<String> results=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(results!=null&&!results.isEmpty())submitSearch(results.get(0));else Toast.makeText(this,"没有识别到片名，请重试",Toast.LENGTH_SHORT).show();}return;}
        if(request!=PICK_CONFIG||result!=RESULT_OK||data==null||data.getData()==null)return;
        io.execute(()->{try(InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>2*1024*1024)throw new java.io.IOException("配置文件大于 2MB");out.write(buf,0,n);}
            String raw=new String(out.toByteArray(),StandardCharsets.UTF_8);
            runOnUiThread(()->loadLocal(raw,true));
        }catch(Exception e){runOnUiThread(()->status.setText("导入失败："+shortError(e)));}});
    }
    private void pasteConfig(){
        EditText input=new EditText(this);input.setMinLines(4);input.setHint("{\"sites\":[…]}");
        new AlertDialog.Builder(this).setTitle("粘贴 JSON 配置").setView(input)
            .setPositiveButton("导入",(d,w)->loadLocal(input.getText().toString(),true)).setNegativeButton("取消",null).show();
    }
    private void addApi(){
        LinearLayout fields=vertical();fields.setPadding(dp(20),0,dp(20),0);
        EditText name=new EditText(this);name.setHint("片源名称");EditText api=new EditText(this);api.setHint("https://…/api.php/provide/vod");api.setSingleLine(true);
        android.widget.Spinner type=new android.widget.Spinner(this);String[] types={"JSON（1）","XML（0）","CatVod HTTP（4）"};
        type.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,types));
        fields.addView(name);fields.addView(api);fields.addView(type);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("手动添加授权接口").setView(fields).setPositiveButton("添加",null).setNegativeButton("取消",null).create();
        d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String url=api.getText().toString().trim(),label=name.getText().toString().trim();if(!CatalogClient.http(url)||label.isEmpty()){api.setError("请填写名称及完整 HTTP(S) API");return;}
            try{JSONArray a=new JSONArray();for(CatalogClient.Site s:baseSites)a.put(Works.siteJson(s));
                a.put(new JSONObject().put("key","manual-"+System.currentTimeMillis()).put("name",label).put("type",new int[]{1,0,4}[type.getSelectedItemPosition()]).put("api",url).put("searchable",1));
                JSONObject config=new JSONObject().put("sites",a);if(!recommendations.isEmpty())config.put("recommendations_url",recommendations);
                d.dismiss();loadLocal(config.toString(),true);
            }catch(Exception e){api.setError("配置格式有误");}
        }));d.show();
    }
    private void loadSaved(){homeCache.clear();homeCacheTime.clear();loadStartupSources(true);}
    // A public, authorized, credential-free config may be bundled at build time.
    // User-selected preferences always win; a preset never silently replaces them.
    private void loadStartupSources(boolean refresh){
        String value=getPreferences(MODE_PRIVATE).getString("config",""),local=getPreferences(MODE_PRIVATE).getString("local_json","");
        if(!value.isEmpty()){loadConfig(value,refresh);return;}
        if(!local.isEmpty()){loadLocal(local,false);return;}
        try(InputStream in=getAssets().open("default-sources.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>2*1024*1024)throw new java.io.IOException("预置配置大于 2MB");out.write(buf,0,n);}
            String raw=new String(out.toByteArray(),StandardCharsets.UTF_8).trim();
            if(!raw.isEmpty()){
                // Require a concrete source list, not a multi-depot picker.
                JSONObject doc=new JSONObject(raw);
                if(doc.optJSONArray("sites")==null)throw new java.io.IOException("预置配置缺少 sites");
                CatalogClient.parseConfig(doc);
                loadLocal(raw,false);return;
            }
        }catch(java.io.FileNotFoundException missing){
            // Generic/public builds may intentionally omit a preset.
        }catch(Exception invalid){status.setText("预置配置无效，请使用配置片源");}
        configure();
    }
    private void loadLocal(String raw,boolean save){
        int token=++generation;status.setText("正在导入片源…");
        io.execute(()->{try{
            if(raw.length()>2*1024*1024)throw new java.io.IOException("配置大于2MB");
            String value=raw.trim();if(value.startsWith("\uFEFF"))value=value.substring(1).trim();
            JSONObject doc=value.startsWith("[")?new JSONObject().put("sites",new JSONArray(value)):new JSONObject(value);
            if(doc.optJSONArray("sites")==null&&doc.optJSONArray("urls")!=null){chooseDepot(doc,"",token,0);return;}
            CatalogClient.Config cfg=CatalogClient.parseConfig(doc);
            JSONArray a=new JSONArray();for(CatalogClient.Site s:cfg.sites)a.put(Works.siteJson(s));
            JSONObject sanitized=new JSONObject().put("sites",a);if(!cfg.recommendations.isEmpty())sanitized.put("recommendations_url",cfg.recommendations);
            runOnUiThread(()->applyConfig(cfg,token,"",sanitized.toString(),save));
        }catch(Exception e){failure(token,"配置导入失败",e);}});
    }
    private void loadConfig(String address,boolean save){loadConfig(address,save,0);}
    private void loadConfig(String address,boolean save,int depth){
        int token=++generation;status.setText("正在加载片源…");
        io.execute(()->{try{
            JSONObject doc=CatalogClient.get(address,Collections.emptyMap());
            if(doc.optJSONArray("sites")==null&&doc.optJSONArray("urls")!=null&&depth<3){chooseDepot(doc,address,token,depth);return;}
            CatalogClient.Config cfg=CatalogClient.parseConfig(doc,address);
            runOnUiThread(()->applyConfig(cfg,token,address,"",save));
        }catch(Exception e){
            String cached=getPreferences(MODE_PRIVATE).getString("cached_json","");
            String saved=getPreferences(MODE_PRIVATE).getString("config","");
            if(address.equals(saved)&&!cached.isEmpty())runOnUiThread(()->{if(!stale(token)){
                Toast.makeText(this,"远端配置暂不可用，使用上次成功的片源列表",Toast.LENGTH_LONG).show();loadLocal(cached,false);
            }});
            else failure(token,"配置加载失败",e);
        }});
    }
    private void chooseDepot(JSONObject doc,String base,int token,int depth)throws Exception{
        JSONArray urls=doc.getJSONArray("urls");List<String> names=new ArrayList<>(),addresses=new ArrayList<>();
        for(int i=0;i<Math.min(100,urls.length());i++){
            JSONObject o=urls.optJSONObject(i);if(o==null)continue;String u=o.optString("url");if(!CatalogClient.http(u)&&CatalogClient.http(base))u=CatalogClient.resolve(base,u);
            if(CatalogClient.http(u)){names.add(o.optString("name","配置 "+(i+1)));addresses.add(u);}
        }
        if(names.isEmpty())throw new java.io.IOException("多仓配置没有有效 HTTP(S) 地址");
        runOnUiThread(()->{if(!stale(token))new AlertDialog.Builder(this).setTitle("选择一个点播配置").setItems(names.toArray(new String[0]),(d,n)->loadConfig(addresses.get(n),true,depth+1)).setNegativeButton("取消",(d,n)->status.setText("未更换片源")).show();});
    }
    private void applyConfig(CatalogClient.Config cfg,int token,String url,String local,boolean save){
        if(stale(token))return;
        baseSites=cfg.sites;refreshCandidateOverlay();recommendations=cfg.recommendations;searchScope="";scopeButton.setText("全部源");sourceHealth.clear();homeCache.clear();homeCacheTime.clear();selected=0;
        try{
            JSONArray cached=new JSONArray();for(CatalogClient.Site site:cfg.sites)cached.put(Works.siteJson(site));
            JSONObject c=new JSONObject().put("sites",cached);if(!cfg.recommendations.isEmpty())c.put("recommendations_url",cfg.recommendations);
            android.content.SharedPreferences.Editor e=getPreferences(MODE_PRIVATE).edit().putString("cached_json",c.toString());
            if(save)e.putString("config",url).putString("local_json",local);e.apply();
        }catch(Exception ignored){}
        category="";categoryName="全部";categories=Collections.emptyList();searchMode=false;
        sourceButton.setText(sites.get(0).name);categoryButton.setText("全部");controls();if(settingsButton.hasFocus())homeButton.requestFocus();
        if(cfg.skipped>0)Toast.makeText(this,"已跳过 "+cfg.skipped+" 个不兼容来源",Toast.LENGTH_LONG).show();
        loadHome(false);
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
        CatalogClient.Site site=sites.get(selected);int token=++generation;searchMode=false;homeMode=false;composingSearch=false;stopSuggestions();searchingUi=false;selectSection("片源浏览");controls();status.setText("正在加载 "+site.name+" …");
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
                    category=c;categoryName=n;categoryButton.setText(n);page=p.page;pageCount=p.pageCount;searchingUi=false;selectSection("片源浏览");
                    display(p.films,site.name+" · "+n+" · 第 "+page+"/"+pageCount+" 页 · "+p.films.size()+" 项");
                });
            }catch(Exception e){failure(token,"片源暂不可用",e);}
        });
    }
    private void chooseSearchScope(){
        List<CatalogClient.Site> selectable=new ArrayList<>();for(CatalogClient.Site site:sites)if(site.searchable)selectable.add(site);
        String[] labels=new String[selectable.size()+1];labels[0]="全部可搜索片源";int checked=0;
        for(int i=0;i<selectable.size();i++){labels[i+1]=selectable.get(i).name;if(selectable.get(i).key.equals(searchScope))checked=i+1;}
        new AlertDialog.Builder(this).setTitle("搜索范围").setSingleChoiceItems(labels,checked,(d,n)->{
            searchScope=n==0?"":selectable.get(n-1).key;scopeButton.setText(n==0?"全部源":"单片源");d.dismiss();
            if(!query.getText().toString().trim().isEmpty())searchAll();
        }).setNegativeButton("取消",null).show();
    }
    private void searchAll(){
        String keyword=query.getText().toString().trim();if(keyword.isEmpty()){showSearchAssist();return;}
        List<CatalogClient.Site> snapshot=new ArrayList<>();for(CatalogClient.Site site:sites)if(site.searchable&&(searchScope.isEmpty()||searchScope.equals(site.key)))snapshot.add(site);
        if(snapshot.isEmpty()){status.setText("没有启用搜索的片源");return;}
        searchMode=true;homeMode=false;composingSearch=false;stopSuggestions();searchingUi=true;rememberSearch(keyword);selectSection("搜索");int token=++generation;clearGrid();scroll.scrollTo(0,0);
        status.setText("跨 "+snapshot.size()+" 个片源搜索…");controls();
        io.execute(()->{
            CompletionService<SearchPage> cs=new ExecutorCompletionService<>(searchPool);
            List<Future<SearchPage>> pending=new ArrayList<>();
            for(CatalogClient.Site site:snapshot)pending.add(cs.submit(()->searchPage(site,keyword,1,token)));
            SearchCoverage coverage=new SearchCoverage();
            int finished=0;
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            try{
                while(finished<pending.size() && !dead && generation==token){
                    long left=end-System.nanoTime();if(left<=0)break;
                    Future<SearchPage> f=cs.poll(Math.min(left,TimeUnit.MILLISECONDS.toNanos(250)),TimeUnit.NANOSECONDS);
                    if(f==null)continue;
                    finished++;
                    List<CatalogClient.Film> batch=Collections.emptyList();
                    try{
                        SearchPage r=f.get();
                        if(r.number==1)runOnUiThread(()->{if(!stale(token))sourceHealth.put(r.site.key,r.page==null?"检索失败 / 超时":"检索响应 · "+r.page.films.size()+" 条（仅目录）");});
                        if(r.page==null)coverage.failed(r.site,r.number);
                        else{
                            SearchCoverage.Batch accepted=coverage.accept(r.site,r.number,r.page);
                            batch=accepted.films;
                            if(accepted.nextPage>0 && !dead && generation==token)
                                pending.add(cs.submit(()->searchPage(r.site,keyword,accepted.nextPage,token)));
                        }
                    }catch(Exception ignored){/* canceled work is not a successful source */}
                    final List<CatalogClient.Film> visible=batch;
                    final String progress=coverage.status(snapshot.size(),false);
                    runOnUiThread(()->{if(!stale(token)){
                        for(CatalogClient.Film film:visible)appendFilm(film,"");
                        status.setText("搜索："+keyword+" · "+cards.size()+" 部 · "+progress);
                    }});
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();}
            finally{for(Future<?> f:pending)if(!f.isDone())f.cancel(true);}
            final String result=coverage.status(snapshot.size(),true);
            runOnUiThread(()->{if(!stale(token)){sortUnified(keyword,true);status.setText("搜索："+keyword+" · "+cards.size()+" 部 · "+result);}});
        });
    }
    private static final class SearchPage{
        final CatalogClient.Site site;final int number;final CatalogClient.Page page;
        SearchPage(CatalogClient.Site site,int number,CatalogClient.Page page){this.site=site;this.number=number;this.page=page;}
    }
    private SearchPage searchPage(CatalogClient.Site site,String keyword,int page,int token){
        if(dead||generation!=token)return new SearchPage(site,page,null);
        try{return new SearchPage(site,page,CatalogClient.page(site,"",keyword,page));}
        catch(Exception e){return new SearchPage(site,page,null);}
    }
    private void lookupRecommendation(CatalogClient.Film film){
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(film.title)
            .setMessage("热榜只提供资料，不代表现有片源能够播放。\n"+film.remarks+"\n"+film.description)
            .setPositiveButton("搜索片源",(x,y)->{searchScope="";scopeButton.setText("全部源");query.setText(film.title);searchAll();})
            .setNegativeButton("返回",null);
        if(!film.originalTitle.isEmpty()&&!film.originalTitle.equals(film.title))
            d.setNeutralButton("按原名搜索",(x,y)->{searchScope="";scopeButton.setText("全部源");query.setText(film.originalTitle);searchAll();});
        d.show();
    }
    private void showHealth(){
        StringBuilder b=new StringBuilder("只检查目录或关键词是否有响应，不代表视频一定能播放。\n");
        for(CatalogClient.Site site:sites)
            b.append("\n").append(site.name).append("：").append(sourceHealth.containsKey(site.key)?sourceHealth.get(site.key):extensionKeys.contains(site.key)?"扩展源 · 待检索":"未检查");
        new AlertDialog.Builder(this).setTitle("片源状态").setMessage(b.toString())
            .setPositiveButton("重新检查首页",(d,w)->{homeCache.clear();homeCacheTime.clear();loadHome(false);}).setNegativeButton("关闭",null).show();
    }
    private void heading(String label){
        TextView h=text(label,20);h.setTextColor(ACCENT);h.setTypeface(null,Typeface.BOLD);h.setPadding(dp(5),dp(16),dp(5),dp(6));
        GridLayout.LayoutParams gp=new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),GridLayout.spec(0,columns));
        gp.width=-1;gp.height=-2;h.setLayoutParams(gp);grid.addView(h);
    }
    private int addHistory(int limit,boolean includeFinished){
        List<CatalogClient.Film> recent=new ArrayList<>();
        for(HistoryStore.Entry e:history.list())try{CatalogClient.Film f=e.film(sites);if(f!=null&&(includeFinished||!e.finished())){recent.add(f);if(recent.size()>=limit)break;}}catch(Exception ignored){}
        if(!recent.isEmpty()){if(!homeMode)heading(includeFinished?"观看记录":"继续观看");for(CatalogClient.Film f:recent)appendFilm(f,"history:");}
        return recent.size();
    }
    private void showFavorites(boolean check){
        if(sites.isEmpty()){status.setText("请先添加片源");return;}
        int token=++generation;homeMode=false;searchMode=true;composingSearch=false;stopSuggestions();searchingUi=false;selectSection("收藏");clearGrid();controls();scroll.scrollTo(0,0);
        List<Favorites.Entry> lookup=new ArrayList<>();
        for(Favorites.Entry e:favorites.list())try{CatalogClient.Film f=e.film(sites);if(f!=null){appendFilm(f,"favorite:");if(lookup.size()<30)lookup.add(e);}}catch(Exception ignored){}
        status.setText("收藏 · "+cards.size()+" 部"+(check?" · 检查最新集数（最多30部）":""));
        if(!check)return;
        List<CatalogClient.Site> snapshot=new ArrayList<>(sites);
        io.execute(()->{CompletionService<String[]> cs=new ExecutorCompletionService<>(searchPool);List<Future<String[]>> fs=new ArrayList<>();
            for(Favorites.Entry e:lookup)fs.add(cs.submit(()->{
                CatalogClient.Film f=e.film(snapshot);if(f==null)return new String[]{e.key,"源已更换"};
                CatalogClient.Film detail=CatalogClient.detail(f);Map<String,Integer> count=new java.util.HashMap<>();for(CatalogClient.Episode ep:CatalogClient.episodes(detail))count.put(ep.flag,count.containsKey(ep.flag)?count.get(ep.flag)+1:1);
                int max=0;for(int size:count.values())max=Math.max(max,size);
                return new String[]{e.key,max>e.count&&e.count>0?"有更新 · "+max+" 集":"目录 "+max+" 集"};
            }));
            int done=0,errors=0;long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            try{while(done<fs.size()&&!dead&&generation==token){long left=end-System.nanoTime();if(left<=0)break;Future<String[]> f=cs.poll(Math.min(left,TimeUnit.MILLISECONDS.toNanos(250)),TimeUnit.NANOSECONDS);if(f==null)continue;done++;
                try{String[] result=f.get();runOnUiThread(()->{if(!stale(token)){WorkCard card=cards.get("favorite:"+result[0]);if(card!=null)card.small.setText(card.work.subtitle()+" · "+result[1]);}});}catch(Exception e){errors++;}
            }}catch(InterruptedException e){Thread.currentThread().interrupt();}finally{for(Future<?> f:fs)if(!f.isDone())f.cancel(true);}
            int checked=done,failed=errors;runOnUiThread(()->{if(!stale(token))status.setText("收藏 · "+cards.size()+" 部 · "+(checked-failed)+"/"+lookup.size()+" 个更新检查成功"+(failed>0?" · "+failed+" 失败":"")+(checked<lookup.size()?" · 部分超时":""));});
        });
    }
    private void showHistory(){
        if(sites.isEmpty()){status.setText("请先添加片源");return;}
        generation++;homeMode=false;searchMode=true;composingSearch=false;stopSuggestions();searchingUi=false;selectSection("历史");clearGrid();scroll.scrollTo(0,0);controls();
        int n=addHistory(100,true);status.setText(n==0?"暂无观看记录":"观看记录 · "+n+" 部");
    }
    private void group(String label,List<CatalogClient.Film> films,int limit){
        for(int i=0;i<Math.min(limit,films.size());i++)appendFilm(films.get(i),"");
    }
    private void loadHome(boolean trendingOnly){loadHome(trendingOnly,"");}
    private void loadHome(boolean trendingOnly,String genre){
        if(sites.isEmpty()&&!tmdb.enabled()){configure();return;}
        boolean realTrending=trendingOnly&&(tmdb.enabled()||!recommendations.isEmpty());
        int token=++generation;homeMode=true;searchMode=false;composingSearch=false;stopSuggestions();searchingUi=false;selectSection(trendingOnly?"热榜":genre.isEmpty()?"首页":genre);clearGrid();scroll.scrollTo(0,0);controls();
        if(!trendingOnly&&genre.isEmpty()){addHistory(12,false);historyStamp=historyStamp();}
        String cacheKey=trendingOnly?"trending":genre;
        List<HomeGroup> cached=homeCache.get(cacheKey);Long cachedAt=homeCacheTime.get(cacheKey);
        if(cached!=null){
            for(HomeGroup g:cached)group(g.name,g.films,20);
            sortUnified("",true,false);chooseHero();refreshRailFocus();
            if(cachedAt!=null&&System.currentTimeMillis()-cachedAt<5*60*1000L)return;
        }

        List<CatalogClient.Site> snapshot=new ArrayList<>();
        if(!realTrending){for(CatalogClient.Site site:sites){if(extensionKeys.contains(site.key))continue;if(snapshot.size()>=24)break;snapshot.add(site);}sourceHealth.clear();}
        String rec=genre.equals("综艺")?"":recommendations;final TmdbClient direct=tmdb;
        List<String> trends=direct.enabled()?(genre.equals("综艺")?Collections.singletonList("variety"):genre.equals("电影")?Collections.singletonList("movie"):genre.equals("剧集")?Collections.singletonList("tv"):java.util.Arrays.asList("movie","tv","variety")):rec.isEmpty()?Collections.emptyList():genre.equals("电影")?Collections.singletonList("movie"):genre.equals("剧集")?Collections.singletonList("tv"):java.util.Arrays.asList("movie","tv");
        int extra=(!trendingOnly&&genre.isEmpty())?Math.min(4,snapshot.size())*3:0;
        int total=snapshot.size()+trends.size()+extra;final String homeLabel=realTrending?"TMDB 热榜":trendingOnly?"多源推荐":genre.isEmpty()?"推荐首页":genre+" · 各源最新";
        status.setText("正在加载"+homeLabel+" · "+snapshot.size()+" 个来源");
        io.execute(()->{
            CompletionService<HomeGroup> cs=new ExecutorCompletionService<>(searchPool);
            List<Future<HomeGroup>> pending=new ArrayList<>();
            Map<String,java.util.concurrent.FutureTask<CatalogClient.Page>> indexes=new java.util.LinkedHashMap<>();
            for(CatalogClient.Site site:snapshot)indexes.put(site.key,new java.util.concurrent.FutureTask<>(()->CatalogClient.homeIndex(site)));
            for(String kind:trends)pending.add(cs.submit(()->{
                String name=kind.equals("movie")?"热门电影 · TMDB":kind.equals("variety")?"热门综艺 · TMDB":"热播剧集 · TMDB";
                try{CatalogClient.Trending t=direct.enabled()?direct.trending(kind):CatalogClient.trending(rec,kind);return new HomeGroup("tmdb-"+kind,name,t.stale?"缓存":"点击查找片源",t.films,true,true);}
                catch(Exception e){return new HomeGroup("tmdb-"+kind,name,shortError(e),Collections.emptyList(),false,true);}
            }));
            for(CatalogClient.Site site:snapshot)pending.add(cs.submit(()->{
                if(dead||generation!=token)return new HomeGroup(site.key,site.name,"取消",Collections.emptyList(),false,false);
                long started=System.nanoTime();
                try{java.util.concurrent.FutureTask<CatalogClient.Page> index=indexes.get(site.key);index.run();CatalogClient.Page p=CatalogClient.sourceHome(site,genre,index.get());return new HomeGroup(site.key,site.name,p.films.size()+" 项 · "+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started)+"ms",p.films,true,false);}
                catch(Exception e){return new HomeGroup(site.key,site.name,shortError(e),Collections.emptyList(),false,false);}
            }));
            // Reuse each source index for three category requests; avoid fetching the same index for each shelf.
            if(extra>0)for(int i=0;i<Math.min(4,snapshot.size());i++){
                final CatalogClient.Site site=snapshot.get(i);
                for(String kind:new String[]{"电影","剧集","综艺"})pending.add(cs.submit(()->{
                    if(dead||generation!=token)return new HomeGroup(site.key+"|"+kind,site.name,"取消",Collections.emptyList(),false,false);
                    try{java.util.concurrent.FutureTask<CatalogClient.Page> index=indexes.get(site.key);index.run();CatalogClient.Page page=CatalogClient.sourceHome(site,kind,index.get());return new HomeGroup(site.key+"|"+kind,site.name+" · "+kind,page.films.size()+" 项",page.films,true,false);}
                    catch(Exception e){return new HomeGroup(site.key+"|"+kind,site.name+" · "+kind,shortError(e),Collections.emptyList(),false,false);}
                }));
            }
            List<HomeGroup> successful=new ArrayList<>();int done=0,items=0,failed=0;long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            try{
                while(done<pending.size()&&!dead&&generation==token){
                    long left=end-System.nanoTime();if(left<=0)break;
                    Future<HomeGroup> future=cs.poll(Math.min(left,TimeUnit.MILLISECONDS.toNanos(250)),TimeUnit.NANOSECONDS);
                    if(future==null)continue;
                    done++;
                    try{
                        HomeGroup g=future.get();if(!g.ok)failed++;else if(!g.films.isEmpty())successful.add(g);
                        int limit=20;
                        items+=Math.min(limit,g.films.size());
                        final int d=done,n=items;
                        runOnUiThread(()->{if(!stale(token)){
                            if(!g.metadata&&!g.key.contains("|"))sourceHealth.put(g.key,g.ok?"目录可访问 · "+g.info:"失败 · "+g.info);
                            group(g.name+(g.metadata?"（"+g.info+"）":genre.isEmpty()?" · 来源首页":" · "+genre+"最新"),g.films,limit);
                            chooseHero();refreshRailFocus();status.setText(homeLabel+" · "+workCount()+" 部 / "+n+" 条 · "+d+"/"+total+" 个目录已返回");
                        }});
                    }catch(Exception e){failed++;}
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();}
            finally{for(Future<?> f:pending)if(!f.isDone())f.cancel(true);for(Future<?> f:indexes.values())if(!f.isDone())f.cancel(true);}
            final int n=items,d=done,f=failed;
            runOnUiThread(()->{if(!stale(token)){
                if(!realTrending)for(CatalogClient.Site site:snapshot)if(!sourceHealth.containsKey(site.key))sourceHealth.put(site.key,"未在45秒内响应");
                if(realTrending&&n==0&&!sites.isEmpty()){Toast.makeText(this,"TMDB 热榜暂不可用，改为显示来源推荐",Toast.LENGTH_LONG).show();loadHome(false,genre);return;}
                if(!successful.isEmpty()){homeCache.put(cacheKey,new ArrayList<>(successful));homeCacheTime.put(cacheKey,System.currentTimeMillis());}
                if(!realTrending)sortUnified("",true,false);chooseHero();refreshRailFocus();
                if(heroWork==null){if(workCount()==0&&cards.size()>0)hero.setVisibility(View.GONE);heroTitle.setText("暂时没有可展示内容");heroDescription.setText("请在「我的」中检查片源，或使用搜索。");}
                status.setText(homeLabel+" · "+workCount()+" 部 / "+n+" 条 · "+(d-f)+"/"+total+" 目录成功"+(f>0?" · "+f+" 失败":"")+(d<total?" · "+(total-d)+" 超时":"")+(n==0?" · 暂无可展示内容":"")+(realTrending?" · 热榜仅用于检索":sites.size()>snapshot.size()?" · 扩展源参与搜索":"")+(recommendations.isEmpty()&&!direct.enabled()&&genre.isEmpty()?" · 可配置 TMDB 热榜":""));
            }});
        });
    }
    private int cardWidth(){return Math.max(dp(76),(getResources().getDisplayMetrics().widthPixels-dp(44+10*cardCount))/cardCount);}
    private void sortUnified(String keyword,boolean latest){sortUnified(keyword,latest,false);}
    private void sortUnified(String keyword,boolean latest,boolean bySources){
        List<WorkCard> sorted=new ArrayList<>();WorkCard focused=null;
        for(java.util.Map.Entry<String,WorkCard> entry:cards.entrySet())if(!entry.getKey().startsWith("history:")){
            sorted.add(entry.getValue());if(entry.getValue().box.hasFocus())focused=entry.getValue();
        }
        String normalized=Works.normal(keyword);
        sorted.sort((a,b)->{
            if(!normalized.isEmpty()){
                boolean ax=Works.normal(a.work.primary().title).equals(normalized),bx=Works.normal(b.work.primary().title).equals(normalized);
                if(ax!=bx)return ax?-1:1;int c=Integer.compare(b.work.sources(),a.work.sources());if(c!=0)return c;
            }
            if(bySources){int c=Integer.compare(b.work.sources(),a.work.sources());if(c!=0)return c;}
            if(latest){int c=b.work.latest().compareTo(a.work.latest());if(c!=0)return c;}
            if(a.work.primary().site.type==9&&b.work.primary().site.type==9)return Integer.compare(a.work.primary().rank,b.work.primary().rank);
            return homeMode?a.work.key.compareTo(b.work.key):0;
        });
        int y=scroll.getScrollY();
        Map<ViewGroup,List<WorkCard>> parents=new java.util.LinkedHashMap<>();
        for(WorkCard card:sorted)if(card.box.getParent() instanceof ViewGroup)parents.computeIfAbsent((ViewGroup)card.box.getParent(),k->new ArrayList<>()).add(card);
        for(Map.Entry<ViewGroup,List<WorkCard>> entry:parents.entrySet()){ViewGroup parent=entry.getKey();for(WorkCard card:entry.getValue())parent.removeView(card.box);for(WorkCard card:entry.getValue())parent.addView(card.box);}
        if(homeMode)refreshRailFocus();scheduleVisibleImages();final WorkCard target=focused;final int token=generation;scroll.post(()->{if(!stale(token)){if(target!=null)target.box.requestFocus();else scroll.scrollTo(0,y);}});
    }
    private void clearGrid(){failedImages.clear();grid.removeAllViews();shelves.removeAllViews();rails.clear();cards.clear();heroWork=null;heroPinned=false;heroUrl="";heroPoster.setTag("");heroBackdrop.setTag("");heroPoster.setImageDrawable(null);heroBackdrop.setImageDrawable(null);heroEyebrow.setText("发现好片");heroTitle.setText("正在加载");heroMeta.setText("");heroDescription.setText("正在获取影视目录…");heroAction.setEnabled(false);}
    private int workCount(){int n=0;for(String k:cards.keySet())if(!k.startsWith("history:"))n++;return n;}
    private void display(List<CatalogClient.Film> films,String label){
        clearGrid();status.setText(label+(films.isEmpty()?" · 暂无内容":""));
        for(CatalogClient.Film film:films)appendFilm(film,"");
        scroll.scrollTo(0,0);controls();
    }
    private final class WorkCard {
        final Works.Work work;final LinearLayout box;final TextView small;final ImageView image;String shownPoster="";
        WorkCard(Works.Work w,String prefix){
            work=w;boolean resume=homeMode&&prefix.equals("history:");int width=resume?dp(225):cardWidth();CatalogClient.Film f=w.primary();
            box=vertical();box.setId(View.generateViewId());box.setGravity(Gravity.TOP);box.setFocusable(true);box.setFocusableInTouchMode(true);box.setClickable(true);
            box.setBackground(focusBackground());box.setPadding(dp(3),dp(3),dp(3),dp(4));
            if(homeMode){LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(width,-2);rp.setMargins(dp(4),dp(3),dp(6),dp(3));box.setLayoutParams(rp);}
            else{GridLayout.LayoutParams gp=new GridLayout.LayoutParams();gp.width=width;gp.height=-2;gp.setMargins(dp(5),dp(5),dp(5),dp(5));box.setLayoutParams(gp);}
            image=new ImageView(MainActivity.this);image.setBackground(shape(0xff283344,0));image.setClipToOutline(true);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            TextView title=text(f.title,14);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(4),dp(4),dp(2),0);
            small=text("",11);small.setSingleLine(true);small.setEllipsize(android.text.TextUtils.TruncateAt.END);small.setTextColor(0xffaab5c7);small.setPadding(dp(4),0,dp(2),0);
            if(resume){
                box.setOrientation(LinearLayout.HORIZONTAL);box.setGravity(Gravity.CENTER_VERTICAL);
                box.addView(image,new LinearLayout.LayoutParams(dp(51),dp(76)));
                LinearLayout detail=vertical();detail.setGravity(Gravity.CENTER_VERTICAL);detail.addView(title);detail.addView(small);
                HistoryStore.Entry e=history.find(w.key);
                if(e!=null&&e.duration>0){android.widget.ProgressBar progress=new android.widget.ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgress((int)Math.min(1000,1000.0*e.position/e.duration));detail.addView(progress,new LinearLayout.LayoutParams(-1,dp(7)));}
                box.addView(detail,new LinearLayout.LayoutParams(0,dp(76),1));
            }else{
                box.addView(image,new LinearLayout.LayoutParams(-1,(int)((width-dp(6))*1.42f)));box.addView(title);box.addView(small);
            }
            box.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->scheduleVisibleImages());box.setOnClickListener(v->openOrLookup(work));box.setOnFocusChangeListener((v,foc)->{v.animate().scaleX(foc?1.035f:1f).scaleY(foc?1.035f:1f).setDuration(120).start();v.setTranslationZ(foc?dp(5):0);if(foc&&homeMode&&hero.getVisibility()==View.VISIBLE){heroPinned=true;updateHero(work);}});update();
        }
        void update(){String p=work.poster();if(!p.equals(shownPoster)){shownPoster=p;image.setImageDrawable(null);image.setTag(p);scheduleVisibleImages();}
            small.setText(HomePresentation.cardMeta(work));
            box.setContentDescription(work.primary().title+"，"+work.subtitle());}
    }
    private void appendFilm(CatalogClient.Film f,String prefix){
        if(!TvShelves.key(f,"").isEmpty()&&!f.title.isEmpty()&&f.title.length()<=120){knownTitles.add(f.title);if(knownTitles.size()>500)knownTitles.remove(knownTitles.iterator().next());}
        String key=prefix+Works.key(f);WorkCard item=cards.get(key);
        if(item!=null){if(item.work.add(f)){item.update();if(heroWork==item.work)updateHero(item.work);item.box.setVisibility(prefix.equals("history:")||prefix.equals("favorite:")||passes(item.work)?View.VISIBLE:View.GONE);}return;}
        String shelfKey=homeMode?TvShelves.key(f,prefix):"";
        if(homeMode&&(shelfKey.isEmpty()||cards.size()>=240))return;
        Rail rail=homeMode?railFor(shelfKey):null;if(rail!=null&&rail.items.getChildCount()>=40)return;
        WorkCard card=new WorkCard(new Works.Work(f),prefix);cards.put(key,card);
        if(rail!=null){rail.items.addView(card.box);}
        else grid.addView(card.box);card.box.setVisibility(prefix.equals("history:")||prefix.equals("favorite:")||passes(card.work)?View.VISIBLE:View.GONE);
        if(homeMode)refreshRailFocus();
    }
    private void openWork(Works.Work work){
        try{
            JSONObject doc=Works.packageWork(work);JSONArray configured=new JSONArray();
            for(CatalogClient.Site site:sites){if(configured.length()>=40)break;configured.put(Works.siteJson(site));}
            startActivity(new Intent(this,DetailActivity.class).putExtra("work",doc.toString()).putExtra("sites",configured.toString()));
        }catch(Exception e){status.setText("影片信息不可用："+shortError(e));}
    }
    private void scheduleVisibleImages(){
        if(imagePassPending||dead||scroll==null)return;imagePassPending=true;
        scroll.post(()->{
            imagePassPending=false;if(dead)return;
            android.graphics.Rect bounds=new android.graphics.Rect();
            for(WorkCard card:cards.values())if(card.box.getVisibility()==View.VISIBLE&&card.image.getGlobalVisibleRect(bounds)&&card.image.getDrawable()==null)
                poster(card.shownPoster,card.image);
        });
    }
    private void poster(String url,ImageView view){
        view.setTag(url);if(url.isEmpty())return;Bitmap cached=cache.get(url);if(cached!=null){view.setImageBitmap(cached);return;}
        int token=generation;String requestKey=token+"|"+url;if(failedImages.contains(requestKey))return;
        List<ImageView> waiting=imageWaiters.computeIfAbsent(requestKey,k->new ArrayList<>());
        if(!waiting.contains(view))waiting.add(view);if(!loadingImages.add(requestKey))return;
        images.execute(()->{
            Bitmap result=null;
            try{
                if(dead||token!=generation)return;
                byte[] data=CatalogClient.bytes(url,3*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,o);if(o.outWidth<=0||o.outHeight<=0)return;
                o.inSampleSize=1;while(o.outWidth/o.inSampleSize>480||o.outHeight/o.inSampleSize>720)o.inSampleSize*=2;
                o.inJustDecodeBounds=false;result=BitmapFactory.decodeByteArray(data,0,data.length,o);
                if(result!=null)cache.put(url,result);
            }catch(Exception ignored){}finally{
                final Bitmap bitmap=result;runOnUiThread(()->{
                    loadingImages.remove(requestKey);List<ImageView> list=imageWaiters.remove(requestKey);if(bitmap==null&&!stale(token))failedImages.add(requestKey);
                    if(bitmap!=null&&!stale(token)&&list!=null)for(ImageView target:list)if(url.equals(target.getTag()))target.setImageBitmap(bitmap);
                });
            }
        });
    }
    private String historyStamp(){StringBuilder stamp=new StringBuilder();for(HistoryStore.Entry e:history.list())stamp.append(e.key).append(e.episode).append(e.position).append('|');return stamp.toString();}
    @Override protected void onResume(){super.onResume();if(history==null||!homeMode||!"首页".equals(currentSection))return;
        String next=historyStamp();if(next.equals(historyStamp))return;historyStamp=next;
        Rail previous=rails.remove("continue");if(previous!=null)shelves.removeView(previous.container);
        cards.entrySet().removeIf(e->e.getKey().startsWith("history:"));addHistory(12,false);refreshRailFocus();scheduleVisibleImages();
    }
    @Override public void onBackPressed(){if((!homeMode||!"首页".equals(currentSection))&&!sites.isEmpty())loadHome(false);else super.onBackPressed();}
    @Override protected void onStop(){stopSpeech();closePair();if(pairDialog!=null&&pairDialog.isShowing())pairDialog.dismiss();super.onStop();}
    @Override protected void onDestroy(){stopSpeech();stopSuggestions();suggestIo.shutdownNow();closePair();dead=true;generation++;io.shutdownNow();searchPool.shutdownNow();images.shutdownNow();super.onDestroy();}
}
