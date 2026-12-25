package com.blazeftl.vidsnap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

class Subs{
  static final Pattern THUMB=Pattern.compile("#xywh|\\.(jpe?g|png|webp)\\b"),
    TIME=Pattern.compile("((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})\\s*-->\\s*((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})");
  static boolean looks(String u){return u.matches("(?i)[^?#]*\\.(vtt|webvtt|srt|ass|ssa|ttml|dfxp)([?#].*)?");}
  static boolean valid(String s){return (s.contains("-->")||s.contains("[Script Info]")||s.contains("<tt"))&&!THUMB.matcher(s).find();}

  static String[] load(String u,String ref,String ua)throws Exception{
    String s=Media.text(u,ref,ua);
    if(s.startsWith("#EXTM3U")){
      Hls.Plan p=Hls.plan(u,ref,ua);
      StringBuilder b=new StringBuilder();
      for(int i=0;i<p.segs.size();i++)b.append(new String(p.fetch(i),StandardCharsets.UTF_8)).append("\n\n");
      s=b.toString();
    }
    if(s.contains("[Script Info]"))return new String[]{"ass",s};
    if(!s.contains("-->")&&s.contains("<tt"))return new String[]{"ttml",s};
    String out=srt(s);
    if(out.isEmpty())throw new IOException("Empty subtitle");
    return new String[]{"srt",out};
  }
  static String srt(String s){
    StringBuilder out=new StringBuilder();
    Set<String> seen=new HashSet<>();
    for(String block:s.replace("\r","").replace("\uFEFF","").split("\n{2,}")){
      String[] l=block.split("\n");
      int i=0;
      while(i<l.length&&!l[i].contains("-->"))i++;
      if(i==l.length)continue;
      Matcher m=TIME.matcher(l[i]);
      if(!m.find())continue;
      StringBuilder text=new StringBuilder();
      for(int j=i+1;j<l.length;j++)text.append(l[j].replaceAll("<(?!/?[ibu]>)[^>]*>","")
        .replace("&lt;","<").replace("&gt;",">").replace("&nbsp;"," ").replace("&amp;","&")).append('\n');
      String cue=stamp(m.group(1))+" --> "+stamp(m.group(2))+"\n"+text;
      if(text.toString().trim().isEmpty()||!seen.add(cue))continue;
      out.append(seen.size()).append('\n').append(cue).append('\n');
    }
    return out.toString();
  }
  static String stamp(String t){
    String[] p=t.replace('.',',').split(":");
    int h=p.length==3?Integer.parseInt(p[0]):0;
    return String.format(Locale.US,"%02d:%02d:%s",h,Integer.parseInt(p[p.length-2]),p[p.length-1]);
  }
}
