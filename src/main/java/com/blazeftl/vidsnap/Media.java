package com.blazeftl.vidsnap;

import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.webkit.CookieManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

class Media{
  static class Item{
    final String url,ref,ua;final boolean hls;
    String name,audio;volatile long size;volatile int w,h;volatile double secs;boolean master,only;
    Item(String url,String ref,String ua,long size,boolean hls){this.url=url;this.ref=ref;this.ua=ua;this.size=size;this.hls=hls;}
    String label(){return only?"Audio"+(name==null?"":" · "+name):h>0?h+"p":name!=null?name:hls?"Stream":"Video";}
  }
  static class Sub{
    final String url,ref,ua;
    Sub(String url,String ref,String ua){this.url=url;this.ref=ref;this.ua=ua;}
  }
  static final ExecutorService POOL=Executors.newFixedThreadPool(4),META=Executors.newFixedThreadPool(2);
  final List<Item> items=new CopyOnWriteArrayList<>();
  final List<Sub> subs=new CopyOnWriteArrayList<>();
  final Set<String> seen=ConcurrentHashMap.newKeySet(),children=ConcurrentHashMap.newKeySet(),
    subSeen=ConcurrentHashMap.newKeySet(),parts=ConcurrentHashMap.newKeySet();
  final Map<String,String> labels=new ConcurrentHashMap<>();
  volatile int gen;

  static boolean looks(String u){return u.matches("(?i)[^?#]*\\.(m3u8|mp4|webm|m4v|mov)([?#].*)?");}
  void clear(){gen++;items.clear();seen.clear();children.clear();subs.clear();subSeen.clear();parts.clear();labels.clear();}

  List<Item> videos(){
    List<Item> out=new ArrayList<>(items);
    out.sort((a,b)->a.only!=b.only?(a.only?1:-1):a.h!=b.h?b.h-a.h:Long.compare(b.size,a.size));
    return out;
  }
  int resolutions(){int n=0;for(Item i:items)if(!i.only)n++;return n;}
  List<Sub> subtitles(){
    List<Sub> out=new ArrayList<>();
    for(Sub s:subs)if(!parts.contains(s.url))out.add(s);
    return out;
  }
  String label(Sub s){
    String n=labels.get(s.url);
    if(n!=null)return n;
    String f=Uri.parse(s.url).getLastPathSegment();
    return f==null?"Subtitle":f.replaceAll("\\.[a-zA-Z0-9]+$","");
  }

  void probe(String u,String ref,String ua){
    if(!seen.add(u))return;
    int g=gen;
    POOL.execute(()->{try{
      if(u.split("[?#]")[0].toLowerCase().endsWith(".m3u8"))hls(u,ref,ua,g);
      else{
        long n=length(u,ref,ua);
        if((n<0||n>300000)&&!children.contains(u)&&g==gen){
          Item i=new Item(u,ref,ua,n,false);items.add(i);META.execute(()->details(i));
        }
      }
    }catch(Exception e){}});
  }
  void sub(String u,String label,String ref,String ua){
    if(!label.isEmpty())labels.put(u,label);
    if(!subSeen.add(u))return;
    int g=gen;
    POOL.execute(()->{try{
      String body=text(u,ref,ua);
      if(body.startsWith("#EXTM3U")){
        for(String s:body.split("\\r?\\n"))if(!s.isEmpty()&&!s.startsWith("#"))parts.add(abs(u,s));
      }else if(!Subs.valid(body))return;
      if(g==gen)subs.add(new Sub(u,ref,ua));
    }catch(Exception e){}});
  }

  void hls(String u,String ref,String ua,int g)throws Exception{
    String t=text(u,ref,ua);
    if(!t.startsWith("#EXTM3U")||drm(t)||g!=gen)return;
    String[] l=t.split("\\r?\\n");
    if(!t.contains("#EXT-X-STREAM-INF")){
      for(String s:l)if(!s.startsWith("#")&&Subs.looks(s.trim())){sub(u,"",ref,ua);return;}
      if(children.contains(u))return;
      Item i=new Item(u,ref,ua,-1,true);i.secs=duration(t);items.add(i);
      META.execute(()->details(i));
      return;
    }
    Map<String,String> audio=new HashMap<>();
    for(String s:l){
      if(!s.startsWith("#EXT-X-MEDIA:"))continue;
      String type=attr(s,"TYPE"),uri=attr(s,"URI"),name=attr(s,"NAME");
      if(uri==null)continue;
      uri=abs(u,uri);
      if("SUBTITLES".equals(type)){children.add(uri);sub(uri,name==null?"":name,ref,ua);}
      else if("AUDIO".equals(type)){
        String group=attr(s,"GROUP-ID");
        if("YES".equals(attr(s,"DEFAULT"))||!audio.containsKey(group))audio.put(group,uri);
        if(children.add(uri)){Item i=new Item(uri,ref,ua,-1,true);i.only=true;i.master=true;i.name=name;items.add(i);}
      }
    }
    double secs=-1;
    for(int i=0;i<l.length;i++){
      if(!l[i].startsWith("#EXT-X-STREAM-INF"))continue;
      int j=i+1;
      while(j<l.length&&(l[j].isEmpty()||l[j].startsWith("#")))j++;
      if(j==l.length)break;
      String v=abs(u,l[j]);
      if(!children.add(v))continue;
      if(secs<0){String m=text(v,ref,ua);if(drm(m))return;secs=duration(m);}
      String res=attr(l[i],"RESOLUTION"),bw=attr(l[i],"AVERAGE-BANDWIDTH"),group=attr(l[i],"AUDIO");
      if(bw==null)bw=attr(l[i],"BANDWIDTH");
      long b=bw==null?0:Long.parseLong(bw);
      Item x=new Item(v,ref,ua,(long)(b/8*secs),true);
      x.master=true;x.secs=secs;x.audio=group==null?null:audio.get(group);
      if(res!=null){String[] r=res.split("x");x.w=Integer.parseInt(r[0]);x.h=Integer.parseInt(r[1]);}
      else x.name=b/1000+" kbps";
      if(g==gen)items.add(x);
    }
    items.removeIf(x->!x.master&&children.contains(x.url));
  }

