package com.blazeftl.snag;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.util.*;

public class Main extends Activity {
  static final int P=0xff8400ff,BG=0xfffff8f4,INK=0xff000004,LINE=0xffe4d6f5;
  static final String HOME="file:///android_asset/home.html";
  static class Tab{WebView w;volatile String url=HOME;final Media media=new Media();}
  final List<Tab> tabs=new ArrayList<>();
  final Handler h=new Handler(Looper.getMainLooper());
  Tab cur;WebView trap;FrameLayout host;EditText bar;TextView count,dl;ProgressBar prog;AdBlock ads;SharedPreferences sp;boolean asking;
  final String bridge="_s"+Long.toHexString(new Random().nextLong());
  String startJs="";

  protected void onCreate(Bundle state){
    super.onCreate(state);
    sp=getSharedPreferences("p",0);
    ads=new AdBlock(getFilesDir());ads.update(false);
    try(InputStream in=getAssets().open("scriptlets.js")){
      Scanner sc=new Scanner(in,"UTF-8").useDelimiter("\\A");
      startJs="(()=>{const B=window."+bridge+",h=location.hostname;if(!B||!h)return;const P=JSON.parse,T=setTimeout.bind(window),d=P(B.page(h));\n"
        +sc.next()+"\nif(d.s.length)snagRun(d.s);"
        +"const sh=new CSSStyleSheet(),add=a=>{for(const s of a){const i=s.indexOf(':style(');try{sh.insertRule(i<0?s+'{display:none!important}':s.slice(0,i)+'{'+s.slice(i+7,-1)+'}',sh.cssRules.length)}catch(e){}}},"
        +"use=()=>{if(!document.adoptedStyleSheets.includes(sh))document.adoptedStyleSheets=[...document.adoptedStyleSheets,sh]};add(d.c);use();if(!d.g)return;"
        +"const seen=new Set();let timer=0;const scan=()=>{timer=0;const t=[],chk=x=>{if(!seen.has(x)){seen.add(x);t.push(x)}};"
        +"for(const e of document.querySelectorAll('[id],[class]')){if(e.id)chk('#'+e.id);for(const c of e.classList)chk('.'+c)}if(t.length)add(P(B.generic(h,JSON.stringify(t))));use()};"
        +"new MutationObserver(()=>{if(!timer)timer=T(scan,300)}).observe(document,{childList:true,subtree:true})})()";
    }catch(java.io.IOException e){}
    getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
    LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(4),dp(8),dp(4),dp(8));
    bar=new EditText(this);bar.setSingleLine();bar.setHint("Search or enter address");bar.setSelectAllOnFocus(true);bar.setTextSize(15);
    bar.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
    bar.setImeOptions(EditorInfo.IME_ACTION_GO);
    bar.setBackground(box(24));bar.setPadding(dp(16),0,dp(16),0);
    bar.setOnEditorActionListener((v,a,e)->{go(v.getText().toString());return true;});
    top.addView(btn("⌂",()->cur.w.loadUrl(HOME)));
    top.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
    count=btn("1",this::tabSheet);top.addView(count);
    top.addView(btn("⋮",this::menu));
    prog=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
    prog.setProgressTintList(ColorStateList.valueOf(P));
    FrameLayout mid=new FrameLayout(this);host=new FrameLayout(this);mid.addView(host,-1,-1);
    dl=new TextView(this);dl.setTextColor(Color.WHITE);dl.setTextSize(15);dl.setPadding(dp(20),dp(16),dp(20),dp(16));
    dl.setBackground(fill(P,18));dl.setElevation(dp(6));dl.setVisibility(View.GONE);dl.setOnClickListener(v->videos());
    FrameLayout.LayoutParams f=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
    f.setMargins(0,0,dp(16),dp(20));mid.addView(dl,f);
    root.addView(top);root.addView(prog,-1,dp(3));root.addView(mid,new LinearLayout.LayoutParams(-1,0,1));
    setContentView(root);
    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    newTab(HOME);
  }

  final Runnable tick=new Runnable(){public void run(){
    Tab t=cur;String ua=t.w.getSettings().getUserAgentString();
    t.w.evaluateJavascript("[...document.querySelectorAll('video,video source')].map(v=>v.currentSrc||v.src).filter(s=>/^http/.test(s)).join(' ')",r->{
      if(r!=null&&r.startsWith("\""))for(String s:r.substring(1,r.length()-1).split(" "))if(!s.isEmpty())t.media.probe(s,t.url,ua);
    });
    int n=t.media.items.size();
    dl.setVisibility(n>0?View.VISIBLE:View.GONE);dl.setText("Download  "+n);
    h.postDelayed(this,1000);
  }};
  protected void onResume(){super.onResume();h.post(tick);}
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
      Dialog d=new Dialog(this);LinearLayout p=panel("Download file?");
      row(p,name+"\n"+Media.size(len),()->{d.dismiss();Media.system(this,u,t.url,agent,name);toast("Download started");});
      show(d,p);
    });
    w.setWebViewClient(new WebViewClient(){
      public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
        String u=r.getUrl().toString();
        if(!r.isForMainFrame()&&u.startsWith("http")){
          if(ads.blocks(u,t.url,false))return new WebResourceResponse("text/plain","utf-8",new ByteArrayInputStream(new byte[0]));
          if(Media.looks(u))t.media.probe(u,t.url,ua);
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
        prog.setProgress(p);prog.setVisibility(p<100?View.VISIBLE:View.INVISIBLE);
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
    tabs.add(t);select(t);w.loadUrl(url);
  }

  void showUrl(Tab t){if(t==cur&&!bar.hasFocus())bar.setText(t.url.equals(HOME)?"":t.url);}
  void select(Tab t){
    cur=t;host.removeAllViews();host.addView(t.w,-1,-1);
    bar.clearFocus();showUrl(t);count.setText(""+tabs.size());prog.setVisibility(View.INVISIBLE);
  }
  void close(Tab t){
    tabs.remove(t);host.removeView(t.w);t.w.destroy();
    if(tabs.isEmpty())newTab(HOME);else select(t==cur?tabs.get(tabs.size()-1):cur);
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
    row(p,"Always block "+name,()->{d.dismiss();save("block",name);});
    row(p,"Block",d::dismiss);
    row(p,"Allow once",()->{d.dismiss();open(u);});
    row(p,"Always allow "+key,()->{d.dismiss();save("allow",key);open(u);});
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

  void tabSheet(){
    Dialog d=new Dialog(this);LinearLayout p=panel("Tabs");
    for(Tab t:new ArrayList<>(tabs)){
      String n=t.w.getTitle();
      row(p,n==null||n.isEmpty()?t.url:n,()->{d.dismiss();select(t);}).addView(btn("✕",()->{d.dismiss();close(t);}));
    }
    row(p,"+ New tab",()->{d.dismiss();newTab(HOME);});
    show(d,p);
  }
  void menu(){
    Dialog d=new Dialog(this);LinearLayout p=panel("Menu");
    row(p,"Reload",()->{d.dismiss();cur.w.reload();});
    row(p,"Downloads",()->{d.dismiss();startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));});
    row(p,"Update filters",()->{d.dismiss();ads.update(true);toast("Updating filters");});
    row(p,"Popup rules",()->{d.dismiss();rules();});
    show(d,p);
  }
  void rules(){
    Dialog d=new Dialog(this);LinearLayout p=panel("Popup rules");
    int n=1;
    for(String k:new String[]{"block","allow"})for(String v:get(k))
      row(p,n++ +". "+v+"  ("+k+")",()->{}).addView(btn("✕",()->{
        Set<String> s=get(k);s.remove(v);sp.edit().putStringSet(k,s).apply();d.dismiss();rules();
      }));
    if(n==1)p.addView(text("No saved rules yet. Choose Always block or Always allow on a popup.",14));
    show(d,p);
  }
  void videos(){
    Dialog d=new Dialog(this);LinearLayout p=panel("Choose quality");
    Tab t=cur;
    String title=t.w.getTitle()==null?"video":t.w.getTitle().replaceAll("[\\\\/:*?\"<>|\\n]","_");
    String name=(title.length()>60?title.substring(0,60):title)+"_"+System.currentTimeMillis()/1000;
    for(Media.Item i:t.media.items)
      row(p,i.label+"   "+Media.size(i.size)+"\n"+Uri.parse(i.url).getLastPathSegment(),()->{
        d.dismiss();
        if(i.hls)startForegroundService(new Intent(this,Hls.class).putExtra("url",i.url).putExtra("ref",i.ref).putExtra("ua",i.ua).putExtra("name",name));
        else{
          String path=i.url.split("[?#]")[0];
          Media.system(this,i.url,i.ref,i.ua,name+path.substring(path.lastIndexOf('.')).replaceAll("^(?!\\.(mp4|webm|m4v|mov)$).*",".mp4"));
        }
        toast("Download started");
      });
    show(d,p);
  }

  int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
  GradientDrawable fill(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
  GradientDrawable box(int r){GradientDrawable g=fill(Color.WHITE,r);g.setStroke(dp(1)+1,LINE);return g;}
  TextView text(String s,int size){
    TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);t.setPadding(dp(4),dp(4),dp(4),dp(4));
    return t;
  }
  TextView btn(String s,Runnable click){
    TextView t=text(s,20);t.setGravity(Gravity.CENTER);t.setTextColor(P);t.setMinWidth(dp(44));t.setMinHeight(dp(44));
    t.setOnClickListener(v->click.run());
    return t;
  }
  LinearLayout panel(String title){
    LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(16),dp(16),dp(16),dp(24));
    p.addView(text(title,22));
    return p;
  }
  LinearLayout row(LinearLayout p,String label,Runnable click){
    LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setBackground(box(18));
    TextView t=text(label,15);t.setPadding(dp(16),dp(14),dp(16),dp(14));t.setMaxLines(3);
    r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
    r.setOnClickListener(v->click.run());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
    p.addView(r,lp);
    return r;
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
