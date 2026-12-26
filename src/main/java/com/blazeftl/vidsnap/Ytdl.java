package com.blazeftl.vidsnap;

import android.content.Context;
import android.net.Uri;
import android.webkit.CookieManager;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.json.*;

class Ytdl{
  static final Map<String,List<Media.Item>> CACHE=new ConcurrentHashMap<>();
  static final Map<String,String> ERRORS=new ConcurrentHashMap<>();
  static final Set<String> BUSY=ConcurrentHashMap.newKeySet();
  static final Map<String,String> TITLES=new ConcurrentHashMap<>();
  private static boolean init,tried;

  static synchronized void init(Context c)throws Exception{
    if(init)return;
    YoutubeDL.getInstance().init(c);
    FFmpeg.getInstance().init(c);
    init=true;
  }
  static synchronized boolean update(Context c)throws Exception{
    init(c);
    Object s=YoutubeDL.getInstance().updateYoutubeDL(c,YoutubeDL.UpdateChannel._STABLE);
    c.getSharedPreferences("p",0).edit().putLong("dlpLast",System.currentTimeMillis()).apply();
    return "DONE".equals(String.valueOf(s));
  }
  static synchronized void fresh(Context c)throws Exception{
    init(c);
    if(!tried&&System.currentTimeMillis()-c.getSharedPreferences("p",0).getLong("dlpLast",0)>=Engines.WEEK){
      tried=true;
      try{update(c);}catch(Exception e){}
    }
  }
  static String site(String u){
    if(u.matches("(?i)https?://([\\w-]+\\.)?(youtube\\.com|youtu\\.be)/.*"))return "yt";
    return u.matches("(?i)https?://([\\w-]+\\.)?(instagram\\.com|facebook\\.com|fb\\.watch)/.*")?"meta":"other";
  }
  static boolean social(String u){
    return u.matches("(?i)https?://([\\w-]+\\.)?(instagram\\.com/(reel|reels|p|tv|stories)/.+|facebook\\.com/(reel|watch|videos|stories|share/[vr]|[^?#]+/videos)[/?].+|fb\\.watch/.+)");
  }
  static boolean ready(String page){return CACHE.containsKey(page);}
  static String error(String page){return ERRORS.getOrDefault(page,"No files");}
  static void retry(String page){if(ERRORS.remove(page)!=null)CACHE.remove(page);}
  static void stop(long id){YoutubeDL.getInstance().destroyProcessById("t"+id);}

  static YoutubeDLRequest request(Context c,String page,String ua)throws IOException{
    YoutubeDLRequest r=new YoutubeDLRequest(page);
    r.addOption("--no-playlist");
    String all=CookieManager.getInstance().getCookie(page),host=Uri.parse(page).getHost();
    if(ua!=null&&(host==null||!host.endsWith("instagram.com")))r.addOption("--user-agent",ua);
    if(all!=null&&host!=null){
      String domain="."+host.replaceFirst("^(www|m)\\.","");
      StringBuilder b=new StringBuilder("# Netscape HTTP Cookie File\n");
      for(String p:all.split("; *")){
        int eq=p.indexOf('=');
        if(eq>0)b.append(domain).append("\tTRUE\t/\tTRUE\t2147483647\t").append(p,0,eq).append('\t').append(p.substring(eq+1)).append('\n');
      }
      File f=new File(c.getCacheDir(),"cookies-"+host+".txt");
      Files.write(f.toPath(),b.toString().getBytes(StandardCharsets.UTF_8));
      r.addOption("--cookies",f.getPath());
    }
    return r;
  }

  static List<Media.Item> get(Context c,String page,String ua){
    List<Media.Item> l=CACHE.get(page);
    if(l==null&&BUSY.add(page))new Thread(()->{
      List<Media.Item> out=new ArrayList<>();
      try{
        fresh(c);
        YoutubeDLRequest r=request(c,page,ua);
        r.addOption("-J");
        parse(new JSONObject(YoutubeDL.getInstance().execute(r).getOut()),page,ua,out);
      }catch(Exception e){
        String s=String.valueOf(e.getMessage()).trim();
        s=s.substring(s.lastIndexOf('\n')+1);
        if(s.contains("empty media response")||s.contains("impersonat"))s="Instagram blocked yt-dlp. Log in on this page, or play the video and use VidSnap.";
        ERRORS.put(page,s);
      }
      CACHE.put(page,out);BUSY.remove(page);
    }).start();
    return l;
  }

