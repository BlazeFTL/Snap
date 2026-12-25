package com.blazeftl.snag;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.util.*;
import org.json.*;

public class Main extends Activity {
  static final int P=0xff5e35b1,BG=0xfff6f5fa,INK=0xff1c1b22,SUB=0xff49454f,LINE=0xffcac4d0,TONAL=0xffefe8fb;
  static final String HOME="file:///android_asset/home.html";
  static class Tab{WebView w;volatile String url=HOME;final Media media=new Media();}
  final List<Tab> tabs=new ArrayList<>();
  final Handler h=new Handler(Looper.getMainLooper());
  Tab cur;WebView trap;FrameLayout host;EditText bar;TextView count,badge;FrameLayout dl;Wave prog;int found;final Pages pages=new Pages(this);AdBlock ads;SharedPreferences sp;boolean asking;Runnable resumed;Dialog lists;
  final String bridge="_s"+Long.toHexString(new Random().nextLong());
  String startJs="";

  protected void onCreate(Bundle state){
    super.onCreate(state);
    sp=getSharedPreferences("p",0);
    ads=new AdBlock(getFilesDir());ads.enabled=sp.getBoolean("adblock",true);ads.update(false);
    Task.load(this);
    try(InputStream in=getAssets().open("scriptlets.js")){
      Scanner sc=new Scanner(in,"UTF-8").useDelimiter("\\A");
      startJs="(()=>{const B=window."+bridge+",h=location.hostname;if(!B||!h)return;const P=JSON.parse,T=setTimeout.bind(window),d=P(B.page(h));\n"
        +sc.next()+"\nif(d.s.length)snagRun(d.s);"
        +"const sh=new CSSStyleSheet(),add=a=>{for(const s of a){const i=s.indexOf(':style(');try{sh.insertRule(i<0?s+'{display:none!important}':s.slice(0,i)+'{'+s.slice(i+7,-1)+'}',sh.cssRules.length)}catch(e){}}},"
        +"use=()=>{if(!document.adoptedStyleSheets.includes(sh))document.adoptedStyleSheets=[...document.adoptedStyleSheets,sh]};add(d.c);for(const g of d.h){try{sh.insertRule(g.join(',')+'{display:none!important}',sh.cssRules.length)}catch(e){add(g)}}use();if(!d.g)return;"
        +"const seen=new Set(),deep=new Set(),flat=new Set();let timer=0;const scan=()=>{timer=0;const t=[],chk=x=>{if(!seen.has(x)){seen.add(x);t.push(x)}},"
        +"one=e=>{if(e.id)chk('#'+e.id);if(e.classList)for(const c of e.classList)chk('.'+c)};for(const r of deep){one(r);for(const e of r.querySelectorAll('[id],[class]'))one(e)}"
        +"for(const e of flat)one(e);deep.clear();flat.clear();if(t.length)add(P(B.generic(h,JSON.stringify(t))));use()},queue=()=>{if(!timer)timer=T(scan,300)};"
        +"new MutationObserver(m=>{for(const x of m){if(x.type==='attributes')flat.add(x.target);else for(const n of x.addedNodes)if(n.nodeType===1)deep.add(n)}if(deep.size||flat.size)queue()})"
        +".observe(document,{childList:true,subtree:true,attributes:true,attributeFilter:['id','class']});if(document.documentElement){deep.add(document.documentElement);queue()}})()";
    }catch(java.io.IOException e){}
    getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
    LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(4),dp(8),dp(4),dp(8));
    bar=new EditText(this);bar.setSingleLine();bar.setHint("Search or enter address");bar.setSelectAllOnFocus(true);bar.setTextSize(15);
    bar.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
    bar.setImeOptions(EditorInfo.IME_ACTION_GO);
    bar.setBackground(box(14));bar.setPadding(dp(14),0,dp(14),0);lead(bar,R.drawable.ic_search,SUB);
    bar.setOnEditorActionListener((v,x,e)->{go(v.getText().toString());return true;});
    top.addView(ibtn(R.drawable.ic_home,INK,()->cur.w.loadUrl(HOME)));
    top.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
    ImageView plus=ibtn(R.drawable.ic_add,INK,()->newTab(HOME));plus.setContentDescription("New tab");top.addView(plus);
    count=text("1",12);count.setGravity(Gravity.CENTER);count.setTypeface(null,1);
    GradientDrawable sq=fill(0,6);sq.setStroke(dp(2),INK);count.setBackground(new InsetDrawable(sq,dp(12)));
    count.setOnClickListener(v->tabPage());top.addView(count,dp(48),dp(48));
    top.addView(ibtn(R.drawable.ic_more,INK,this::menu));
    prog=new Wave(this);
    FrameLayout mid=new FrameLayout(this);host=new FrameLayout(this);mid.addView(host,-1,-1);
    dl=new FrameLayout(this);dl.setClipChildren(false);mid.setClipChildren(false);dl.setVisibility(View.GONE);
    ImageView fab=img(R.drawable.ic_download,Color.WHITE);fab.setPadding(dp(18),dp(18),dp(18),dp(18));
    fab.setBackground(ripple(fill(P,20)));fab.setElevation(dp(6));fab.setContentDescription("Download");fab.setOnClickListener(v->videos());
    dl.addView(fab,new FrameLayout.LayoutParams(dp(64),dp(64),Gravity.BOTTOM|Gravity.START));
    badge=text("",12);badge.setTextColor(Color.WHITE);badge.setTypeface(null,1);badge.setGravity(Gravity.CENTER);
    badge.setMinWidth(dp(24));badge.setPadding(dp(5),0,dp(5),0);badge.setBackground(fill(0xffb3261e,12));badge.setElevation(dp(8));
    dl.addView(badge,new FrameLayout.LayoutParams(-2,dp(24),Gravity.TOP|Gravity.END));
    FrameLayout.LayoutParams f=new FrameLayout.LayoutParams(dp(72),dp(72),Gravity.BOTTOM|Gravity.END);
    f.setMargins(0,0,dp(12),dp(20));mid.addView(dl,f);
    root.addView(top);root.addView(prog,-1,dp(10));root.addView(status(false,null));root.addView(mid,new LinearLayout.LayoutParams(-1,0,1));
    setContentView(root);
    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    newTab(HOME);
    if(!sp.getBoolean("setup",false))setup();
    for(Task t:Task.ALL)if(t.state==Task.QUEUED){Downloader.send(this,"pump");break;}
    if(getIntent().getBooleanExtra("downloads",false))pages.downloads();
  }
  protected void onNewIntent(Intent i){super.onNewIntent(i);if(i.getBooleanExtra("downloads",false))pages.downloads();}
  void adblock(boolean on){ads.enabled=on;sp.edit().putBoolean("adblock",on).apply();cur.w.reload();}

  static final String SCAN="(()=>{const o=[];for(const v of document.querySelectorAll('video')){for(const e of [v,...v.querySelectorAll('source')]){const s=e.currentSrc||e.src;if(/^http/.test(s))o.push(['v',s,''])}"
    +"for(const t of v.querySelectorAll('track'))if(t.src&&!/thumbnails|metadata|chapters/.test(t.kind+t.label))o.push(['s',t.src,t.label||t.srclang||''])}"
    +"try{for(const t of jwplayer().getPlaylistItem().tracks||[])if(/captions|subtitles/.test(t.kind))o.push(['s',new URL(t.file,location.href).href,t.label||''])}catch(e){}return o})()";

  final Runnable tick=new Runnable(){public void run(){
    Tab t=cur;String ua=t.w.getSettings().getUserAgentString();
    t.w.evaluateJavascript(SCAN,r->{
      try{
        JSONArray a=new JSONArray(r);
        for(int i=0;i<a.length();i++){
          JSONArray e=a.getJSONArray(i);
          if(e.getString(0).equals("v"))t.media.probe(e.getString(1),t.url,ua);
          else t.media.sub(e.getString(1),e.getString(2),t.url,ua);
        }
      }catch(JSONException x){}
    });
    int n=t.media.resolutions();
    if(t.media.items.isEmpty())dl.setVisibility(View.GONE);
    else if(dl.getVisibility()!=View.VISIBLE){
      dl.setVisibility(View.VISIBLE);dl.setScaleX(0);dl.setScaleY(0);
      dl.animate().scaleX(1).scaleY(1).setDuration(350).setInterpolator(new OvershootInterpolator(2));
    }
    badge.setVisibility(n>0?View.VISIBLE:View.GONE);badge.setText(""+n);
    if(n>found){
      badge.setScaleX(1.6f);badge.setScaleY(1.6f);
      badge.animate().scaleX(1).scaleY(1).setDuration(300).setInterpolator(new OvershootInterpolator(3));
    }
    found=n;
    h.postDelayed(this,1000);
  }};
  protected void onResume(){super.onResume();h.post(tick);if(resumed!=null)resumed.run();}
  protected void onPause(){super.onPause();h.removeCallbacks(tick);}

  void newTab(String url){
    Tab t=new Tab();
    WebView w=t.w=new WebView(this);
    WebSettings s=w.getSettings();
    s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
    s.setSupportMultipleWindows(true);s.setJavaScriptCanOpenWindowsAutomatically(true);
    s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
    s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
    String ua=s.getUserAgentString().replace("; wv","");
    s.setUserAgentString(ua);
    CookieManager.getInstance().setAcceptThirdPartyCookies(w,true);
    w.addJavascriptInterface(new Object(){
      @JavascriptInterface public String page(String host){return ads.page(host);}
      @JavascriptInterface public String generic(String host,String tokens){return ads.generic(host,tokens);}
    },bridge);
    boolean early=WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
    if(early)WebViewCompat.addDocumentStartJavaScript(w,startJs,Collections.singleton("*"));
    w.setDownloadListener((u,agent,cd,mime,len)->{
      if(!u.startsWith("http"))return;
      String name=URLUtil.guessFileName(u,cd,mime);
      int dot=name.lastIndexOf('.');
      String ext=dot>0?name.substring(dot+1):"bin";
      Media.Item i=new Media.Item(u,t.url,agent,len,false);i.name=ext.toUpperCase();
      pages.sheet(Collections.singletonList(i),Collections.emptyList(),t.media,dot>0?name.substring(0,dot):name,ext);
    });
    w.setWebViewClient(new WebViewClient(){
      public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
        String u=r.getUrl().toString();
        if(!r.isForMainFrame()&&u.startsWith("http")){
          if(ads.blocks(u,t.url,false))return new WebResourceResponse("text/plain","utf-8",new ByteArrayInputStream(new byte[0]));
          String ref=r.getRequestHeaders().get("Referer");
          if(ref==null)ref=t.url;
          if(Media.looks(u))t.media.probe(u,ref,ua);
          else if(Subs.looks(u))t.media.sub(u,"",ref,ua);
        }
        return null;
      }
      public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
        String u=r.getUrl().toString();
        if(u.startsWith("file:"))return false;
        if(!u.startsWith("http")){popup(u);return true;}
        if(!r.isForMainFrame()||has("allow",AdBlock.site(u)))return false;
        if(blocked(u)||ads.blocks(u,t.url,true)){toast("Blocked: "+AdBlock.host(u));return true;}
        if(r.isRedirect()||r.hasGesture()||t.url.startsWith("file:")||AdBlock.site(u).equals(AdBlock.site(t.url)))return false;
        popup(u);return true;
      }
      public void onPageStarted(WebView v,String u,android.graphics.Bitmap icon){t.url=u;t.media.clear();showUrl(t);if(!early)v.evaluateJavascript(startJs,null);}
      public void doUpdateVisitedHistory(WebView v,String u,boolean reload){t.url=u;showUrl(t);}
    });
    w.setWebChromeClient(new WebChromeClient(){
      public void onProgressChanged(WebView v,int p){
        if(t!=cur)return;
        prog.set(p/100f,p<100);prog.setVisibility(p<100?View.VISIBLE:View.INVISIBLE);
      }
      public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,Message m){
        if(trap!=null)trap.destroy();
        trap=new WebView(Main.this);
        trap.setWebViewClient(new WebViewClient(){
          public boolean shouldOverrideUrlLoading(WebView x,WebResourceRequest r){popup(r.getUrl().toString());return true;}
        });
        ((WebView.WebViewTransport)m.obj).setWebView(trap);
        m.sendToTarget();
        return true;
      }
    });
    tabs.add(tabs.indexOf(cur)+1,t);select(t);w.loadUrl(url);
  }

  void showUrl(Tab t){if(t==cur&&!bar.hasFocus())bar.setText(t.url.equals(HOME)?"":t.url);}
  void select(Tab t){
    cur=t;host.removeAllViews();host.addView(t.w,-1,-1);
    bar.clearFocus();showUrl(t);count.setText(""+tabs.size());prog.setVisibility(View.INVISIBLE);
  }
  void close(Tab t){
    int i=tabs.indexOf(t);tabs.remove(t);host.removeView(t.w);t.w.destroy();
    if(tabs.isEmpty())newTab(HOME);else select(t==cur?tabs.get(Math.max(0,i-1)):cur);
  }
  void go(String q){
    q=q.trim();
    if(q.isEmpty())return;
    if(!q.matches("(?i)https?://.*"))q=q.contains(".")&&!q.contains(" ")?"https://"+q:"https://duckduckgo.com/?q="+Uri.encode(q);
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(bar.getWindowToken(),0);
    bar.clearFocus();cur.w.loadUrl(q);
  }
  public void onBackPressed(){
    if(cur.w.canGoBack())cur.w.goBack();else if(tabs.size()>1)close(cur);else super.onBackPressed();
  }

  Set<String> get(String k){return new HashSet<>(sp.getStringSet(k,new HashSet<>()));}
  boolean has(String k,String v){return get(k).contains(v);}
  void save(String k,String v){Set<String> s=get(k);s.add(v);sp.edit().putStringSet(k,s).apply();}

  boolean blocked(String u){return has("block",AdBlock.name(u))||has("block",AdBlock.site(u));}
  void popup(String u){
    String site=AdBlock.site(u),name=AdBlock.name(u),key=site.isEmpty()?name:site;
    if(blocked(u))return;
    if(has("allow",key)||u.startsWith("http")&&site.equals(AdBlock.site(cur.url))){open(u);return;}
    if(ads.blocks(u,cur.url,true)){toast("Blocked popup: "+key);return;}
    if(asking||isFinishing())return;
    asking=true;
    Dialog d=new Dialog(this);LinearLayout p=panel("Popup blocked");
    p.addView(text(u.length()>90?u.substring(0,90)+"…":u,13));
    LinearLayout g=group(p,null);
    row(g,R.drawable.ic_block,"Always block "+name,null,()->{d.dismiss();save("block",name);});
    row(g,R.drawable.ic_close,"Block",null,d::dismiss);
    row(g,R.drawable.ic_check,"Allow once",null,()->{d.dismiss();open(u);});
    row(g,R.drawable.ic_shield,"Always allow "+key,null,()->{d.dismiss();save("allow",key);open(u);});
    d.setOnDismissListener(x->asking=false);
    show(d,p);
  }
  void open(String u){
    if(u.startsWith("http")){newTab(u);return;}
    try{
      Intent i=Intent.parseUri(u,Intent.URI_INTENT_SCHEME);
      i.addCategory(Intent.CATEGORY_BROWSABLE);i.setComponent(null);i.setSelector(null);
      startActivity(i);
    }catch(Exception e){toast("No app for this link");}
  }

  void tabPage(){
    Dialog d=screen();LinearLayout p=page(d,"Tabs"),g=group(p,tabs.size()+" open");
    for(Tab t:new ArrayList<>(tabs)){
      boolean home=t.url.equals(HOME);String n=t.w.getTitle();
      row(g,home?R.drawable.ic_home:R.drawable.ic_globe,home?"New tab":n==null||n.isEmpty()?t.url:n,t==cur?"Current tab":home?"Home":AdBlock.host(t.url),()->{d.dismiss();select(t);})
        .addView(ibtn(R.drawable.ic_close,SUB,()->{d.dismiss();close(t);tabPage();}));
    }
    filled(p,R.drawable.ic_add,"New tab",()->{d.dismiss();newTab(HOME);});
  }
  void menu(){
    Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout p=column();p.setPadding(dp(4),dp(4),dp(4),dp(8));p.setBackground(fill(Color.WHITE,20));
    LinearLayout nav=new LinearLayout(this);
    int[] ic={R.drawable.ic_back,R.drawable.ic_forward,R.drawable.ic_share,R.drawable.ic_reload};
    Runnable[] act={()->cur.w.goBack(),()->cur.w.goForward(),()->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,cur.url),"Share")),()->cur.w.reload()};
    for(int i=0;i<4;i++){Runnable r=act[i];nav.addView(ibtn(ic[i],INK,()->{d.dismiss();r.run();}),new LinearLayout.LayoutParams(0,dp(48),1));}
    p.addView(nav);line(p);
    item(p,d,R.drawable.ic_add,"New tab",()->newTab(HOME));
    item(p,d,R.drawable.ic_tabs,"Tabs",this::tabPage);
    item(p,d,R.drawable.ic_download,"Downloads",pages::downloads);
    line(p);
    item(p,d,R.drawable.ic_filter,"Filter lists",this::listPage);
    item(p,d,R.drawable.ic_shield,"Popup rules",this::rules);
    item(p,d,R.drawable.ic_settings,"Settings",pages::settings);
    d.setContentView(p);
    Window w=d.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);w.setGravity(Gravity.TOP|Gravity.END);w.setDimAmount(.15f);
    WindowManager.LayoutParams lp=w.getAttributes();lp.x=dp(8);lp.y=dp(8);w.setAttributes(lp);
    d.show();w.setLayout(dp(264),-2);
    p.setAlpha(0);p.setTranslationY(-dp(12));p.animate().alpha(1).translationY(0).setDuration(140);
  }
  void item(LinearLayout p,Dialog d,int icon,String label,Runnable click){
    TextView t=text(label,16);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(16),0,dp(16),0);lead(t,icon,SUB);
    t.setBackground(ripple(fill(Color.WHITE,12)));t.setOnClickListener(v->{d.dismiss();click.run();});p.addView(t,-1,dp(50));
  }
  void line(LinearLayout p){View v=new View(this);v.setBackgroundColor(0xffe6e3ea);p.addView(v,-1,dp(1));}
  void rules(){
    Dialog d=screen();LinearLayout p=page(d,"Popup rules");
    for(String k:new String[]{"block","allow"}){
      boolean b=k.equals("block");LinearLayout g=group(p,b?"Blocked":"Allowed");
      for(String v:get(k))row(g,b?R.drawable.ic_block:R.drawable.ic_check,v,null,()->{}).addView(ibtn(R.drawable.ic_delete,SUB,()->{
        Set<String> s=get(k);s.remove(v);sp.edit().putStringSet(k,s).apply();d.dismiss();rules();
      }));
      if(g.getChildCount()==0)row(g,R.drawable.ic_shield,"No rules yet",b?"Use Always block on a popup":"Use Always allow on a popup",()->{});
    }
  }
  void listPage(){
    Dialog d=screen();lists=d;LinearLayout p=page(d,"Filter lists");
    Runnable redraw=()->{if(d.isShowing()){d.dismiss();listPage();}};
    p.addView(pages.adSwitch(),-1,-2);
    TextView total=text(ads.summary(),16);
    total.setTextColor(P);total.setTypeface(null,1);total.setPadding(dp(12),dp(16),dp(12),dp(12));p.addView(total);
    total.setOnClickListener(v->{if(!ads.busy()&&ads.missing()>0){ads.update(false);redraw.run();}});
    p.addView(status(false,redraw));
    EditText in=new EditText(this);in.setSingleLine();in.setHint("https://example.com/filters.txt");in.setTextSize(15);
    in.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
    in.setBackground(box(14));in.setPadding(dp(16),0,dp(16),0);p.addView(in,-1,dp(52));
    filled(p,R.drawable.ic_add,"Add list",()->{
      String u=in.getText().toString().trim();
      if(!u.matches("(?i)https?://\\S+")){toast("Enter a valid URL");return;}
      if(ads.urls().contains(u)){toast("Already added");return;}
      List<String> c=ads.custom();c.add(u);ads.custom(c);ads.update(false);redraw.run();
    });
    filled(p,R.drawable.ic_download,"Import from storage",this::pick);
    filled(p,R.drawable.ic_reload,"Update all",()->{ads.update(true);redraw.run();});
    Map<String,int[]> stats=ads.stats;
    LinearLayout g=group(p,"Lists");
    for(String u:ads.urls()){
      java.io.File f=ads.file(u);
      int[] n=stats.get(u);
      LinearLayout r=row(g,R.drawable.ic_filter,AdBlock.title(u),
        (u.startsWith("local:")?"Imported":AdBlock.host(u))+"\n"+(f.exists()?Media.size(f.length())+", "+android.text.format.DateUtils.getRelativeTimeSpanString(f.lastModified()):"Not downloaded")+(n==null?"":String.format("\n%,d filters  ·  %,d domains",n[0],n[1])),()->{});
      if(!AdBlock.builtin(u))r.addView(ibtn(R.drawable.ic_delete,SUB,()->{
        List<String> c=ads.custom();c.remove(u);ads.custom(c);f.delete();ads.update(false);redraw.run();
      }));
    }
  }
  View status(boolean keep,Runnable done){
    LinearLayout c=column();c.setPadding(dp(16),dp(4),dp(16),dp(4));c.setVisibility(keep?View.VISIBLE:View.GONE);
    TextView t=text("",13);t.setTextColor(SUB);c.addView(t);
    Wave w=new Wave(this);c.addView(w,-1,dp(12));
    Runnable r=new Runnable(){
      boolean was=ads.busy();
      public void run(){
        boolean b=ads.busy();
        if(b){t.setText(ads.status());w.set(ads.fraction(),true);}
        else if(keep){t.setText(ads.summary());w.set(1,false);}
        c.setVisibility(b||keep?View.VISIBLE:View.GONE);
        h.postDelayed(this,250);
        boolean finished=was&&!b;was=b;
        if(finished&&done!=null)done.run();
      }
    };
    c.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
      public void onViewAttachedToWindow(View v){h.post(r);}
      public void onViewDetachedFromWindow(View v){h.removeCallbacks(r);}
    });
    if(keep)c.setOnClickListener(v->{if(!ads.busy()&&ads.missing()>0)ads.update(false);});
    return c;
  }
  void setup(){
    Dialog d=screen();LinearLayout p=page(d,"Set up Snag"),g=group(p,"Storage");
    resumed=()->{
      boolean ok=allFiles();g.removeAllViews();
      row(g,ok?R.drawable.ic_check:R.drawable.ic_download,"All files access",ok?"Allowed":"Tap to allow",this::askFiles);
    };
    resumed.run();
    group(p,"Filter lists").addView(status(true,null));
    TextView hint=text("You can continue while filter lists update. Ad blocking starts when they are ready.",13);
    hint.setTextColor(SUB);hint.setPadding(dp(16),dp(4),dp(16),dp(4));p.addView(hint);
    filled(p,R.drawable.ic_check,"Continue",d::dismiss);
    d.setOnDismissListener(x->{resumed=null;sp.edit().putBoolean("setup",true).apply();});
  }
  boolean allFiles(){
    return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager()
      :checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")==PackageManager.PERMISSION_GRANTED;
  }
  void askFiles(){
    if(allFiles())return;
    if(Build.VERSION.SDK_INT<30){requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE","android.permission.READ_EXTERNAL_STORAGE"},2);return;}
    try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}
    catch(ActivityNotFoundException e){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}
  }
  public void onRequestPermissionsResult(int code,String[] names,int[] results){
    if(resumed==null)return;
    if(code==1)askFiles();
    resumed.run();
  }
  void pick(){
    try{
      startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),7);
    }catch(ActivityNotFoundException e){toast("No file picker found");}
  }
  protected void onActivityResult(int code,int result,Intent data){
    if(code!=7||result!=RESULT_OK||data==null)return;
    List<Uri> picked=new ArrayList<>();
    ClipData clip=data.getClipData();
    if(clip!=null)for(int i=0;i<clip.getItemCount();i++)picked.add(clip.getItemAt(i).getUri());
    else if(data.getData()!=null)picked.add(data.getData());
    new Thread(()->{
      int ok=0;
      for(Uri u:picked){
        try(InputStream in=getContentResolver().openInputStream(u)){
          String name=u.getLastPathSegment();
          try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())name=c.getString(0);
          }
          ads.importList(name,in);ok++;
        }catch(Exception e){}
      }
      int n=ok;
      runOnUiThread(()->{
        toast(n==picked.size()?"Imported "+n+" list(s)":"Imported "+n+" of "+picked.size()+" lists");
        ads.update(false);
        if(lists!=null&&lists.isShowing()){lists.dismiss();listPage();}
      });
    }).start();
  }
  void videos(){
    String title=cur.w.getTitle();
    if(title==null||title.trim().isEmpty())title="video_"+System.currentTimeMillis()/1000;
    pages.sheet(cur.media.videos(),cur.media.subtitles(),cur.media,title,null);
  }

  int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
  GradientDrawable fill(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
  GradientDrawable box(int r){GradientDrawable g=fill(Color.WHITE,r);g.setStroke(dp(1)+1,LINE);return g;}
  TextView text(String s,int size){
    TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);t.setPadding(dp(4),dp(4),dp(4),dp(4));
    return t;
  }
  Drawable ic(int res,int color){Drawable x=getDrawable(res).mutate();x.setTint(color);return x;}
  void lead(TextView t,int res,int color){t.setCompoundDrawablesRelativeWithIntrinsicBounds(ic(res,color),null,null,null);t.setCompoundDrawablePadding(dp(12));}
  ImageView img(int res,int color){ImageView v=new ImageView(this);v.setImageDrawable(ic(res,color));return v;}
  ImageView ibtn(int res,int color,Runnable click){
    ImageView v=img(res,color);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setOnClickListener(x->click.run());
    v.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));return v;
  }
  LinearLayout column(){LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);return p;}
  LinearLayout panel(String title){
    LinearLayout p=column();p.setPadding(dp(16),dp(16),dp(16),dp(24));p.addView(text(title,22));return p;
  }
  Dialog screen(){return new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);}
  LinearLayout page(Dialog d,String title){
    LinearLayout root=column();root.setBackgroundColor(BG);
    LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(4),dp(8),dp(16),dp(8));
    head.addView(ibtn(R.drawable.ic_back,INK,d::dismiss));
    TextView t=text(title,22);t.setPadding(dp(12),0,0,0);head.addView(t);root.addView(head);
    LinearLayout p=column();p.setPadding(dp(16),0,dp(16),dp(24));
    ScrollView s=new ScrollView(this);s.addView(p);root.addView(s,-1,-1);
    d.setContentView(root);
    Window w=d.getWindow();w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
    w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    d.show();return p;
  }
  LinearLayout group(LinearLayout p,String header){
    if(header!=null){TextView t=text(header,14);t.setTextColor(P);t.setTypeface(null,1);t.setPadding(dp(12),dp(20),0,dp(8));p.addView(t);}
    LinearLayout g=column();p.addView(g,-1,-2);return g;
  }
  RippleDrawable ripple(Drawable x){return new RippleDrawable(ColorStateList.valueOf(TONAL),x,null);}
  Drawable card(int top,int bottom){
    GradientDrawable x=fill(Color.WHITE,0);float a=dp(top),b=dp(bottom);
    x.setCornerRadii(new float[]{a,a,a,a,b,b,b,b});return ripple(x);
  }
  LinearLayout row(LinearLayout g,int icon,String title,String sub,Runnable click){
    LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(64));
    int n=g.getChildCount();
    if(n>0)g.getChildAt(n-1).setBackground(card(n==1?22:4,4));
    r.setBackground(card(n==0?22:4,22));r.setPadding(dp(16),dp(8),dp(8),dp(8));
    r.addView(img(icon,P),dp(24),dp(24));
    LinearLayout c=column();c.setPadding(dp(12),0,dp(8),0);
    TextView a=text(title,16);a.setMaxLines(2);c.addView(a);
    if(sub!=null){TextView b=text(sub,13);b.setTextColor(SUB);b.setMaxLines(4);c.addView(b);}
    r.addView(c,new LinearLayout.LayoutParams(0,-2,1));
    r.setOnClickListener(v->click.run());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(2);
    g.addView(r,lp);return r;
  }
  void filled(LinearLayout p,int icon,String label,Runnable click){
    TextView t=text(label,15);t.setTextColor(Color.WHITE);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(18),0,dp(22),0);
    lead(t,icon,Color.WHITE);t.setBackground(ripple(fill(P,24)));t.setOnClickListener(v->click.run());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(48));lp.gravity=Gravity.END;lp.topMargin=dp(12);p.addView(t,lp);
  }
  void show(Dialog d,LinearLayout p){
    d.requestWindowFeature(Window.FEATURE_NO_TITLE);
    ScrollView s=new ScrollView(this);s.addView(p);s.setBackground(fill(BG,28));
    d.setContentView(s);d.show();
    Window w=d.getWindow();
    w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(-1,-2);w.setGravity(Gravity.BOTTOM);
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
