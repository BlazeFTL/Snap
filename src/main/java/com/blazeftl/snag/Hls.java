package com.blazeftl.snag;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

public class Hls extends Service {
  static int ids=1;
  int active;
  public IBinder onBind(Intent i){return null;}

  public int onStartCommand(Intent i,int flags,int sid){
    int id=ids++;
    String url=i.getStringExtra("url"),ref=i.getStringExtra("ref"),ua=i.getStringExtra("ua"),name=i.getStringExtra("name");
    NotificationManager nm=getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("dl","Downloads",NotificationManager.IMPORTANCE_LOW));
    Notification.Builder b=new Notification.Builder(this,"dl").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(name).setOnlyAlertOnce(true);
    startForeground(id,b.build());
    active++;
    new Thread(()->{
      String result="Saved to Downloads";
      try{run(url,ref,ua,name,p->nm.notify(id,b.setProgress(100,p,false).build()));}
      catch(Exception e){result="Failed: "+e.getMessage();}
      String done=result;
      new Handler(Looper.getMainLooper()).post(()->{
        if(--active==0){stopForeground(true);stopSelf();}
        nm.cancel(id);
        nm.notify(id+1000,b.setContentText(done).setProgress(0,0,false).build());
      });
    }).start();
    return START_NOT_STICKY;
  }

  void run(String url,String ref,String ua,String name,IntConsumer progress)throws Exception{
    String t=Media.text(url,ref,ua);
    if(Media.drm(t))throw new IOException("DRM protected");
    if(t.contains("#EXT-X-BYTERANGE"))throw new IOException("Byte-range HLS not supported");
    List<Callable<byte[]>> jobs=new ArrayList<>();
    byte[] key=null;String iv=null;long seq=0;boolean mp4=false;
    for(String s:t.split("\\r?\\n")){
      if(s.startsWith("#EXT-X-MEDIA-SEQUENCE:"))seq=Long.parseLong(s.substring(22).trim());
      else if(s.startsWith("#EXT-X-KEY:")){
        String m=Media.attr(s,"METHOD");
        key=null;
        if("AES-128".equals(m)){key=Media.get(Media.abs(url,Media.attr(s,"URI")),ref,ua);iv=Media.attr(s,"IV");}
        else if(!"NONE".equals(m))throw new IOException("Unsupported encryption");
      }else if(s.startsWith("#EXT-X-MAP:")){
        mp4=true;
        String m=Media.abs(url,Media.attr(s,"URI"));
        jobs.add(()->fetch(m,ref,ua));
      }else if(!s.isEmpty()&&!s.startsWith("#")){
        String seg=Media.abs(url,s);
        byte[] k=key,v=ivOf(iv,seq++);
        jobs.add(()->{
          byte[] data=fetch(seg,ref,ua);
          if(k==null)return data;
          Cipher c=Cipher.getInstance("AES/CBC/PKCS5Padding");
          c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(k,"AES"),new IvParameterSpec(v));
          return c.doFinal(data);
        });
      }
    }
    if(jobs.isEmpty())throw new IOException("No segments");
    ContentValues cv=new ContentValues();
    cv.put(MediaStore.MediaColumns.DISPLAY_NAME,name+(mp4?".mp4":".ts"));
    cv.put(MediaStore.MediaColumns.MIME_TYPE,mp4?"video/mp4":"video/mp2t");
    cv.put(MediaStore.MediaColumns.IS_PENDING,1);
    ContentResolver cr=getContentResolver();
    Uri out=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
    ExecutorService ex=Executors.newFixedThreadPool(6);
    try(OutputStream o=cr.openOutputStream(out)){
      ArrayDeque<Future<byte[]>> q=new ArrayDeque<>();
      int sent=0,last=-1;
      for(int done=1;done<=jobs.size();done++){
        while(sent<jobs.size()&&q.size()<8)q.add(ex.submit(jobs.get(sent++)));
        o.write(q.poll().get());
        int p=done*100/jobs.size();
        if(p!=last)progress.accept(last=p);
      }
    }catch(Exception e){cr.delete(out,null,null);throw e;}
    finally{ex.shutdownNow();}
    cv.clear();cv.put(MediaStore.MediaColumns.IS_PENDING,0);
    cr.update(out,cv,null,null);
  }

  static byte[] fetch(String u,String ref,String ua)throws IOException{
    IOException err=null;
    for(int i=0;i<3;i++)try{return Media.get(u,ref,ua);}catch(IOException e){err=e;}
    throw err;
  }
  static byte[] ivOf(String hex,long seq){
    byte[] s=(hex==null?BigInteger.valueOf(seq):new BigInteger(hex.substring(2),16)).toByteArray(),o=new byte[16];
    int n=Math.min(s.length,16);
    System.arraycopy(s,s.length-n,o,16-n,n);
    return o;
  }
}
