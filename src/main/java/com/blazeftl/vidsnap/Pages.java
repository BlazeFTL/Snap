package com.blazeftl.vidsnap;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import org.json.*;
import java.util.*;

class Pages{
  final Main m;
  Pages(Main m){this.m=m;}

  static String join(String... s){
    StringBuilder b=new StringBuilder();
    for(String x:s)if(x!=null&&!x.isEmpty()){if(b.length()>0)b.append("  ·  ");b.append(x);}
    return b.toString();
  }
  static String time(double s){
    if(s<=0)return null;
    long t=(long)s;
    return t>=3600?String.format("%d:%02d:%02d",t/3600,t/60%60,t%60):String.format("%d:%02d",t/60,t%60);
  }
  static String ext(Media.Item i,String fixed){
    if(fixed!=null)return fixed;
    if(i.ext!=null)return i.ext;
    if(i.hls)return i.only?"m4a":"mp4";
    String p=i.url.split("[?#]")[0],e=p.substring(p.lastIndexOf('.')+1).toLowerCase();
    return e.matches("mp4|webm|m4v|mov")?e:"mp4";
  }
  static String clean(String s){
    s=s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").trim();
    return s.length()>80?s.substring(0,80).trim():s;
  }
  static String size(Media.Item i){return (i.hls&&i.size>0?"≈ ":"")+Media.size(i.size);}

