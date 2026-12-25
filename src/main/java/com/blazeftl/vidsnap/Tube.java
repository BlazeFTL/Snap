package com.blazeftl.vidsnap;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.stream.*;

class Tube{
  static final String UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
  static final Pattern ID=Pattern.compile("^https?://(?:(?:www\\.|m\\.|music\\.)?youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([\\w-]{11})");
  private static boolean ready;

  static String id(String u){Matcher m=ID.matcher(u);return m.find()?m.group(1):null;}

  static class Http extends org.schabi.newpipe.extractor.downloader.Downloader{
    @Override public Response execute(Request r)throws IOException,ReCaptchaException{
      HttpURLConnection c=(HttpURLConnection)new URL(r.url()).openConnection();
      c.setConnectTimeout(15000);c.setReadTimeout(30000);
      c.setRequestMethod(r.httpMethod());
      c.setRequestProperty("User-Agent",UA);
      for(Map.Entry<String,List<String>> h:r.headers().entrySet()){
        if(h.getKey().equalsIgnoreCase("Accept-Encoding"))continue;
        c.setRequestProperty(h.getKey(),String.join("; ",h.getValue()));
      }
      byte[] send=r.dataToSend();
      if(send!=null){c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(send);}}
      int code=c.getResponseCode();
      if(code==429)throw new ReCaptchaException("reCaptcha requested",r.url());
      ByteArrayOutputStream o=new ByteArrayOutputStream();
      try(InputStream in=code>=400?c.getErrorStream():c.getInputStream()){
        if(in!=null){byte[] b=new byte[65536];for(int n;(n=in.read(b))>0;)o.write(b,0,n);}
      }
      Map<String,List<String>> head=new HashMap<>();
      for(Map.Entry<String,List<String>> h:c.getHeaderFields().entrySet())if(h.getKey()!=null)head.put(h.getKey(),h.getValue());
      return new Response(code,c.getResponseMessage(),head,new String(o.toByteArray(),StandardCharsets.UTF_8),c.getURL().toString());
    }
  }

  static boolean usable(Stream s){return s.isUrl()&&s.getDeliveryMethod()==DeliveryMethod.PROGRESSIVE_HTTP&&s.getFormat()!=null;}
  static long clen(String u){
    Matcher m=Pattern.compile("[?&]clen=(\\d+)").matcher(u);
    return m.find()?Long.parseLong(m.group(1)):-1;
  }
  static AudioStream best(List<AudioStream> all,String format){
    AudioStream best=null;int score=-1;
    for(AudioStream a:all){
      if(!usable(a)||!a.getFormat().getSuffix().equals(format))continue;
      boolean original=a.getAudioTrackType()==null||a.getAudioTrackType()==AudioTrackType.ORIGINAL;
      int s=a.getAverageBitrate()+(original?1000000:0);
      if(s>score){score=s;best=a;}
    }
    return best;
  }

  static synchronized void init(){if(!ready){NewPipe.init(new Http());ready=true;}}

  static List<Media.Item> load(String id,Media media)throws Exception{
    init();
    String page="https://www.youtube.com/watch?v="+id;
    StreamInfo info=StreamInfo.getInfo(ServiceList.YouTube,page);
    media.title=info.getName();
    double secs=info.getDuration();
    AudioStream m4a=best(info.getAudioStreams(),"m4a"),opus=best(info.getAudioStreams(),"webm");
    Map<String,VideoStream> pick=new LinkedHashMap<>();
    List<VideoStream> all=new ArrayList<>(info.getVideoOnlyStreams());
    all.addAll(info.getVideoStreams());
    for(VideoStream v:all){
      if(!usable(v))continue;
      String codec=v.getCodec()==null?"":v.getCodec();
      boolean webm=v.getFormat().getSuffix().equals("webm");
      if(webm?!codec.startsWith("vp9")&&!codec.startsWith("vp09"):!codec.startsWith("avc"))continue;
      if(codec.startsWith("vp9.2")||codec.startsWith("vp09.02"))continue;
      if(v.isVideoOnly()&&(webm?opus:m4a)==null)continue;
      String res=v.getResolution();
      VideoStream old=pick.get(res);
      if(old==null||!webm&&old.getFormat().getSuffix().equals("webm"))pick.put(res,v);
    }
    List<Media.Item> out=new ArrayList<>();
    for(VideoStream v:pick.values()){
      boolean webm=v.getFormat().getSuffix().equals("webm");
      Media.Item i=new Media.Item(v.getContent(),"",UA,clen(v.getContent()),false);
      i.w=v.getWidth();i.h=v.getHeight();i.secs=secs;i.tag=v.getResolution();i.ext=webm?"webm":"mp4";
      if(v.isVideoOnly()){
        String a=(webm?opus:m4a).getContent();
        i.audio=a;
        if(i.size>0&&clen(a)>0)i.size+=clen(a);
      }
      out.add(i);
    }
    if(m4a!=null){
      Media.Item i=new Media.Item(m4a.getContent(),"",UA,clen(m4a.getContent()),false);
      i.only=true;i.secs=secs;i.ext="m4a";i.name=m4a.getAverageBitrate()+" kbps";
      out.add(i);
    }
    if(out.isEmpty())throw new IOException("No downloadable streams");
    for(Media.Item i:out){i.poster="https://i.ytimg.com/vi/"+id+"/mqdefault.jpg";i.group=id;}
    return out;
  }
}
