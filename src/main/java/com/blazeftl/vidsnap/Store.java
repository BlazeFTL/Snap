package com.blazeftl.vidsnap;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

class Store{
  static class Page{
    final String url;String title;
    Page(String u,String t){url=u;title=t;}
    String name(){return title.isEmpty()?url:title;}
  }
  final List<Page> list=new ArrayList<>();
  private final File file;private final int max;

  Store(File file,int max){
    this.file=file;this.max=max;
    try{
      JSONArray a=new JSONArray(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
      for(int i=0;i<a.length();i++){
        JSONObject o=a.getJSONObject(i);
        list.add(new Page(o.getString("u"),o.optString("t")));
      }
    }catch(IOException|JSONException e){}
  }
  private Page find(String url){
    for(Page p:list)if(p.url.equals(url))return p;
    return null;
  }
  boolean has(String url){return find(url)!=null;}
  void add(String url,String title){
    Page p=find(url);
    if(p!=null)list.remove(p);
    else p=new Page(url,"");
    if(title!=null&&!title.isEmpty())p.title=title;
    list.add(0,p);
    while(list.size()>max)list.remove(list.size()-1);
    save();
  }
  void title(String url,String title){
    Page p=find(url);
    if(p==null||title==null||title.isEmpty()||title.equals(p.title))return;
    p.title=title;save();
  }
  void remove(String url){Page p=find(url);if(p!=null){list.remove(p);save();}}
  void clear(){list.clear();save();}
  private void save(){
    try{
      JSONArray a=new JSONArray();
      for(Page p:list)a.put(new JSONObject().put("u",p.url).put("t",p.title));
      Files.write(file.toPath(),a.toString().getBytes(StandardCharsets.UTF_8));
    }catch(IOException|JSONException e){}
  }
}