  static void parse(JSONObject o,String page,String ua,List<Media.Item> out)throws JSONException{
    JSONArray a=o.optJSONArray("formats");
    if(a==null)a=new JSONArray().put(o);
    double secs=o.optDouble("duration",0);
    String title=o.optString("title").trim();
    if(!title.isEmpty())TITLES.put(page,title);
    String sound=null;long soundSize=0;double rate=-1;
    for(int k=0;k<a.length();k++){
      JSONObject f=a.getJSONObject(k);
      if("none".equals(f.optString("vcodec"))&&f.optDouble("tbr",0)>rate){rate=f.optDouble("tbr",0);sound=f.optString("url");soundSize=size(f,secs);}
    }
    for(int k=a.length()-1;k>=0;k--){
      JSONObject f=a.getJSONObject(k);
      String url=f.optString("url"),v=f.optString("vcodec"),ext=f.optString("ext","mp4");
      if(!url.startsWith("http")||ext.equals("mhtml"))continue;
      boolean only=v.equals("none"),mute="none".equals(f.optString("acodec"));
      Media.Item i=new Media.Item(url,page,ua,size(f,secs),false);
      i.only=only;i.w=f.optInt("width");i.h=f.optInt("height");i.secs=secs;
      i.ext=only?ext:"mp4";i.fmt=f.optString("format_id","best");
      if(!only&&mute&&sound!=null){i.fmt+="+bestaudio";i.audio=sound;if(i.size>0)i.size+=soundSize;}
      if(i.h==0&&!only)i.name="Format "+f.optString("format_id","best");
      i.poster=o.optString("thumbnail",null);
      out.add(i);
    }
  }
  static long size(JSONObject f,double secs){
    long n=f.optLong("filesize",f.optLong("filesize_approx",0));
    return n>0?n:(long)(f.optDouble("tbr",0)*125*secs);
  }
  static void thumb(Media.Item i){
    if(i.asked||i.poster==null)return;
    i.asked=true;
    Media.META.execute(()->i.thumb=Media.image(i.poster,i.ref,i.ua));
  }

  static List<Media.Item> arrange(List<Media.Item> in,int sort,boolean hide){
    List<Media.Item> out=new ArrayList<>();
    if(in==null)return out;
    for(Media.Item i:in)if(!hide||i.only||i.size<=0||i.size>=1<<20)out.add(i);
    if(out.isEmpty())out.addAll(in);
    Comparator<Media.Item> quality=Comparator.<Media.Item>comparingInt(Media.Item::res).thenComparingLong(i->i.size),
      size=Comparator.comparingLong(i->i.size),
      by=sort<2?quality:size;
    if(sort==0||sort==2)by=by.reversed();
    out.sort(Comparator.<Media.Item,Boolean>comparing(i->i.only).thenComparing(by));
    return out;
  }

  static void download(Context c,Downloader.Job j)throws Exception{
    Task t=j.t;File dir=j.dir;
    t.phase="Preparing";
    fresh(c);
    YoutubeDLRequest r=request(c,t.url,t.ua);
    r.addOption("-f",t.ytdl);
    r.addOption("-o",dir.getPath()+"/yt.%(ext)s");
    if(t.ytdl.contains("+"))r.addOption("--merge-output-format","mp4");
    j.check();t.phase=null;
    Thread watch=new Thread(()->{
      try{
        while(true){
          long n=0;
          File[] l=dir.listFiles();
          if(l!=null)for(File f:l)n+=f.length();
          t.done.set(n);
          if(t.total>0)t.frac=Math.min(.99f,(float)n/t.total);
          Thread.sleep(1000);
        }
      }catch(InterruptedException e){}
    });
    watch.start();
    try{YoutubeDL.getInstance().execute(r,"t"+t.id);}
    finally{watch.interrupt();}
    j.check();
    File out=null;
    File[] l=dir.listFiles();
    if(l!=null)for(File f:l)if(f.getName().startsWith("yt.")&&!f.getName().endsWith(".part")&&(out==null||f.length()>out.length()))out=f;
    if(out==null)throw new IOException("yt-dlp produced no file");
    t.ext=out.getName().substring(out.getName().lastIndexOf('.')+1);t.mime=Task.mime(t.ext);
    j.save(out);
  }
}