  TextView muted(String s,int size){TextView t=m.text(s,size);t.setTextColor(Main.SUB);return t;}
  TextView header(String s){
    TextView t=m.text(s,13);t.setTextColor(Main.P);t.setTypeface(null,1);t.setPadding(m.dp(4),m.dp(16),0,m.dp(6));return t;
  }
  TextView pill(String label,boolean filled,Runnable click){
    TextView t=m.text(label,15);t.setGravity(Gravity.CENTER);t.setTypeface(null,1);
    t.setTextColor(filled?Color.WHITE:Main.P);
    GradientDrawable g=filled?m.accent(28):m.fill(Color.WHITE,28);
    if(!filled)g.setStroke(m.dp(1),Main.LINE);
    t.setBackground(m.ripple(g));t.setOnClickListener(v->click.run());
    return t;
  }
  ImageView tile(int icon){
    ImageView v=m.img(icon,Main.P);v.setBackground(m.fill(Main.TONAL,16));
    v.setPadding(m.dp(12),m.dp(12),m.dp(12),m.dp(12));return v;
  }
  LinearLayout.LayoutParams weight(int h,int left){
    LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,h,1);l.leftMargin=m.dp(left);return l;
  }

  void sheet(List<Media.Item> found,List<Media.Sub> subs,Media media,String title,String fixed){sheet(found,subs,media,title,fixed,null,null);}
  private void sheet(List<Media.Item> found,List<Media.Sub> subs,Media media,String title,String fixed,String typed,Dialog old){
    if(m.isFinishing()||found.isEmpty()&&(fixed!=null||!Ytdl.social(m.cur.url)))return;
    String page=m.cur.url,site=Ytdl.site(page);
    boolean pick=fixed==null&&m.sp.getBoolean("ytdl_"+site,site.equals("meta")),hide=fixed==null&&m.sp.getBoolean("hide",false);
    int sort=fixed==null?m.sp.getInt("sort",0):0;
    List<Media.Item> got=pick?Ytdl.get(m,page,m.cur.ua):found;
    boolean fall=pick&&got!=null&&got.isEmpty()&&!found.isEmpty(),yt=pick&&!fall;
    List<Media.Item> items=Ytdl.arrange(fall?found:got,sort,hide);
    Dialog d=old!=null?old:new Dialog(m);
    if(old==null){config=false;d.requestWindowFeature(Window.FEATURE_NO_TITLE);}
    LinearLayout root=m.column();
    GradientDrawable bg=m.fill(Main.BG,0);float r=m.dp(28);
    bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
    root.setBackground(bg);root.setPadding(m.dp(16),m.dp(12),m.dp(16),m.dp(16));
    root.setFocusableInTouchMode(true);
    View handle=new View(m);handle.setBackground(m.fill(Main.LINE,2));
    LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(m.dp(32),m.dp(4));
    hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=m.dp(14);root.addView(handle,hp);

    LinearLayout head=new LinearLayout(m);head.setGravity(Gravity.CENTER_VERTICAL);
    head.addView(tile(R.drawable.ic_movie),m.dp(52),m.dp(52));
    LinearLayout hc=m.column(),titleRow=new LinearLayout(m);titleRow.setGravity(Gravity.CENTER_VERTICAL);
    titleRow.addView(m.text("Download",20),weight(-2,0));hc.addView(titleRow);
    TextView info=muted("",13);hc.addView(info);
    head.addView(hc,weight(-2,10));root.addView(head);

    LinearLayout body=m.column();
    body.addView(header("File name"));
    LinearLayout nr=new LinearLayout(m);nr.setGravity(Gravity.CENTER_VERTICAL);nr.setBackground(m.box(16));
    nr.setPadding(m.dp(14),0,m.dp(4),0);
    EditText in=new EditText(m);in.setSingleLine();in.setTextSize(15);in.setBackground(null);
    in.setInputType(InputType.TYPE_CLASS_TEXT);
    String auto=clean(yt&&Ytdl.TITLES.containsKey(page)?Ytdl.TITLES.get(page):title);
    in.setText(typed!=null?typed:auto);
    TextView suffix=muted("",14);
    nr.addView(in,new LinearLayout.LayoutParams(0,m.dp(52),1));nr.addView(suffix);
    nr.addView(m.ibtn(R.drawable.ic_edit,Main.P,()->{
      in.requestFocus();in.selectAll();
      m.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(in,0);
    }));
    body.addView(nr);

    Runnable again=()->{
      String now=in.getText().toString();
      sheet(found,subs,media,title,fixed,now.equals(auto)?null:now,d);
    };
    if(fixed==null){
      Switch small=new Switch(m);small.setText("Hide media under 1 MB");small.setTextSize(15);small.setTextColor(Main.INK);
      small.setBackground(m.fill(Color.WHITE,20));small.setPadding(m.dp(16),m.dp(14),m.dp(16),m.dp(14));
      small.setChecked(hide);tint(small);small.setVisibility(config?View.VISIBLE:View.GONE);
      small.setOnCheckedChangeListener((v,on)->{
        m.sp.edit().putBoolean("hide",on).apply();
        m.h.postDelayed(()->{if(d.isShowing())again.run();},220);
      });
      LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,-2);sl.topMargin=m.dp(12);
      root.addView(small,sl);
      ImageView tune=action(R.drawable.ic_tune,"Configure",config);
      tune.setOnClickListener(v->{
        config=!config;small.setVisibility(config?View.VISIBLE:View.GONE);
        tune.setBackground(m.ripple(m.fill(config?Main.TONAL:Main.BG,20)));
      });
      ImageView order=action(R.drawable.ic_sort,"Sort",false);
      order.setOnClickListener(v->sortMenu(v,sort,again));
      titleRow.addView(tune,m.dp(40),m.dp(40));titleRow.addView(order,m.dp(40),m.dp(40));
    }
    if(fixed==null){
      LinearLayout eng=new LinearLayout(m);eng.setPadding(0,m.dp(12),0,0);
      eng.addView(pill(site.equals("yt")?"NewPipe":"VidSnap",!yt,()->{m.sp.edit().putBoolean("ytdl_"+site,false).apply();again.run();}),weight(m.dp(40),0));
      eng.addView(pill("yt-dlp",yt,()->{m.sp.edit().putBoolean("ytdl_"+site,true).apply();Ytdl.retry(page);again.run();}),weight(m.dp(40),8));
      body.addView(eng);
    }
    if(!items.isEmpty())body.addView(header(fixed==null?"Quality":"File"));
    else if(yt&&got==null){
      LinearLayout.LayoutParams ll=new LinearLayout.LayoutParams(m.dp(64),m.dp(64));
      ll.gravity=Gravity.CENTER_HORIZONTAL;ll.topMargin=m.dp(20);
      body.addView(new Loader(m),ll);
    }
    int[] sel={0};
    List<LinearLayout> cards=new ArrayList<>();
    List<TextView> names=new ArrayList<>(),details=new ArrayList<>();
    List<ImageView> checks=new ArrayList<>(),thumbs=new ArrayList<>();
    boolean pics=fixed==null||fixed.matches("(?i)mp4|webm|m4v|mov|mkv|mp3|m4a");
    Runnable paint=()->{
      for(int k=0;k<items.size();k++){
        Media.Item i=items.get(k);boolean on=k==sel[0];
        GradientDrawable g=m.fill(on?Main.TONAL:Color.WHITE,20);
        if(on)g.setStroke(m.dp(2),Main.P);
        cards.get(k).setBackground(m.ripple(g));
        checks.get(k).setVisibility(on?View.VISIBLE:View.INVISIBLE);
        if(pics){if(yt){if(i.thumb==null)Ytdl.thumb(i);}else media.thumb(i);if(i.thumb!=null)thumbs.get(k).setImageBitmap(i.thumb);}
        names.get(k).setText(sort==0&&k==0&&!i.only&&items.size()>1?i.label()+"  ·  Best":i.label());
        details.get(k).setText(join(i.w>0?i.w+"×"+i.h:null,size(i),ext(i,fixed).toUpperCase(),i.hls?i.url.contains("#dash=")?"DASH":"HLS":null,
          time(i.secs),i.silent&&i.audio==null?"No audio":null));
      }
      if(items.isEmpty()){info.setText(!yt?"Nothing detected. Play the video first.":got==null?"Loading formats…":Ytdl.error(page));return;}
      Media.Item i=items.get(sel[0]);
      info.setText(join(fall?"yt-dlp failed":null,i.w>0?i.w+"×"+i.h:i.label(),size(i),time(i.secs),Uri.parse(i.url).getHost()));
      suffix.setText("."+ext(i,fixed));
    };
    for(int k=0;k<items.size();k++){
      int n=k;
      LinearLayout c=new LinearLayout(m);c.setGravity(Gravity.CENTER_VERTICAL);c.setPadding(m.dp(pics?10:16),m.dp(8),m.dp(16),m.dp(8));
      LinearLayout col=m.column();
      TextView a=m.text("",17);a.setTypeface(null,1);TextView b=muted("",13);
      col.addView(a);col.addView(b);
      ImageView ok=m.img(R.drawable.ic_check,Main.P);
      if(pics){
        FrameLayout box=new FrameLayout(m);box.setBackground(m.fill(Main.TONAL,12));box.setClipToOutline(true);
        ImageView pic=new ImageView(m);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);box.addView(pic,-1,-1);
        ImageView play=m.img(R.drawable.ic_play,Color.WHITE);play.setBackground(m.fill(0x99000000,18));
        play.setPadding(m.dp(8),m.dp(8),m.dp(8),m.dp(8));
        box.addView(play,new FrameLayout.LayoutParams(m.dp(36),m.dp(36),Gravity.CENTER));
        box.setContentDescription("Play preview");
        box.setOnClickListener(v->{sel[0]=n;paint.run();Preview.show(m,items.get(n));});
        c.addView(box,m.dp(72),m.dp(72));thumbs.add(pic);
      }
      LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=m.dp(pics?12:0);
      c.addView(col,cp);c.addView(ok,m.dp(24),m.dp(24));
      c.setOnClickListener(v->{sel[0]=n;paint.run();});
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=m.dp(8);
      body.addView(c,lp);cards.add(c);names.add(a);details.add(b);checks.add(ok);
    }
    List<CheckBox> boxes=new ArrayList<>();
    if(!subs.isEmpty()){
      body.addView(header("Subtitles ("+subs.size()+")"));
      LinearLayout g=m.column();g.setBackground(m.fill(Color.WHITE,20));g.setPadding(m.dp(10),m.dp(4),m.dp(10),m.dp(4));
      for(Media.Sub s:subs){
        CheckBox c=new CheckBox(m);
        c.setText(media.label(s));c.setTextSize(15);c.setTextColor(Main.INK);
        c.setButtonTintList(ColorStateList.valueOf(Main.P));
        g.addView(c,-1,m.dp(48));boxes.add(c);
      }
      body.addView(g);
    }
    ScrollView scroll=new ScrollView(m);scroll.addView(body);
    root.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));

    LinearLayout buttons=new LinearLayout(m);
    buttons.setPadding(0,m.dp(16),0,0);
    buttons.addView(pill("Cancel",false,d::dismiss),weight(m.dp(52),0));
    buttons.addView(pill("Download",true,()->{
      if(items.isEmpty())return;
      Media.Item i=items.get(sel[0]);
      String name=clean(in.getText().toString());
      if(name.isEmpty()){m.toast("Enter a file name");return;}
      Task t=new Task();
      t.id=System.currentTimeMillis();t.name=name;t.url=i.url;t.audio=i.only?null:i.audio;
      t.ref=i.ref;t.ua=i.ua;t.hls=i.hls;t.ext=ext(i,fixed);t.mime=Task.mime(t.ext);
      t.total=i.size>0?i.size:-1;
      if(i.fmt!=null){t.url=page;t.audio=null;t.hls=false;t.ytdl=i.fmt;}
      int chosen=0;
      for(CheckBox c:boxes)if(c.isChecked())chosen++;
      try{
        for(int k=0;k<boxes.size();k++){
          if(!boxes.get(k).isChecked())continue;
          Media.Sub s=subs.get(k);
          t.subs.put(new JSONObject().put("url",s.url).put("ref",s.ref).put("ua",s.ua)
            .put("label",chosen==1?"":clean(media.label(s))));
        }
      }catch(JSONException e){}
      Downloader.add(m,t);d.dismiss();m.toast("Download started");
    }),weight(m.dp(52),10));
    if(items.isEmpty())buttons.getChildAt(1).setVisibility(View.GONE);
    root.addView(buttons);

    paint.run();
    d.setContentView(root);d.show();
    Window w=d.getWindow();
    w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(-1,-2);w.setGravity(Gravity.BOTTOM);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    if(old==null){
      root.setTranslationY(m.dp(120));
      root.animate().translationY(0).setDuration(250).setInterpolator(new DecelerateInterpolator());
    }
    m.h.postDelayed(new Runnable(){public void run(){
      if(d.isShowing()&&root.getParent()!=null){if(yt&&got==null&&Ytdl.ready(page)){again.run();return;}paint.run();m.h.postDelayed(this,700);}
    }},700);
  }

  private boolean config;
  private ImageView action(int icon,String label,boolean on){
    ImageView v=m.ibtn(icon,Main.P,()->{});
    v.setPadding(m.dp(9),m.dp(9),m.dp(9),m.dp(9));v.setContentDescription(label);
    v.setBackground(m.ripple(m.fill(on?Main.TONAL:Main.BG,20)));
    return v;
  }
  private void sortMenu(View anchor,int sort,Runnable again){
    LinearLayout p=m.column();p.setPadding(0,m.dp(6),0,m.dp(6));p.setBackground(m.fill(Color.WHITE,20));p.setClipToOutline(true);
    PopupWindow w=new PopupWindow(p,m.dp(232),-2,true);
    w.setBackgroundDrawable(m.fill(Color.WHITE,20));w.setElevation(m.dp(8));
    String[] sorts={"Highest quality","Lowest quality","Largest size","Smallest size"};
    for(int k=0;k<sorts.length;k++){
      int n=k;
      choice(p,sorts[k],k==sort,()->{w.dismiss();m.sp.edit().putInt("sort",n).apply();again.run();});
    }
    w.showAsDropDown(anchor,0,0,Gravity.END);
  }
  private void choice(LinearLayout p,String label,boolean on,Runnable click){
    LinearLayout r=new LinearLayout(m);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(m.dp(14),0,m.dp(16),0);
    TextView t=m.text(label,15);
    if(on){t.setTextColor(Main.P);t.setTypeface(null,1);}
    r.addView(t,weight(-2,0));
    ImageView ok=m.img(R.drawable.ic_check,Main.P);ok.setVisibility(on?View.VISIBLE:View.INVISIBLE);
    r.addView(ok,m.dp(20),m.dp(20));
    r.setBackground(m.ripple(m.fill(on?Main.TONAL:Color.WHITE,0)));r.setOnClickListener(v->click.run());
    r.setSelected(on);
    p.addView(r,-1,m.dp(48));
  }

  static String status(Task t){
    long done=t.done.get();
    switch(t.state){
      case Task.DONE:return join("Done",Media.mb(t.total),t.note);
      case Task.FAILED:return "Failed: "+t.error;
      case Task.PAUSED:return join("Paused",Media.mb(done));
      case Task.QUEUED:return "Waiting";
    }
    if(t.phase!=null)return t.phase+"…";
    String left=t.speed>0&&t.total>done?time((t.total-done)/(double)t.speed):null;
    return join((int)(t.frac*100)+"%",Media.mb(done)+(t.total>0?" / "+(t.hls?"≈ ":"")+Media.mb(t.total):""),
      Media.mb(t.speed)+"/s",left==null?null:left+" left");
  }

  void downloads(){
    Task.load(m);
    Dialog d=m.screen();LinearLayout p=m.page(d,"Downloads"),list=m.column();
    LinearLayout bar=new LinearLayout(m);
    bar.addView(pill("Pause all",false,()->{
      for(Task t:Task.ALL)if(t.state<Task.PAUSED)Downloader.pause(m,t);
    }),weight(m.dp(40),0));
    bar.addView(pill("Resume all",false,()->{
      for(Task t:Task.ALL)if(t.state==Task.PAUSED||t.state==Task.FAILED)Downloader.resume(m,t);
    }),weight(m.dp(40),8));
    bar.addView(pill("Clear done",false,()->{
      for(Task t:Task.ALL)if(t.state==Task.DONE)Task.ALL.remove(t);
      Task.save();
    }),weight(m.dp(40),8));
    p.addView(bar);p.addView(list,-1,-2);
    List<Runnable> rows=new ArrayList<>();
    new Runnable(){
      String last;
      public void run(){
        if(!d.isShowing())return;
        StringBuilder s=new StringBuilder("#");
        for(Task t:Task.ALL)s.append(t.id).append(':').append(t.state).append(',');
        if(!s.toString().equals(last)){
          last=s.toString();list.removeAllViews();rows.clear();
          for(Task t:Task.ALL)rows.add(card(list,t));
          if(rows.isEmpty()){
            TextView e=muted("No downloads yet",16);e.setGravity(Gravity.CENTER);e.setPadding(0,m.dp(96),0,0);list.addView(e);
          }
        }
        for(Runnable r:rows)r.run();
        m.h.postDelayed(this,500);
      }
    }.run();
  }
  Runnable card(LinearLayout list,Task t){
    LinearLayout c=m.column();c.setBackground(m.ripple(m.fill(Color.WHITE,24)));
    c.setPadding(m.dp(14),m.dp(12),m.dp(6),m.dp(12));
    LinearLayout r=new LinearLayout(m);r.setGravity(Gravity.CENTER_VERTICAL);
    r.addView(tile(t.mime.startsWith("video")||t.mime.startsWith("audio")?R.drawable.ic_movie:R.drawable.ic_download),m.dp(48),m.dp(48));
    LinearLayout col=m.column();
    TextView name=m.text(t.name+"."+t.ext,15);name.setMaxLines(2);
    TextView status=muted("",12);
    if(t.state==Task.FAILED)status.setTextColor(0xffb3261e);
    col.addView(name);col.addView(status);
    r.addView(col,weight(-2,8));
    if(t.state==Task.DONE){
      r.addView(m.ibtn(R.drawable.ic_share,Main.SUB,()->share(t)));
      r.addView(m.ibtn(R.drawable.ic_delete,Main.SUB,()->new AlertDialog.Builder(m).setTitle("Remove download?")
        .setPositiveButton("Delete file",(a,b)->Downloader.remove(m,t,true))
        .setNeutralButton("Remove from list",(a,b)->Downloader.remove(m,t,false))
        .setNegativeButton("Keep",null).show()));
      c.setOnClickListener(v->open(t));
    }else{
      if(t.state==Task.PAUSED)r.addView(m.ibtn(R.drawable.ic_play,Main.P,()->Downloader.resume(m,t)));
      else if(t.state==Task.FAILED)r.addView(m.ibtn(R.drawable.ic_reload,Main.P,()->Downloader.resume(m,t)));
      else r.addView(m.ibtn(R.drawable.ic_pause,Main.P,()->Downloader.pause(m,t)));
      r.addView(m.ibtn(R.drawable.ic_close,Main.SUB,()->new AlertDialog.Builder(m).setTitle("Cancel download?")
        .setMessage("Partial data will be deleted.")
        .setPositiveButton("Cancel download",(a,b)->Downloader.remove(m,t,true))
        .setNegativeButton("Keep",null).show()));
    }
    c.addView(r);
    Wave wave=new Wave(m);
    if(t.state!=Task.DONE){
      LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,m.dp(12));
      wp.topMargin=m.dp(8);wp.rightMargin=m.dp(8);c.addView(wave,wp);
    }
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=m.dp(10);list.addView(c,lp);
    return ()->{status.setText(status(t));wave.set(t.frac,t.state==Task.RUNNING);};
  }
  void open(Task t){
    try{
      m.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(t.uri),t.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }catch(Exception e){m.toast("No app can open this file");}
  }
  void share(Task t){
    m.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(t.mime)
      .putExtra(Intent.EXTRA_STREAM,Uri.parse(t.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share"));
  }

  void settings(){settings(m.screen(),0);}
  private void settings(Dialog d,int y){
    LinearLayout p=m.page(d,"Settings");
    ScrollView scroll=(ScrollView)p.getParent();
    scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
      public boolean onPreDraw(){scroll.getViewTreeObserver().removeOnPreDrawListener(this);scroll.scrollTo(0,y);return true;}
    });
    Runnable again=()->settings(d,scroll.getScrollY());
    themes(again,p);
    updates(d,again,p);
    engines(p);
    LinearLayout g=m.group(p,"Downloads");
    location(g);
    slider(g,"Connections per download","conn",8,32);
    slider(g,"Simultaneous downloads","max",3,5);
    m.group(p,"Privacy").addView(adSwitch());
    LinearLayout c=m.group(p,"Clear data");
    m.row(c,R.drawable.ic_history,"Clear history","Visited and recently closed pages",()->confirm("Clear history?","This cannot be undone.",()->{
      m.history.clear();m.closed.clear();
      for(Main.Tab t:m.tabs)t.w.clearHistory();
    }));
    m.row(c,R.drawable.ic_globe,"Clear cookies","Cookies and site storage",()->confirm("Clear cookies?","You will be signed out of websites.",()->{
      android.webkit.CookieManager k=android.webkit.CookieManager.getInstance();
      k.removeAllCookies(x->k.flush());
      android.webkit.WebStorage.getInstance().deleteAllData();
    }));
    m.row(c,R.drawable.ic_delete,"Clear cache","Temporary web files",()->confirm("Clear cache?","Pages will reload from the network.",()->m.cur.w.clearCache(true)));
  }
  void themes(Runnable again,LinearLayout p){
    LinearLayout g=m.group(p,"Theme"),row=null;
    g.setBackground(m.fill(Color.WHITE,20));g.setPadding(m.dp(10),m.dp(6),m.dp(10),m.dp(6));
    for(int i=0;i<Accent.C.length;i++){
      if(i%6==0){g.addView(muted(i==0?"Solid":"Mixed",13));row=new LinearLayout(m);g.addView(row);}
      int n=i;int[] c=Accent.C[i];
      ImageView v=m.img(R.drawable.ic_check,i==Accent.index(m.sp)?Color.WHITE:Color.TRANSPARENT);
      GradientDrawable x=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{c[0],c[c.length-1]});
      x.setShape(GradientDrawable.OVAL);v.setBackground(x);v.setPadding(m.dp(10),m.dp(10),m.dp(10),m.dp(10));
      v.setContentDescription(Accent.NAMES[i]+" theme");
      v.setOnClickListener(z->{m.sp.edit().putInt("theme",n).apply();m.retheme();again.run();});
      FrameLayout cell=new FrameLayout(m);cell.addView(v,new FrameLayout.LayoutParams(m.dp(40),m.dp(40),Gravity.CENTER));
      row.addView(cell,weight(m.dp(52),0));
    }
  }
  void updates(Dialog d,Runnable again,LinearLayout p){
    LinearLayout g=m.group(p,"Updates"),every=new LinearLayout(m);
    if(m.updater.available())m.row(g,R.drawable.ic_download,"Update available: v"+m.updater.latest(),"Tap to update or ignore",()->m.updater.prompt(true));
    m.row(g,R.drawable.ic_reload,"Check now","Current version "+m.updater.current(),()->m.updater.check(true,()->{if(d.isShowing())again.run();}));
    String[] names={"Weekly","15 days","Monthly"};
    for(int k=0;k<names.length;k++){
      int days=Updater.DAYS[k];
      every.addView(pill(names[k],days==m.sp.getInt("upEvery",7),()->{m.sp.edit().putInt("upEvery",days).apply();again.run();}),weight(m.dp(40),k==0?0:8));
    }
    every.setPadding(0,m.dp(8),0,0);g.addView(every);
  }
  static TextView subtitle(LinearLayout row){return (TextView)((LinearLayout)row.getChildAt(1)).getChildAt(1);}
  String ytSub(){
    if(Engines.ytBusy)return "Updating…";
    String v=com.yausername.youtubedl_android.YoutubeDL.getInstance().version(m);
    return v==null?"Bundled version":"Version "+v;
  }
  String npeSub(){
    String cur=m.getString(R.string.npe),last=m.sp.getString("npeVer","");
    return last.isEmpty()||last.equals(cur)?cur+" · tap to check":last+" is out, installed "+cur+". Ships with the next app update.";
  }
  void engines(LinearLayout p){
    LinearLayout g=m.group(p,"Engines (checked weekly)");
    LinearLayout y=m.row(g,R.drawable.ic_reload,"Update yt-dlp",ytSub(),()->{});
    TextView ys=subtitle(y);
    y.setOnClickListener(v->{ys.setText("Updating…");m.engines.ytdl(true,()->ys.setText(ytSub()));});
    LinearLayout n=m.row(g,R.drawable.ic_info,"NewPipeExtractor",npeSub(),()->{});
    TextView ns=subtitle(n);
    n.setOnClickListener(v->{ns.setText("Checking…");m.engines.extractor(true,()->ns.setText(npeSub()));});
  }
  String folder(){
    String d=m.sp.getString("dir",null);
    if(d==null)return "Internal storage/Download";
    String[] p=DocumentsContract.getTreeDocumentId(Uri.parse(d)).split(":",2);
    return (p[0].equals("primary")?"Internal storage":p[0])+(p.length>1&&!p[1].isEmpty()?"/"+p[1]:"");
  }
  void location(LinearLayout g){
    LinearLayout r=m.row(g,R.drawable.ic_folder,"Download location",folder(),()->{});
    ((LinearLayout.LayoutParams)r.getLayoutParams()).bottomMargin=m.dp(8);
    TextView s=subtitle(r);
    r.setOnClickListener(v->m.pickDir(()->s.setText(folder())));
    ImageView reset=m.ibtn(R.drawable.ic_reset,Main.SUB,()->{m.sp.edit().remove("dir").apply();s.setText(folder());});
    reset.setContentDescription("Reset to Download");r.addView(reset);
  }
  void confirm(String title,String message,Runnable go){
    new AlertDialog.Builder(m).setTitle(title).setMessage(message)
      .setPositiveButton("Clear",(a,b)->{go.run();m.toast("Cleared");})
      .setNegativeButton("Cancel",null).show();
  }
  void saved(String title,Store store,int icon){
    Dialog d=m.screen();LinearLayout p=m.page(d,title),list=m.column();
    if(store==m.history)m.filled(p,R.drawable.ic_delete,"Clear all",()->confirm("Clear history?","This cannot be undone.",()->{
      store.clear();d.dismiss();
    }));
    p.addView(list,-1,-2);
    fill(d,list,store,icon);
  }
  private void fill(Dialog d,LinearLayout list,Store store,int icon){
    list.removeAllViews();
    LinearLayout g=m.group(list,null);
    g.setPadding(0,m.dp(12),0,0);
    for(Store.Page x:store.list){
      LinearLayout r=Main.oneLine(m.row(g,icon,x.name(),x.url,()->{d.dismiss();m.go(x.url);}));
      ImageView del=m.ibtn(R.drawable.ic_close,Main.SUB,()->{store.remove(x.url);fill(d,list,store,icon);});
      del.setContentDescription("Remove");r.addView(del);
    }
    if(store.list.isEmpty()){
      TextView e=muted("Nothing here yet",16);e.setGravity(Gravity.CENTER);e.setPadding(0,m.dp(96),0,0);g.addView(e,-1,-2);
    }
  }
  void slider(LinearLayout g,String title,String key,int def,int max){
    LinearLayout c=m.column();c.setBackground(m.fill(Color.WHITE,20));c.setPadding(m.dp(12),m.dp(12),m.dp(12),m.dp(12));
    int v=m.sp.getInt(key,def);
    LinearLayout top=new LinearLayout(m);top.setGravity(Gravity.CENTER_VERTICAL);
    top.addView(m.text(title,16),weight(-2,0));
    TextView t=m.text(""+v,14);t.setTextColor(Main.P);t.setTypeface(null,1);t.setGravity(Gravity.CENTER);
    t.setMinWidth(m.dp(40));t.setBackground(m.fill(Main.TONAL,14));
    top.addView(t);
    Slider s=new Slider(m);s.setMin(1);s.setMax(max);s.setProgress(v);s.setContentDescription(title);
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      public void onProgressChanged(SeekBar b,int n,boolean user){t.setText(""+n);m.sp.edit().putInt(key,n).apply();b.invalidate();}
      public void onStartTrackingTouch(SeekBar b){}
      public void onStopTrackingTouch(SeekBar b){}
    });
    c.addView(top);
    LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,m.dp(48));sp.leftMargin=sp.rightMargin=m.dp(4);sp.topMargin=m.dp(4);
    c.addView(s,sp);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=m.dp(8);g.addView(c,lp);
  }
  Switch adSwitch(){
    Switch s=new Switch(m);s.setText("Ad blocker");s.setTextSize(16);s.setTextColor(Main.INK);
    s.setBackground(m.fill(Color.WHITE,20));s.setPadding(m.dp(16),m.dp(18),m.dp(16),m.dp(18));
    s.setChecked(m.ads.enabled);
    tint(s);
    s.setOnCheckedChangeListener((v,on)->m.adblock(on));
    return s;
  }
  static void tint(Switch s){
    ColorStateList c=new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{Main.P,0xff79747e});
    s.setThumbTintList(c);s.setTrackTintList(c);
  }
}
