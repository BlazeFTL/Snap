package com.blazeftl.vidsnap;

import android.media.*;
import java.io.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

class Hls{
  static class Seg{String url,key,iv;long seq,off=-1,len;}
  static class Plan{
    final List<Seg> segs=new ArrayList<>();
    final Map<String,byte[]> keys=new ConcurrentHashMap<>();
    boolean mp4;String ref,ua;
    byte[] fetch(int i)throws Exception{
      Seg s=segs.get(i);
      byte[] data=Media.get(s.url,ref,ua,s.off,s.len);
      if(s.key==null)return data;
      byte[] k=keys.get(s.key);
      if(k==null){k=Media.get(s.key,ref,ua,-1,0);keys.put(s.key,k);}
      Cipher c=Cipher.getInstance("AES/CBC/PKCS5Padding");
      c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(k,"AES"),new IvParameterSpec(ivOf(s.iv,s.seq)));
      return c.doFinal(data);
    }
  }

  static Plan plan(String url,String ref,String ua)throws IOException{
    if(url.contains("#dash="))return Dash.plan(url,ref,ua);
    String t=Media.text(url,ref,ua);
    if(Media.drm(t))throw new IOException("DRM protected");
    Plan p=new Plan();p.ref=ref;p.ua=ua;
    String key=null,iv=null;long seq=0,off=-1,len=0,end=0;
    for(String s:t.split("\\r?\\n")){
      s=s.trim();
      if(s.startsWith("#EXT-X-MEDIA-SEQUENCE:"))seq=Long.parseLong(s.substring(22).trim());
      else if(s.startsWith("#EXT-X-KEY:")){
        String m=Media.attr(s,"METHOD");
        if("AES-128".equals(m)){key=Media.abs(url,Media.attr(s,"URI"));iv=Media.attr(s,"IV");}
        else if("NONE".equals(m))key=null;
        else throw new IOException("Unsupported encryption");
      }else if(s.startsWith("#EXT-X-BYTERANGE:")){
        String[] r=s.substring(17).split("@");
        len=Long.parseLong(r[0].trim());off=r.length>1?Long.parseLong(r[1].trim()):end;
      }else if(s.startsWith("#EXT-X-MAP:")){
        p.mp4=true;
        Seg g=new Seg();g.url=Media.abs(url,Media.attr(s,"URI"));
        String r=Media.attr(s,"BYTERANGE");
        if(r!=null){String[] x=r.split("@");g.len=Long.parseLong(x[0]);g.off=x.length>1?Long.parseLong(x[1]):0;}
        if(key!=null&&iv!=null){g.key=key;g.iv=iv;}
        p.segs.add(g);
      }else if(!s.isEmpty()&&!s.startsWith("#")){
        Seg g=new Seg();g.url=Media.abs(url,s);g.key=key;g.iv=iv;g.seq=seq++;
        if(off>=0){g.off=off;g.len=len;end=off+len;off=-1;}else end=0;
        p.segs.add(g);
      }
    }
    if(p.segs.isEmpty())throw new IOException("No segments");
    return p;
  }

  static int sync(byte[] d){
    for(int i=0;i<65536&&i+376<d.length;i++)if(d[i]==0x47&&d[i+188]==0x47&&d[i+376]==0x47)return i;
    return 0;
  }
  static boolean isTs(File f){
    try(InputStream in=new FileInputStream(f)){return in.read()==0x47;}catch(IOException e){return false;}
  }
  static byte[] ivOf(String hex,long seq){
    byte[] s=(hex==null?BigInteger.valueOf(seq):new BigInteger(hex.substring(2),16)).toByteArray(),o=new byte[16];
    int n=Math.min(s.length,16);
    System.arraycopy(s,s.length-n,o,16-n,n);
    return o;
  }

  static final int[] RATES={96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350,44100,44100,44100};

  static void remux(File[] in,File out)throws Exception{
    MediaExtractor[] ex=new MediaExtractor[in.length];
    MediaMuxer mx=null;
    try{
      boolean webm;
      try(InputStream s=new FileInputStream(in[0])){webm=s.read()==0x1A;}
      mx=new MediaMuxer(out.getPath(),webm?MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM:MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      int[][] map=new int[in.length][];
      boolean[][] audio=new boolean[in.length][];
      for(int k=0;k<in.length;k++){
        ex[k]=new MediaExtractor();
        ex[k].setDataSource(in[k].getPath());
        int n=ex[k].getTrackCount();
        map[k]=new int[n];audio[k]=new boolean[n];
        for(int i=0;i<n;i++){
          MediaFormat f=ex[k].getTrackFormat(i);
          String mime=f.getString(MediaFormat.KEY_MIME);
          boolean a=mime.startsWith("audio/"),v=mime.startsWith("video/");
          if(!a&&!v||in.length>1&&(k==0?!v:!a))continue;
          audio[k][i]=a;
          if(a)f.setInteger(MediaFormat.KEY_IS_ADTS,0);
          map[k][i]=mx.addTrack(f);
          ex[k].selectTrack(i);
        }
      }
      mx.start();
      ByteBuffer buf=ByteBuffer.allocate(8<<20);
      MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
      long[] base=new long[in.length];
      for(int k=0;k<in.length;k++)base[k]=Math.max(0,ex[k].getSampleTime());
      while(true){
        int k=-1;long t=Long.MAX_VALUE;
        for(int j=0;j<in.length;j++)
          if(ex[j].getSampleTrackIndex()>=0&&Math.max(0,ex[j].getSampleTime()-base[j])<t){k=j;t=Math.max(0,ex[j].getSampleTime()-base[j]);}
        if(k<0)break;
        int size=ex[k].readSampleData(buf,0);
        if(size<0)break;
        int i=ex[k].getSampleTrackIndex();
        int flags=(ex[k].getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
        if(audio[k][i]&&size>7&&(buf.get(0)&0xff)==0xff&&(buf.get(1)&0xf6)==0xf0){
          for(int p=0,c=0;p+7<=size;c++){
            int head=(buf.get(p+1)&1)==1?7:9;
            int len=((buf.get(p+3)&3)<<11)|((buf.get(p+4)&255)<<3)|((buf.get(p+5)&255)>>5);
            if(len<=head||p+len>size)break;
            info.set(p+head,len-head,t+c*1024000000L/RATES[(buf.get(p+2)>>2)&15],flags);
            mx.writeSampleData(map[k][i],buf,info);
            p+=len;
          }
        }else{
          info.set(0,size,t,flags);
          mx.writeSampleData(map[k][i],buf,info);
        }
        ex[k].advance();
      }
      mx.stop();
    }finally{
      for(MediaExtractor e:ex)if(e!=null)e.release();
      if(mx!=null)mx.release();
    }
  }
}
