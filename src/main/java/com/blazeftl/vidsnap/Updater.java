package com.blazeftl.vidsnap;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

class Updater{
  static final String REPO="BlazeFTL/VidSnap",STATUS="com.blazeftl.vidsnap.INSTALL";
  static final int[] DAYS={7,15,30};
  static final long DAY=86400000L;
  final Main m;
  private boolean busy,asked,showing,loading;
  private long tried;
  Updater(Main m){this.m=m;}

  String current(){
    try{return m.getPackageManager().getPackageInfo(m.getPackageName(),0).versionName;}
    catch(PackageManager.NameNotFoundException e){return "0";}
  }
  String latest(){return m.sp.getString("upVer","");}
  boolean available(){return !latest().isEmpty()&&newer(latest(),current());}
  private static int num(String[] v,int i){
    try{return i<v.length?Integer.parseInt(v[i].replaceAll("\\D.*","")):0;}
    catch(NumberFormatException e){return 0;}
  }
  private static boolean newer(String a,String b){
    String[] x=a.split("\\."),y=b.split("\\.");
    for(int i=0;i<Math.max(x.length,y.length);i++)if(num(x,i)!=num(y,i))return num(x,i)>num(y,i);
    return false;
  }

  void auto(){
    if(!m.sp.getBoolean("setup",false))return;
    long now=System.currentTimeMillis();
    if(now-m.sp.getLong("upLast",0)<m.sp.getInt("upEvery",7)*DAY){if(!asked)prompt(false);}
    else if(now-tried>3600000){tried=now;check(false,null);}
  }

  private static HttpURLConnection open(String url)throws IOException{
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
    c.setConnectTimeout(15000);c.setReadTimeout(30000);
    c.setRequestProperty("User-Agent","VidSnap");
    return c;
  }
  private static String asset(JSONArray a)throws JSONException{
    List<String> abis=new ArrayList<>(Arrays.asList(Build.SUPPORTED_ABIS));
    abis.add("universal");
    for(String abi:abis)for(int i=0;i<a.length();i++){
      JSONObject o=a.getJSONObject(i);
      if(o.getString("name").endsWith("-"+abi+".apk"))return o.getString("browser_download_url");
    }
    return "";
  }

  void check(boolean manual,Runnable done){
    if(busy)return;
    busy=true;
    new Thread(()->{
      String ver=null,url="",notes="",error="Update check failed";
      try{
        HttpURLConnection c=open("https://api.github.com/repos/"+REPO+"/releases/latest");
        int code=c.getResponseCode();
        if(code==404)ver="";
        else if(code!=200)error="GitHub error "+code;
        else try(InputStream in=c.getInputStream()){
          JSONObject o=new JSONObject(new Scanner(in,"UTF-8").useDelimiter("\\A").next());
          url=asset(o.getJSONArray("assets"));
          notes=o.optString("body").split("## Changed files")[0].replace("## Changes","").trim();
          ver=o.getString("tag_name").replaceFirst("^[vV]","");
        }
      }catch(Exception e){}
      String v=ver,u=url,n=notes,err=error;
      m.h.post(()->{
        busy=false;
        if(v==null){if(manual)m.toast(err);return;}
        m.sp.edit().putString("upVer",v).putString("upUrl",u).putString("upNotes",n).putLong("upLast",System.currentTimeMillis()).apply();
        if(manual&&!available())m.toast(v.isEmpty()?"No release found":"You have the latest version");
        if(done!=null)done.run();
        prompt(manual);
      });
    }).start();
  }

  void prompt(boolean force){
    if(showing||!available()||m.isFinishing()||!force&&System.currentTimeMillis()<m.sp.getLong("upSnooze",0))return;
    asked=showing=true;
    Dialog d=new Dialog(m);
    LinearLayout p=m.panel("Update available"),r=new LinearLayout(m);
    p.addView(m.text("v"+current()+" → v"+latest(),15));
    String n=m.sp.getString("upNotes","");
    if(!n.isEmpty())p.addView(m.pages.muted(n.length()>600?n.substring(0,600)+"…":n,13));
    p.addView(m.pages.pill("Update",true,()->{d.dismiss();install();}),-1,m.dp(48));
    p.addView(m.pages.header("Ignore for"));
    for(int days:DAYS)r.addView(m.pages.pill(days+" days",false,()->{
      m.sp.edit().putLong("upSnooze",System.currentTimeMillis()+days*DAY).apply();d.dismiss();
    }),m.pages.weight(m.dp(44),days==7?0:8));
    p.addView(r);
    d.setOnDismissListener(x->showing=false);
    m.show(d,p);
  }

  private void install(){
    String url=m.sp.getString("upUrl","");
    if(url.isEmpty()){
      m.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+REPO+"/releases/latest")));
      return;
    }
    if(loading)return;
    loading=true;
    Dialog d=new Dialog(m);
    LinearLayout p=m.panel("Downloading update");
    Wave wave=new Wave(m);p.addView(wave,-1,m.dp(16));
    m.show(d,p);
    new Thread(()->{
      PackageInstaller pi=m.getPackageManager().getPackageInstaller();
      int id=-1;
      boolean ok=false;
      try{
        id=pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
        try(PackageInstaller.Session s=pi.openSession(id)){
          HttpURLConnection c=open(url);
          long total=c.getContentLengthLong(),got=0;
          try(InputStream in=c.getInputStream();OutputStream out=s.openWrite("apk",0,-1)){
            byte[] b=new byte[65536];
            int last=0;
            for(int n;(n=in.read(b))>0;){
              out.write(b,0,n);got+=n;
              int pct=total>0?(int)(got*100/total):0;
              if(pct!=last){last=pct;m.h.post(()->wave.set(pct/100f,true));}
            }
            s.fsync(out);
          }
          int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
          s.commit(PendingIntent.getActivity(m,9,new Intent(m,Main.class).setAction(STATUS),flags).getIntentSender());
          ok=true;
        }
      }catch(Exception e){
        if(id>=0)try{pi.abandonSession(id);}catch(Exception x){}
      }
      boolean sent=ok;
      m.h.post(()->{
        loading=false;
        if(d.isShowing())d.dismiss();
        if(!sent)m.toast("Update failed");
      });
    }).start();
  }

  boolean status(Intent i){
    if(!STATUS.equals(i.getAction()))return false;
    int s=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
    if(s==PackageInstaller.STATUS_PENDING_USER_ACTION){
      Intent ask=i.getParcelableExtra(Intent.EXTRA_INTENT);
      if(ask!=null)m.startActivity(ask);
    }else if(s!=PackageInstaller.STATUS_SUCCESS&&s!=PackageInstaller.STATUS_FAILURE_ABORTED)
      m.toast("Install failed: "+i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    return true;
  }
}
