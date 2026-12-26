package com.blazeftl.vidsnap;

import android.content.Context;
import org.json.JSONObject;

class Engines{
  static final long WEEK=7*86400000L;
  static volatile boolean ytBusy,npeBusy;
  final Main m;
  private long tried;
  Engines(Main m){this.m=m;}

  void auto(){
    long now=System.currentTimeMillis();
    if(!m.sp.getBoolean("setup",false)||now-tried<3600000)return;
    tried=now;
    if(now-m.sp.getLong("dlpLast",0)>=WEEK)ytdl(false,null);
    if(now-m.sp.getLong("npeLast",0)>=WEEK)extractor(false,null);
  }

  void ytdl(boolean manual,Runnable done){
    if(ytBusy)return;
    if(!Downloader.JOBS.isEmpty()){
      if(manual)m.toast("Wait for downloads to finish");
      if(done!=null)done.run();
      return;
    }
    ytBusy=true;
    Context c=m.getApplicationContext();
    new Thread(()->{
      String result;
      try{result=Ytdl.update(c)?"yt-dlp updated":"yt-dlp is up to date";}
      catch(Exception e){result="yt-dlp update failed";}
      String msg=result;
      m.h.post(()->{
        ytBusy=false;
        if(manual)m.toast(msg);
        if(done!=null)done.run();
      });
    }).start();
  }

  void extractor(boolean manual,Runnable done){
    if(npeBusy)return;
    npeBusy=true;
    new Thread(()->{
      String found=null;
      try{found=new JSONObject(Media.text("https://api.github.com/repos/TeamNewPipe/NewPipeExtractor/releases/latest",null,"VidSnap")).getString("tag_name");}
      catch(Exception e){}
      String tag=found;
      m.h.post(()->{
        npeBusy=false;
        if(tag!=null)m.sp.edit().putString("npeVer",tag).putLong("npeLast",System.currentTimeMillis()).apply();
        if(manual)m.toast(tag==null?"Check failed":tag.equals(m.getString(R.string.npe))?"NewPipeExtractor is up to date":"NewPipeExtractor "+tag+" is out");
        if(done!=null)done.run();
      });
    }).start();
  }
}
