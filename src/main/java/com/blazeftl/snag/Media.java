package com.blazeftl.snag;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.webkit.CookieManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

class Media {
  static class Item{
    final String label,url,ref,ua;final long size;final boolean hls,master;
    Item(String label,String url,String ref,String ua,long size,boolean hls,boolean master){
      this.label=label;this.url=url;this.ref=ref;this.ua=ua;this.size=size;this.hls=hls;this.master=master;
    }
  }
  static final ExecutorService POOL=Executors.newFixedThreadPool(4);
  final List<Item> items=new CopyOnWriteArrayList<>();
  final Set<String> seen=ConcurrentHashMap.newKeySet(),children=ConcurrentHashMap.newKeySet();

  static boolean looks(String u){return u.matches("(?i)[^?#]*\\.(m3u8|mp4|webm|m4v|mov)([?#].*)?");}
  void clear(){items.clear();seen.clear();children.clear();}

  void probe(String u,String ref,String ua){
    if(!seen.add(u))return;
    POOL.execute(()->{try{
      if(u.split("[?#]")[0].toLowerCase().endsWith(".m3u8"))hls(u,ref,ua);
      else{
        long n=length(u,ref,ua);
        if((n<0||n>300000)&&!children.contains(u))items.add(new Item("Video file",u,ref,ua,n,false,false));
      }
    }catch(Exception e){}});
  }

  void hls(String u,String ref,String ua)throws Exception{
    String t=text(u,ref,ua);
    if(!t.startsWith("#EXTM3U")||drm(t))return;
    String[] l=t.split("\\r?\\n");
    if(!t.contains("#EXT-X-STREAM-INF")){
      if(!children.contains(u))items.add(new Item("HLS stream",u,ref,ua,estimate(u,l,ref,ua),true,false));
      return;
    }
    double secs=-1;
    for(int i=0;i<l.length;i++){
      if(l[i].startsWith("#EXT-X-STREAM-INF")){
        int j=i+1;
        while(j<l.length&&(l[j].isEmpty()||l[j].startsWith("#")))j++;
        if(j==l.length)break;
        String v=abs(u,l[j]);
        if(!children.add(v))continue;
        if(secs<0){String m=text(v,ref,ua);if(drm(m))return;secs=duration(m);}
        String res=attr(l[i],"RESOLUTION"),bw=attr(l[i],"AVERAGE-BANDWIDTH");
        if(bw==null)bw=attr(l[i],"BANDWIDTH");
        long b=bw==null?0:Long.parseLong(bw);
        String label=res!=null?res.substring(res.indexOf('x')+1)+"p":b/1000+" kbps";
        items.add(new Item(label,v,ref,ua,(long)(b/8*secs),true,true));
      }else if(l[i].startsWith("#EXT-X-MEDIA:")&&l[i].contains("TYPE=AUDIO")){
        String a=attr(l[i],"URI");
        if(a!=null&&children.add(a=abs(u,a)))items.add(new Item("Audio only, "+attr(l[i],"NAME"),a,ref,ua,-1,true,true));
      }
    }
    items.removeIf(x->!x.master&&children.contains(x.url));
    items.sort((a,b)->Long.compare(b.size,a.size));
  }

  static double duration(String m){
    double s=0;
    Matcher x=Pattern.compile("#EXTINF:([\\d.]+)").matcher(m);
    while(x.find())s+=Double.parseDouble(x.group(1));
    return s;
  }
  static long estimate(String u,String[] lines,String ref,String ua){
    int n=0;String first=null;
    for(String s:lines)if(!s.isEmpty()&&!s.startsWith("#")){if(first==null)first=s;n++;}
    try{return first==null?-1:length(abs(u,first),ref,ua)*n;}catch(Exception e){return -1;}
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
    c.setRequestProperty("User-Agent",ua);c.setRequestProperty("Referer",ref);
    String k=CookieManager.getInstance().getCookie(u);
    if(k!=null)c.setRequestProperty("Cookie",k);
    return c;
  }
  static byte[] get(String u,String ref,String ua)throws IOException{
    HttpURLConnection c=open(u,ref,ua);
    if(c.getResponseCode()>=400)throw new IOException("HTTP "+c.getResponseCode());
    try(InputStream in=c.getInputStream()){
      ByteArrayOutputStream o=new ByteArrayOutputStream();
      byte[] b=new byte[65536];
      for(int n;(n=in.read(b))>0;)o.write(b,0,n);
      return o.toByteArray();
    }
  }
  static String text(String u,String ref,String ua)throws IOException{return new String(get(u,ref,ua),StandardCharsets.UTF_8);}
  static long length(String u,String ref,String ua)throws IOException{
    HttpURLConnection c=open(u,ref,ua);
    c.setRequestMethod("HEAD");c.setRequestProperty("Accept-Encoding","identity");
    try{return c.getResponseCode()<400?c.getContentLengthLong():-1;}finally{c.disconnect();}
  }
  static String size(long n){
    return n<=0?"size unknown":n<1<<30?String.format("%.1f MB",n/1048576f):String.format("%.2f GB",n/1073741824f);
  }
  static void system(Context x,String u,String ref,String ua,String name){
    DownloadManager.Request r=new DownloadManager.Request(Uri.parse(u))
      .addRequestHeader("User-Agent",ua).addRequestHeader("Referer",ref)
      .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
      .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);
    String k=CookieManager.getInstance().getCookie(u);
    if(k!=null)r.addRequestHeader("Cookie",k);
    x.getSystemService(DownloadManager.class).enqueue(r);
  }
}
