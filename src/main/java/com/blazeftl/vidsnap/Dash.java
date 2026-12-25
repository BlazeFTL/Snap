package com.blazeftl.vidsnap;

import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

class Dash{
  static class Rep{int w,h;long bw;boolean audio,webm;String url;Hls.Plan plan;}
  static class Mpd{double secs;final List<Rep> reps=new ArrayList<>();}

  static List<Element> kids(Element e,String tag){
    List<Element> out=new ArrayList<>();
    for(Node n=e.getFirstChild();n!=null;n=n.getNextSibling())
      if(n instanceof Element&&((Element)n).getTagName().equals(tag))out.add((Element)n);
    return out;
  }
  static Element kid(Element e,String tag){List<Element> l=kids(e,tag);return l.isEmpty()?null:l.get(0);}
  static String base(String base,Element e)throws IOException{
    Element b=kid(e,"BaseURL");
    return b==null?base:Media.abs(base,b.getTextContent());
  }
  static String attr(String n,Element... e){
    for(Element x:e)if(x!=null&&x.hasAttribute(n))return x.getAttribute(n);
    return "";
  }
  static long num(String s,long def){return s.isEmpty()?def:Long.parseLong(s);}
  static String fill(String t,String id,long bw,long number,long time){
    Matcher m=Pattern.compile("\\$(RepresentationID|Number|Time|Bandwidth|)(%0\\d+d)?\\$").matcher(t);
    StringBuffer out=new StringBuffer();
    while(m.find()){
      String k=m.group(1),f=m.group(2)==null?"%d":m.group(2);
      String v=k.isEmpty()?"$":k.equals("RepresentationID")?id:String.format(Locale.US,f,k.equals("Number")?number:k.equals("Time")?time:bw);
      m.appendReplacement(out,Matcher.quoteReplacement(v));
    }
    m.appendTail(out);return out.toString();
  }
  static void add(Hls.Plan p,String url,String range){
    Hls.Seg s=new Hls.Seg();s.url=url;
    if(!range.isEmpty()){String[] r=range.split("-");s.off=Long.parseLong(r[0]);s.len=Long.parseLong(r[1])-s.off+1;}
    p.segs.add(s);
  }

  static Mpd parse(String url,String ref,String ua)throws Exception{
    String text=Media.text(url,ref,ua);
    Element root=DocumentBuilderFactory.newInstance().newDocumentBuilder()
      .parse(new ByteArrayInputStream(text.getBytes("UTF-8"))).getDocumentElement();
    Mpd mpd=new Mpd();
    if(root.getAttribute("type").equals("dynamic"))return mpd;
    Element period=kid(root,"Period");
    if(period==null)return mpd;
    String d=attr("duration",period);
    if(d.isEmpty())d=root.getAttribute("mediaPresentationDuration");
    if(!d.isEmpty())mpd.secs=Duration.parse(d).toMillis()/1000.0;
    String top=base(base(url,root),period);
    for(Element set:kids(period,"AdaptationSet")){
      if(kid(set,"ContentProtection")!=null)continue;
      String setBase=base(top,set);
      for(Element r:kids(set,"Representation")){
        if(kid(r,"ContentProtection")!=null)continue;
        String mime=attr("mimeType",r,set),type=mime+attr("contentType",set);
        if(!type.contains("video")&&!type.contains("audio"))continue;
        Rep x=new Rep();
        x.audio=type.contains("audio");x.webm=mime.contains("webm");
        x.w=(int)num(attr("width",r,set),0);x.h=(int)num(attr("height",r,set),0);
        x.bw=num(attr("bandwidth",r),0);
        String id=attr("id",r),rb=base(setBase,r);
        Element t=kid(r,"SegmentTemplate"),ts=kid(set,"SegmentTemplate"),list=kid(r,"SegmentList");
        if(list==null)list=kid(set,"SegmentList");
        Hls.Plan p=new Hls.Plan();p.mp4=true;p.ref=ref;p.ua=ua;
        if(t!=null||ts!=null){
          String init=attr("initialization",t,ts),media=attr("media",t,ts);
          if(!init.isEmpty())add(p,Media.abs(rb,fill(init,id,x.bw,0,0)),"");
          long number=num(attr("startNumber",t,ts),1),scale=num(attr("timescale",t,ts),1),time=0;
          Element line=t==null?null:kid(t,"SegmentTimeline");
          if(line==null&&ts!=null)line=kid(ts,"SegmentTimeline");
          if(line!=null){
            for(Element s:kids(line,"S")){
              time=num(s.getAttribute("t"),time);
              long len=num(s.getAttribute("d"),0),rep=num(s.getAttribute("r"),0);
              if(rep<0&&len>0)rep=(long)Math.ceil((mpd.secs*scale-time)/len)-1;
              for(long k=0;k<=rep;k++){add(p,Media.abs(rb,fill(media,id,x.bw,number++,time)),"");time+=len;}
            }
          }else{
            long len=num(attr("duration",t,ts),0);
            if(len==0)continue;
            long count=(long)Math.ceil(mpd.secs*scale/len);
            for(long k=0;k<count;k++)add(p,Media.abs(rb,fill(media,id,x.bw,number+k,k*len)),"");
          }
        }else if(list!=null){
          Element init=kid(list,"Initialization");
          if(init!=null)add(p,Media.abs(rb,attr("sourceURL",init)),attr("range",init));
          for(Element s:kids(list,"SegmentURL"))add(p,Media.abs(rb,attr("media",s)),attr("mediaRange",s));
        }else{
          if(rb.equals(url))continue;
          x.url=rb;
        }
        if(x.url==null){if(p.segs.isEmpty())continue;x.plan=p;}
        mpd.reps.add(x);
      }
    }
    return mpd;
  }

  static Hls.Plan plan(String url,String ref,String ua)throws IOException{
    int at=url.lastIndexOf("#dash=");
    try{return parse(url.substring(0,at),ref,ua).reps.get(Integer.parseInt(url.substring(at+6))).plan;}
    catch(IOException e){throw e;}
    catch(Exception e){throw new IOException("Bad MPD: "+e.getMessage());}
  }
}
