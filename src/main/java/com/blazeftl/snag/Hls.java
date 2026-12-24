package com.blazeftl.snag;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.file.Files;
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
      try{if(!run(url,ref,ua,name,p->nm.notify(id,b.setProgress(100,p,false).build())))result="Saved without remux";}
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

  boolean run(String url,String ref,String ua,String name,IntConsumer progress)throws Exception{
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
    File tmp=File.createTempFile("hls",null,getCacheDir());
    ExecutorService ex=Executors.newFixedThreadPool(6);
    try{
      try(OutputStream o=new FileOutputStream(tmp)){
        ArrayDeque<Future<byte[]>> q=new ArrayDeque<>();
        int sent=0,last=-1;
        for(int done=1;done<=jobs.size();done++){
          while(sent<jobs.size()&&q.size()<8)q.add(ex.submit(jobs.get(sent++)));
          byte[] data=q.poll().get();
          int off=mp4?0:sync(data);
          o.write(data,off,data.length-off);
          int p=done*100/jobs.size();
          if(p!=last)progress.accept(last=p);
        }
      }
      return publish(tmp,name,mp4);
    }finally{ex.shutdownNow();tmp.delete();}
  }

  static int sync(byte[] d){
    for(int i=0;i<65536&&i+376<d.length;i++)if(d[i]==0x47&&d[i+188]==0x47&&d[i+376]==0x47)return i;
    return 0;
  }

  Uri create(String file,String mime){
    ContentValues cv=new ContentValues();
    cv.put(MediaStore.MediaColumns.DISPLAY_NAME,file);
    cv.put(MediaStore.MediaColumns.MIME_TYPE,mime);
    cv.put(MediaStore.MediaColumns.IS_PENDING,1);
    return getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
  }

  boolean publish(File tmp,String name,boolean fmp4)throws Exception{
    ContentResolver cr=getContentResolver();
    Uri out=create(name+".mp4","video/mp4");
    boolean muxed=true;
    try{
      try(ParcelFileDescriptor fd=cr.openFileDescriptor(out,"rw")){remux(tmp,fd.getFileDescriptor());}
      catch(Exception e){
        muxed=false;
        cr.delete(out,null,null);
        out=create(name+(fmp4?".mp4":".ts"),fmp4?"video/mp4":"video/mp2t");
        try(OutputStream o=cr.openOutputStream(out)){Files.copy(tmp.toPath(),o);}
      }
    }catch(Exception e){cr.delete(out,null,null);throw e;}
    ContentValues cv=new ContentValues();
    cv.put(MediaStore.MediaColumns.IS_PENDING,0);
    cr.update(out,cv,null,null);
    return muxed;
  }

  static final int[] RATES={96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350,44100,44100,44100};

  static void remux(File in,FileDescriptor out)throws Exception{
    MediaExtractor ex=new MediaExtractor();
    MediaMuxer mx=null;
    try{
      ex.setDataSource(in.getPath());
      mx=new MediaMuxer(out,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      int n=ex.getTrackCount();
      int[] map=new int[n];
      boolean[] audio=new boolean[n];
      for(int i=0;i<n;i++){
        MediaFormat f=ex.getTrackFormat(i);
        String mime=f.getString(MediaFormat.KEY_MIME);
        audio[i]=mime.startsWith("audio/");
        if(!audio[i]&&!mime.startsWith("video/"))continue;
        if(audio[i])f.setInteger(MediaFormat.KEY_IS_ADTS,0);
        map[i]=mx.addTrack(f);
        ex.selectTrack(i);
      }
      mx.start();
      ByteBuffer buf=ByteBuffer.allocate(8<<20);
      MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
      long base=-1;
      for(int size;(size=ex.readSampleData(buf,0))>=0;ex.advance()){
        int i=ex.getSampleTrackIndex();
        if(base<0)base=ex.getSampleTime();
        long t=Math.max(0,ex.getSampleTime()-base);
        int flags=(ex.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
        if(audio[i]&&size>7&&(buf.get(0)&0xff)==0xff&&(buf.get(1)&0xf6)==0xf0){
          for(int p=0,k=0;p+7<=size;k++){
            int head=(buf.get(p+1)&1)==1?7:9;
            int len=((buf.get(p+3)&3)<<11)|((buf.get(p+4)&255)<<3)|((buf.get(p+5)&255)>>5);
            if(len<=head||p+len>size)break;
            info.set(p+head,len-head,t+k*1024000000L/RATES[(buf.get(p+2)>>2)&15],flags);
            mx.writeSampleData(map[i],buf,info);
            p+=len;
          }
        }else{
          info.set(0,size,t,flags);
          mx.writeSampleData(map[i],buf,info);
        }
      }
      mx.stop();
    }finally{
      ex.release();
      if(mx!=null)mx.release();
    }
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
