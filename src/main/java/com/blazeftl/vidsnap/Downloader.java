package com.blazeftl.vidsnap;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Downloader extends Service{
  static final Map<Long,Job> JOBS=new ConcurrentHashMap<>();
  final Handler h=new Handler(Looper.getMainLooper());
  final Map<Long,Long> last=new HashMap<>();
  PowerManager.WakeLock lock;

  static void send(Context c,String action){c.startForegroundService(new Intent(c,Downloader.class).setAction(action));}
  static void add(Context c,Task t){Task.ALL.add(0,t);Task.save();send(c,"pump");}
  static void halt(long id){Job j=JOBS.get(id);if(j!=null){j.halt=true;if(j.t.ytdl!=null)Ytdl.stop(id);}}
  static void pause(Context c,Task t){t.state=Task.PAUSED;t.speed=0;halt(t.id);Task.save();send(c,"pump");}
  static void resume(Context c,Task t){t.state=Task.QUEUED;t.error=null;Task.save();send(c,"pump");}
  static void remove(Context c,Task t,boolean files){
    Task.ALL.remove(t);
    if(JOBS.containsKey(t.id))halt(t.id);else Task.wipe(t.dir(c));
    if(files){
      delete(c,t.uri);
      for(int i=0;i<t.subUris.length();i++)delete(c,t.subUris.optString(i));
    }
    Task.save();send(c,"pump");
  }
  static void delete(Context c,String u){
    if(u==null)return;
    try{
      Uri x=Uri.parse(u);
      if("media".equals(x.getAuthority()))c.getContentResolver().delete(x,null,null);
      else DocumentsContract.deleteDocument(c.getContentResolver(),x);
    }catch(Exception e){}
  }

  public IBinder onBind(Intent i){return null;}
  public void onCreate(){
    super.onCreate();Task.load(this);
    nm().createNotificationChannel(new NotificationChannel("dl","Downloads",NotificationManager.IMPORTANCE_LOW));
    lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"vidsnap:dl");
    lock.setReferenceCounted(false);
  }
  public int onStartCommand(Intent i,int flags,int sid){
    startForeground(1,summary());
    if(i!=null&&"pauseall".equals(i.getAction()))for(Task t:Task.ALL)if(t.state<Task.PAUSED){t.state=Task.PAUSED;halt(t.id);}
    pump();
    return START_STICKY;
  }
  public void onDestroy(){h.removeCallbacksAndMessages(null);if(lock.isHeld())lock.release();super.onDestroy();}

  void pump(){
    int running=0,max=getSharedPreferences("p",0).getInt("max",3);
    boolean waiting=false;
    for(Job j:JOBS.values())if(!j.halt)running++;
    for(int i=Task.ALL.size()-1;i>=0;i--){
      Task t=Task.ALL.get(i);
      if(t.state!=Task.QUEUED)continue;
      if(running<max&&!JOBS.containsKey(t.id)){
        t.state=Task.RUNNING;Job j=new Job(t);JOBS.put(t.id,j);j.start();running++;
      }else waiting=true;
    }
    h.removeCallbacks(tick);
    if(JOBS.isEmpty()&&!waiting){
      Task.save();lock.release();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }else{lock.acquire(6*3600_000L);h.postDelayed(tick,1000);}
  }
  final Runnable tick=new Runnable(){public void run(){
    for(Task t:Task.ALL){
      if(t.state!=Task.RUNNING)continue;
      long d=t.done.get();Long p=last.put(t.id,d);
      if(p!=null)t.speed=Math.max(0,d-p);
    }
    Task.save();nm().notify(1,summary());h.postDelayed(this,1000);
  }};

  NotificationManager nm(){return getSystemService(NotificationManager.class);}
  Notification.Builder base(int icon){
    Intent open=new Intent(this,Main.class).putExtra("downloads",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    return new Notification.Builder(this,"dl").setSmallIcon(icon).setOnlyAlertOnce(true)
      .setContentIntent(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
  }
  Notification summary(){
    int n=0;float f=0;long speed=0;String name="Downloads";
    for(Task t:Task.ALL)if(t.state==Task.RUNNING){n++;f+=t.frac;speed+=t.speed;name=t.name;}
    Notification.Builder b=base(android.R.drawable.stat_sys_download).setOngoing(true)
      .setContentTitle(n>1?n+" downloads":name).setContentText(Media.mb(speed)+"/s")
      .setProgress(100,n==0?0:(int)(f*100/n),n==0);
    if(n>0)b.addAction(new Notification.Action.Builder(null,"Pause all",PendingIntent.getService(this,1,
      new Intent(this,Downloader.class).setAction("pauseall"),PendingIntent.FLAG_IMMUTABLE)).build());
    return b.build();
  }

  interface Work{void run(int i)throws Exception;}

  class Job extends Thread{
    final Task t;volatile boolean halt;File dir;
    Job(Task t){this.t=t;}
    public void run(){
      try{
        dir=t.dir(Downloader.this);
        int conn=Math.max(1,getSharedPreferences("p",0).getInt("conn",8));
        if(t.uri==null){if(t.ytdl!=null)Ytdl.download(Downloader.this,this);else if(t.hls)hlsFile(conn);else direct(conn);}
        subtitles();
        check();
        t.state=Task.DONE;t.frac=1;
      }catch(Exception e){
        if(!halt&&t.state==Task.RUNNING){t.state=Task.FAILED;t.error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
      }finally{
        t.speed=0;t.phase=null;
        if(t.state==Task.DONE||!Task.ALL.contains(t))Task.wipe(dir);
        Task.save();
        boolean done=!halt&&(t.state==Task.DONE||t.state==Task.FAILED);
        h.post(()->{
          JOBS.remove(t.id);
          if(done)nm().notify((int)t.id|2,base(android.R.drawable.stat_sys_download_done).setContentTitle(t.name)
            .setContentText(t.state==Task.DONE?"Download complete":"Failed: "+t.error).setAutoCancel(true).build());
          pump();
        });
      }
    }
    void check()throws InterruptedIOException{if(halt)throw new InterruptedIOException("Stopped");}
    String http(int code){
      return code==403||code==410?"Link expired (HTTP "+code+"). Reload the page and download again."
        :code==200?"Server ignored resume range":"HTTP "+code;
    }
    HttpURLConnection conn(String url)throws IOException{
      HttpURLConnection c=Media.open(url,t.ref,t.ua);
      c.setRequestProperty("Accept-Encoding","identity");
      return c;
    }

    void pool(int n,Queue<Integer> q,Work w,Runnable every)throws Exception{
      ExecutorService ex=Executors.newFixedThreadPool(n);
      AtomicReference<Exception> err=new AtomicReference<>();
      for(int k=0;k<n;k++)ex.execute(()->{
        int fails=0;Integer i;
        while(!halt&&(i=q.poll())!=null){
          try{w.run(i);fails=0;}
          catch(Exception e){
            err.set(e);q.add(i);
            if(halt||++fails>4)break;
            SystemClock.sleep(fails*1000L);
          }
        }
      });
      ex.shutdown();
      while(!ex.awaitTermination(1,TimeUnit.SECONDS))every.run();
      every.run();
      check();
      if(!q.isEmpty())throw err.get()!=null?err.get():new IOException("Download failed");
    }

    void direct(int n)throws Exception{
      File data=new File(dir,"data");
      if(t.audio==null){fetch(t.url,data,n);check();save(data);return;}
      File audio=new File(dir,"a.bin"),mp4=new File(dir,"out.mp4");
      if(!audio.exists()){
        File part=new File(dir,"a.part");
        fetch(t.audio,part,n);check();
        if(!part.renameTo(audio))throw new IOException("Cannot write file");
      }
      fetch(t.url,data,n);check();
      merge(data,audio,mp4);
    }
    void fetch(String url,File data,int n)throws Exception{
      HttpURLConnection c=conn(url);
      c.setRequestProperty("Range","bytes=0-0");
      long size;boolean ranged;
      try{
        int code=c.getResponseCode();
        if(code>=400)throw new IOException(http(code));
        String r=c.getHeaderField("Content-Range");
        ranged=code==206&&r!=null&&!r.endsWith("*");
        size=ranged?Long.parseLong(r.substring(r.lastIndexOf('/')+1).trim()):code==206?-1:c.getContentLengthLong();
      }finally{c.disconnect();}
      t.total=size;
      if(ranged&&size>0)ranges(url,data,size,n);else single(url,data,size);
    }
    void merge(File video,File audio,File out)throws Exception{
      t.phase="Merging";
      boolean muxed=true;
      try{Hls.remux(audio==null?new File[]{video}:new File[]{video,audio},out);}
      catch(Exception e){muxed=false;}
      check();
      if(muxed){save(out);return;}
      if(Hls.isTs(video)){t.ext="ts";t.mime=Task.mime("ts");}
      t.note="Saved without remux";
      save(video);
      if(audio!=null){
        String e=Hls.isTs(audio)?"ts":"m4a";
        Uri u=publish(audio,t.name+".audio."+e,Task.mime(e));
        synchronized(Task.class){t.subUris.put(u.toString());}
      }
    }
    void single(String url,File data,long size)throws Exception{
      t.done.set(0);
      HttpURLConnection c=conn(url);
      try{
        if(c.getResponseCode()>=400)throw new IOException(http(c.getResponseCode()));
        try(InputStream in=c.getInputStream();OutputStream o=new FileOutputStream(data)){
          byte[] b=new byte[65536];
          for(int n;(n=in.read(b))>=0;){
            check();o.write(b,0,n);
            long d=t.done.addAndGet(n);
            if(size>0)t.frac=(float)d/size;
          }
        }
      }finally{c.disconnect();}
      if(size>0&&data.length()!=size)throw new IOException("Incomplete download");
    }
    void ranges(String url,File data,long size,int n)throws Exception{
      String parts=data.getName().equals("data")?"parts":data.getName()+".parts";
      File state=new File(dir,parts),tmp=new File(dir,parts+".tmp");
      long[] p=null;
      if(data.exists()&&state.exists())try(DataInputStream in=new DataInputStream(new FileInputStream(state))){
        if(in.readLong()==size){p=new long[in.readInt()];for(int i=0;i<p.length;i++)p[i]=in.readLong();}
      }catch(IOException e){p=null;}
      if(p==null){
        long chunk=Math.min(9<<20,Math.max(1<<20,size/(n*4L)+1));
        p=new long[(int)((size+chunk-1)/chunk)*3];
        for(int i=0;i<p.length;i+=3){p[i]=p[i+1]=i/3*chunk;p[i+2]=Math.min(size,p[i]+chunk)-1;}
        try(RandomAccessFile f=new RandomAccessFile(data,"rw")){f.setLength(size);}
      }
      AtomicLongArray a=new AtomicLongArray(p);
      Queue<Integer> q=new ConcurrentLinkedQueue<>();
      long had=0;
      for(int i=0;i<p.length;i+=3){had+=p[i+1]-p[i];if(p[i+1]<=p[i+2])q.add(i);}
      t.done.set(had);
      pool(n,q,i->range(url,data,a,i),()->{
        try(DataOutputStream o=new DataOutputStream(new FileOutputStream(tmp))){
          o.writeLong(size);o.writeInt(a.length());
          for(int i=0;i<a.length();i++)o.writeLong(a.get(i));
        }catch(IOException e){return;}
        tmp.renameTo(state);
      });
    }
    void range(String url,File data,AtomicLongArray a,int i)throws Exception{
      long pos=a.get(i+1),end=a.get(i+2);
      HttpURLConnection c=conn(url);
      c.setRequestProperty("Range","bytes="+pos+"-"+end);
      try(RandomAccessFile f=new RandomAccessFile(data,"rw")){
        int code=c.getResponseCode();
        if(code!=206)throw new IOException(http(code));
        f.seek(pos);
        try(InputStream in=c.getInputStream()){
          byte[] b=new byte[65536];
          while(pos<=end){
            check();
            int n=in.read(b,0,(int)Math.min(b.length,end-pos+1));
            if(n<0)throw new IOException("Connection closed early");
            f.write(b,0,n);pos+=n;a.set(i+1,pos);
            t.frac=(float)t.done.addAndGet(n)/t.total;
          }
        }
      }finally{c.disconnect();}
    }

    void hlsFile(int n)throws Exception{
      File video=new File(dir,"v.bin"),audio=t.audio==null?null:new File(dir,"a.bin"),mp4=new File(dir,"out.mp4");
      t.done.set(0);
      stream(t.url,video,n,0,audio==null?.98f:.85f);
      if(audio!=null)stream(t.audio,audio,n,.85f,.98f);
      check();
      merge(video,audio,mp4);
    }
    void stream(String url,File out,int n,float from,float to)throws Exception{
      if(out.exists()){t.done.addAndGet(out.length());t.frac=to;return;}
      Hls.Plan p=Hls.plan(url,t.ref,t.ua);
      int count=p.segs.size();
      File parts=new File(dir,out.getName()+"."+count);parts.mkdirs();
      Queue<Integer> q=new ConcurrentLinkedQueue<>();
      AtomicInteger got=new AtomicInteger();
      for(int i=0;i<count;i++){
        File f=new File(parts,""+i);
        if(f.exists()){got.incrementAndGet();t.done.addAndGet(f.length());}else q.add(i);
      }
      t.total=-1;
      pool(n,q,i->{
        byte[] d=p.fetch(i);check();
        File tmp=new File(parts,i+".tmp");
        Files.write(tmp.toPath(),d);
        if(!tmp.renameTo(new File(parts,""+i)))throw new IOException("Cannot write segment");
        long done=t.done.addAndGet(d.length);
        float f=from+(to-from)*got.incrementAndGet()/count;
        t.frac=f;t.total=(long)(done/f);
      },()->{});
      File tmp=new File(dir,out.getName()+".tmp");
      try(OutputStream o=new FileOutputStream(tmp)){
        for(int i=0;i<count;i++){
          check();
          byte[] d=Files.readAllBytes(new File(parts,""+i).toPath());
          int off=p.mp4?0:Hls.sync(d);
          o.write(d,off,d.length-off);
        }
      }
      if(!tmp.renameTo(out))throw new IOException("Cannot write file");
      Task.wipe(parts);
    }

    void save(File f)throws IOException{
      t.phase="Saving";
      Uri u=publish(f,t.name+"."+t.ext,t.mime);
      try(Cursor c=getContentResolver().query(u,new String[]{MediaStore.MediaColumns.DISPLAY_NAME},null,null,null)){
        if(c!=null&&c.moveToFirst()){
          String s=c.getString(0);int dot=s.lastIndexOf('.');
          if(dot>0){t.name=s.substring(0,dot);t.ext=s.substring(dot+1);}
        }
      }
      t.uri=u.toString();t.total=f.length();t.done.set(f.length());t.phase=null;
      Task.save();
    }
    Uri publish(File f,String file,String mime)throws IOException{
      ContentResolver cr=getContentResolver();
      String dir=getSharedPreferences("p",0).getString("dir",null);
      ContentValues v=new ContentValues();
      Uri u=null;
      if(dir==null){
        v.put(MediaStore.MediaColumns.DISPLAY_NAME,file);
        v.put(MediaStore.MediaColumns.MIME_TYPE,mime);
        v.put(MediaStore.MediaColumns.IS_PENDING,1);
        u=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
      }else try{
        Uri tree=Uri.parse(dir);
        u=DocumentsContract.createDocument(cr,DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree)),mime,file);
      }catch(Exception e){}
      if(u==null)throw new IOException(dir==null?"Cannot create file":"Download folder unavailable. Choose it again in Settings.");
      boolean ok=false;
      try{
        try(InputStream in=new FileInputStream(f);OutputStream o=cr.openOutputStream(u)){
          byte[] b=new byte[262144];
          for(int n;(n=in.read(b))>0;){check();o.write(b,0,n);}
        }
        if(dir==null){
          v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);
          cr.update(u,v,null,null);
        }
        ok=true;
      }finally{if(!ok)delete(Downloader.this,u.toString());}
      return u;
    }
    void subtitles()throws Exception{
      int failed=0;
      while(t.subs.length()>0){
        check();t.phase="Subtitles";
        JSONObject s=t.subs.getJSONObject(0);
        try{
          String[] r=Subs.load(s.getString("url"),s.optString("ref",null),s.optString("ua",null));
          File f=new File(dir,"sub");
          Files.write(f.toPath(),r[1].getBytes(StandardCharsets.UTF_8));
          String label=s.optString("label");
          Uri u=publish(f,t.name+(label.isEmpty()?"":"."+label)+"."+r[0],Task.mime(r[0]));
          synchronized(Task.class){t.subUris.put(u.toString());}
        }catch(Exception e){check();failed++;}
        synchronized(Task.class){t.subs.remove(0);}
      }
      if(failed>0)t.note=failed+" subtitle(s) failed";
    }
  }
}
