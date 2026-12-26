package com.blazeftl.vidsnap;

import android.content.Context;
import android.webkit.MimeTypeMap;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

class Task{
  static final int QUEUED=0,RUNNING=1,PAUSED=2,DONE=3,FAILED=4;
  static final List<Task> ALL=new CopyOnWriteArrayList<>();
  static File store;
  long id;String name,url,audio,ref,ua,ext,mime,uri,error,note,ytdl;boolean hls;
  JSONArray subs=new JSONArray(),subUris=new JSONArray();
  volatile int state;volatile long total=-1,speed;volatile float frac;volatile String phase;
  final AtomicLong done=new AtomicLong();

  static synchronized void load(Context c){
    if(store!=null)return;
    store=new File(c.getFilesDir(),"tasks.json");
    try{
      JSONArray a=new JSONArray(new String(Files.readAllBytes(store.toPath()),StandardCharsets.UTF_8));
      for(int i=0;i<a.length();i++){
        JSONObject o=a.getJSONObject(i);
        Task t=new Task();
        t.id=o.getLong("id");t.name=o.getString("name");t.url=o.getString("url");
        t.audio=o.optString("audio",null);t.ref=o.optString("ref",null);t.ua=o.optString("ua",null);
        t.ext=o.getString("ext");t.mime=o.getString("mime");t.uri=o.optString("uri",null);
        t.error=o.optString("error",null);t.note=o.optString("note",null);t.hls=o.optBoolean("hls");t.ytdl=o.optString("ytdl",null);
        t.subs=o.getJSONArray("subs");t.subUris=o.getJSONArray("subUris");
        t.total=o.optLong("total",-1);t.done.set(o.optLong("done"));t.frac=(float)o.optDouble("frac",0);
        t.state=o.getInt("state");
        if(t.state==RUNNING)t.state=QUEUED;
        ALL.add(t);
      }
    }catch(IOException|JSONException e){}
  }
  static synchronized void save(){
    try{
      JSONArray a=new JSONArray();
      for(Task t:ALL)a.put(new JSONObject().put("id",t.id).put("name",t.name).put("url",t.url).put("audio",t.audio)
        .put("ref",t.ref).put("ua",t.ua).put("ext",t.ext).put("mime",t.mime).put("uri",t.uri).put("error",t.error)
        .put("note",t.note).put("hls",t.hls).put("ytdl",t.ytdl).put("subs",t.subs).put("subUris",t.subUris).put("total",t.total)
        .put("done",t.done.get()).put("frac",(double)t.frac).put("state",t.state));
      File tmp=new File(store.getPath()+".tmp");
      Files.write(tmp.toPath(),a.toString().getBytes(StandardCharsets.UTF_8));
      tmp.renameTo(store);
    }catch(IOException|JSONException e){}
  }
  File dir(Context c){
    File base=c.getExternalFilesDir(null);
    File d=new File(base==null?c.getFilesDir():base,"dl/"+id);
    d.mkdirs();return d;
  }
  static void wipe(File f){
    if(f==null)return;
    File[] l=f.listFiles();
    if(l!=null)for(File x:l)wipe(x);
    f.delete();
  }
  static String mime(String e){
    e=e.toLowerCase();
    if(e.equals("apk"))return "application/vnd.android.package-archive";
    if(e.equals("m4a"))return "audio/mp4";
    if(e.equals("ts"))return "video/mp2t";
    if(e.equals("srt"))return "application/x-subrip";
    String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
    return m==null?"application/octet-stream":m;
  }
}