  void details(Item i){
    File f=null;
    try{
      if(i.hls){
        Hls.Plan p=Hls.plan(i.url,i.ref,i.ua);
        int first=p.mp4&&p.segs.size()>1?1:0;
        byte[] data=p.fetch(first);
        i.size=(long)data.length*(p.segs.size()-first);
        f=File.createTempFile("probe",null);
        try(OutputStream o=new FileOutputStream(f)){if(first>0)o.write(p.fetch(0));o.write(data);}
      }
      MediaMetadataRetriever r=new MediaMetadataRetriever();
      try{
        if(f!=null)r.setDataSource(f.getPath());
        else{
          Map<String,String> head=new HashMap<>();
          head.put("User-Agent",i.ua);head.put("Referer",i.ref);
          String k=CookieManager.getInstance().getCookie(i.url);
          if(k!=null)head.put("Cookie",k);
          r.setDataSource(i.url,head);
        }
        i.w=(int)num(r,MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
        i.h=(int)num(r,MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
        if(!i.hls)i.secs=num(r,MediaMetadataRetriever.METADATA_KEY_DURATION)/1000.0;
      }finally{r.release();}
    }catch(Exception e){}
    finally{if(f!=null)f.delete();}
  }
  static long num(MediaMetadataRetriever r,int key){
    String s=r.extractMetadata(key);
    return s==null?0:Long.parseLong(s);
  }

  static double duration(String m){
    double s=0;
    Matcher x=Pattern.compile("#EXTINF:([\\d.]+)").matcher(m);
    while(x.find())s+=Double.parseDouble(x.group(1));
    return s;
  }
  static String attr(String line,String n){
    Matcher m=Pattern.compile("[:,]"+n+"=(\"[^\"]*\"|[^,]*)").matcher(line);
    return m.find()?m.group(1).replace("\"",""):null;
  }
  static String abs(String base,String r)throws IOException{return new URL(new URL(base),r.trim()).toString();}
  static boolean drm(String t){return t.contains("SAMPLE-AES")||t.contains("skd://")||t.contains("edef8ba9");}

  static HttpURLConnection open(String u,String ref,String ua)throws IOException{
    HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();
    c.setConnectTimeout(15000);c.setReadTimeout(30000);
    if(ua!=null)c.setRequestProperty("User-Agent",ua);
    if(ref!=null&&ref.startsWith("http"))c.setRequestProperty("Referer",ref);
    String k=CookieManager.getInstance().getCookie(u);
    if(k!=null)c.setRequestProperty("Cookie",k);
    return c;
  }
  static byte[] get(String u,String ref,String ua,long off,long len)throws IOException{
    HttpURLConnection c=open(u,ref,ua);
    if(off>=0)c.setRequestProperty("Range","bytes="+off+"-"+(off+len-1));
    int code=c.getResponseCode();
    if(code>=400)throw new IOException("HTTP "+code);
    try(InputStream in=c.getInputStream()){
      ByteArrayOutputStream o=new ByteArrayOutputStream();
      byte[] b=new byte[65536];
      for(int n;(n=in.read(b))>0;)o.write(b,0,n);
      byte[] all=o.toByteArray();
      return off>=0&&code==200?Arrays.copyOfRange(all,(int)off,(int)(off+len)):all;
    }
  }
  static String text(String u,String ref,String ua)throws IOException{return new String(get(u,ref,ua,-1,0),StandardCharsets.UTF_8);}
  static long length(String u,String ref,String ua)throws IOException{
    HttpURLConnection c=open(u,ref,ua);
    c.setRequestMethod("HEAD");c.setRequestProperty("Accept-Encoding","identity");
    try{return c.getResponseCode()<400?c.getContentLengthLong():-1;}finally{c.disconnect();}
  }
  static String mb(long n){
    return n<1<<30?String.format("%.1f MB",Math.max(0,n)/1048576f):String.format("%.2f GB",n/1073741824f);
  }
  static String size(long n){return n<=0?"size unknown":mb(n);}
}
