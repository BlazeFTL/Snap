package com.blazeftl.snag;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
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
  static final int P=0xff5e35b1,BG=0xfff6f5fa,INK=0xff1c1b22,SUB=0xff49454f,LINE=0xffcac4d0,TONAL=0xffefe8fb;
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
    ads=new AdBlock(getFilesDir());ads.update(false,null);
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
    bar.setBackground(box(14));bar.setPadding(dp(14),0,dp(14),0);lead(bar,R.drawable.ic_search,SUB);
    bar.setOnEditorActionListener((v,x,e)->{go(v.getText().toString());return true;});
    top.addView(ibtn(R.drawable.ic_home,INK,()->cur.w.loadUrl(HOME)));
    top.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
    count=text("1",12);count.setGravity(Gravity.CENTER);count.setTypeface(null,1);
    GradientDrawable sq=fill(0,6);sq.setStroke(dp(2),INK);count.setBackground(new InsetDrawable(sq,dp(12)));
    count.setOnClickListener(v->tabPage());top.addView(count,dp(48),dp(48));
    top.addView(ibtn(R.drawable.ic_more,INK,this::menu));
    prog=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
    prog.setProgressTintList(ColorStateList.valueOf(P));
    FrameLayout mid=new FrameLayout(this);host=new FrameLayout(this);mid.addView(host,-1,-1);
    dl=new TextView(this);dl.setTextColor(Color.WHITE);dl.setTextSize(15);dl.setPadding(dp(20),dp(16),dp(20),dp(16));
    dl.setBackground(fill(P,18));dl.setElevation(dp(6));dl.setVisibility(View.GONE);dl.setOnClickListener(v->videos());lead(dl,R.drawable.ic_download,Color.WHITE);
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
      row(group(p,null),R.drawable.ic_download,name,Media.size(len),()->{d.dismiss();Media.system(this,u,t.url,agent,name);toast("Download started");});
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
    item(p,d,R.drawable.ic_download,"Downloads",()->startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)));
    line(p);
    item(p,d,R.drawable.ic_filter,"Filter lists",this::listPage);
    item(p,d,R.drawable.ic_shield,"Popup rules",this::rules);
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
    Dialog d=screen();LinearLayout p=page(d,"Filter lists");
    Runnable redraw=()->runOnUiThread(()->{if(d.isShowing()){d.dismiss();listPage();}});
    EditText in=new EditText(this);in.setSingleLine();in.setHint("https://example.com/filters.txt");in.setTextSize(15);
    in.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
    in.setBackground(box(14));in.setPadding(dp(16),0,dp(16),0);p.addView(in,-1,dp(52));
    filled(p,R.drawable.ic_add,"Add list",()->{
      String u=in.getText().toString().trim();
      if(!u.matches("(?i)https?://\\S+")){toast("Enter a valid URL");return;}
      if(ads.urls().contains(u)){toast("Already added");return;}
      List<String> c=ads.custom();c.add(u);ads.custom(c);toast("Downloading list");ads.update(false,redraw);d.dismiss();listPage();
    });
    List<String> all=ads.urls();LinearLayout g=group(p,"Lists");
    for(int i=0;i<all.size();i++){
      String u=all.get(i);java.io.File f=ads.file(i,u);
      LinearLayout r=row(g,R.drawable.ic_filter,Uri.parse(u).getLastPathSegment()==null?u:Uri.parse(u).getLastPathSegment(),
        AdBlock.host(u)+"\n"+(f.exists()?Media.size(f.length())+", "+android.text.format.DateUtils.getRelativeTimeSpanString(f.lastModified()):"Not downloaded"),()->{});
      if(i>=AdBlock.LISTS.length)r.addView(ibtn(R.drawable.ic_delete,SUB,()->{
        List<String> c=ads.custom();c.remove(u);ads.custom(c);f.delete();ads.update(false,null);d.dismiss();listPage();
      }));
    }
    filled(p,R.drawable.ic_reload,"Update all",()->{toast("Updating filters");ads.update(true,redraw);});
  }
  void videos(){
    Dialog d=new Dialog(this);LinearLayout p=panel("Choose quality");LinearLayout g=group(p,null);
    Tab t=cur;
    String title=t.w.getTitle()==null?"video":t.w.getTitle().replaceAll("[\\\\/:*?\"<>|\\n]","_");
    String name=(title.length()>60?title.substring(0,60):title)+"_"+System.currentTimeMillis()/1000;
    for(Media.Item i:t.media.items)
      row(g,R.drawable.ic_movie,i.label+"   "+Media.size(i.size),Uri.parse(i.url).getLastPathSegment(),()->{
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
    if(sub!=null){TextView b=text(sub,13);b.setTextColor(SUB);b.setMaxLines(2);c.addView(b);}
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
