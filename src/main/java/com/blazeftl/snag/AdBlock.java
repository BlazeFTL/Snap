package com.blazeftl.snag;

import android.net.Uri;
import org.json.JSONArray;
import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

class AdBlock {
  static final String[] LISTS={"https://ublockorigin.github.io/uAssets/filters/filters.min.txt","https://easylist.to/easylist/easylist.txt"};
  static final Pattern TOKEN=Pattern.compile("(?<=[^a-z0-9*])[a-z0-9]{3,}(?=[^a-z0-9*])"),WORD=Pattern.compile("[a-z0-9]{3,}");
  static class Rule{String pat;Pattern re;int party;boolean popup;String[] domains;}
  static class Db{
    final Map<String,List<Rule>> block=new HashMap<>(),allow=new HashMap<>();
    final Map<String,List<String>> css=new HashMap<>();
    final Set<String> uncss=new HashSet<>();
  }
  volatile Db db=new Db();
  final File dir;
  AdBlock(File d){dir=d;}

  void update(boolean force){new Thread(()->{synchronized(this){
    parse();
    boolean got=false;
    for(int i=0;i<LISTS.length;i++){
      File f=new File(dir,i+".txt"),t=new File(dir,i+".tmp");
      if(!force&&f.exists()&&System.currentTimeMillis()-f.lastModified()<345600000L)continue;
      try(InputStream in=new URL(LISTS[i]).openStream()){
        Files.copy(in,t.toPath(),StandardCopyOption.REPLACE_EXISTING);
        if(t.renameTo(f))got=true;
      }catch(IOException e){}
    }
    if(got)parse();
  }}).start();}

  void parse(){
    Db d=new Db();
    for(int i=0;i<LISTS.length;i++)
      try(BufferedReader r=new BufferedReader(new FileReader(new File(dir,i+".txt")))){
        for(String l;(l=r.readLine())!=null;)add(d,l.trim());
      }catch(IOException e){}
    db=d;
  }

  static void add(Db d,String l){
    if(l.isEmpty()||l.startsWith("!")||l.startsWith("[")||l.startsWith("# ")||l.contains("#?#")||l.contains("#$#"))return;
    int x=l.indexOf("#@#");
    boolean un=x>=0;
    if(!un)x=l.indexOf("##");
    if(x>=0){
      if(x==0)return;
      String sel=l.substring(x+(un?3:2));
      if(sel.startsWith("+js")||sel.startsWith("^")||sel.contains("{")||sel.matches(".*:(has-text|style|matches|upward|xpath|remove|min-text|others|watch-attr)[-(].*"))return;
      for(String h:l.substring(0,x).split(",")){
        if(h.startsWith("~"))continue;
        if(un)d.uncss.add(h+"#"+sel);
        else d.css.computeIfAbsent(h,k->new ArrayList<>()).add(sel);
      }
      return;
    }
    boolean allow=l.startsWith("@@");
    if(allow)l=l.substring(2);
    Rule r=new Rule();
    int o=l.lastIndexOf('$');
    if(o>=0){
      for(String s:l.substring(o+1).split(",")){
        if(s.equals("third-party")||s.equals("3p"))r.party=3;
        else if(s.equals("first-party")||s.equals("1p")||s.equals("~third-party")||s.equals("~3p"))r.party=1;
        else if(s.equals("popup"))r.popup=true;
        else if(s.startsWith("domain=")||s.startsWith("from="))r.domains=s.substring(s.indexOf('=')+1).split("\\|");
        else if(!s.matches("script|image|xmlhttprequest|xhr|subdocument|frame|stylesheet|css|media|object|other|ping|websocket|font|all|important|doc|document"))return;
      }
      l=l.substring(0,o);
    }
    if(l.length()>1&&l.startsWith("/")&&l.endsWith("/"))return;
    String s=l.toLowerCase(),key=null;
    if(s.startsWith("||")){
      int e=2;
      while(e<s.length()&&(Character.isLetterOrDigit(s.charAt(e))||s.charAt(e)=='.'||s.charAt(e)=='-'))e++;
      String h=s.substring(2,e);
      if(h.indexOf('.')>0&&!h.endsWith(".")&&(e==s.length()||"^/:?".indexOf(s.charAt(e))>=0)){
        key=h;
        if(e<s.length()&&!s.substring(e).equals("^"))r.pat=s;
      }
    }
    if(key==null){
      r.pat=s;
      key="";
      Matcher m=TOKEN.matcher(s);
      while(m.find())if(m.group().length()>key.length())key=m.group();
      if(key.isEmpty()&&!r.popup)return;
    }
    (allow?d.allow:d.block).computeIfAbsent(key,k->new ArrayList<>()).add(r);
  }

  static String regex(String s){
    String a="",z="";
    if(s.startsWith("||")){a="^[a-z-]+://([^/?#]*\\.)?";s=s.substring(2);}
    else if(s.startsWith("|")){a="^";s=s.substring(1);}
    if(s.endsWith("|")){z="$";s=s.substring(0,s.length()-1);}
    StringBuilder b=new StringBuilder(a);
    for(char c:s.toCharArray()){
      if(c=='*')b.append(".*");
      else if(c=='^')b.append("([^a-z0-9_.%-]|$)");
      else if(Character.isLetterOrDigit(c))b.append(c);
      else b.append('\\').append(c);
    }
    return b+z;
  }

  static String host(String u){String h=Uri.parse(u).getHost();return h==null?"":h.toLowerCase();}
  static String site(String u){
    String h=host(u);String[] p=h.split("\\.");int n=p.length;
    if(n<3)return h;
    int k=p[n-1].length()==2&&p[n-2].length()<=3?3:2;
    return String.join(".",Arrays.copyOfRange(p,n-k,n));
  }
  static boolean on(String[] ds,String h){
    boolean any=false,yes=false;
    for(String d:ds){
      boolean not=d.startsWith("~");
      if(not)d=d.substring(1);
      boolean m=h.equals(d)||h.endsWith("."+d);
      if(not){if(m)return false;}else{any=true;yes|=m;}
    }
    return !any||yes;
  }

  static boolean hit(Map<String,List<Rule>> m,String u,String page,boolean pop){
    String ph=host(page);
    boolean third=!site(u).equals(site(page));
    List<String> keys=new ArrayList<>();
    for(String x=host(u);x.indexOf('.')>0;x=x.substring(x.indexOf('.')+1))keys.add(x);
    Matcher w=WORD.matcher(u);
    while(w.find())keys.add(w.group());
    keys.add("");
    for(String k:keys){
      List<Rule> l=m.get(k);
      if(l==null)continue;
      for(Rule r:l){
        if(pop?!(r.popup||r.pat==null):r.popup)continue;
        if(r.party==3&&!third||r.party==1&&third||r.domains!=null&&!on(r.domains,ph))continue;
        if(r.pat!=null){
          if(r.re==null)try{r.re=Pattern.compile(regex(r.pat));}catch(Exception e){r.re=Pattern.compile("(?!)");}
          if(!r.re.matcher(u).find())continue;
        }
        return true;
      }
    }
    return false;
  }
  boolean blocks(String u,String page,boolean pop){Db d=db;u=u.toLowerCase();return hit(d.block,u,page,pop)&&!hit(d.allow,u,page,pop);}

  String css(String h){
    Db d=db;List<String> out=new ArrayList<>();
    for(String x=h;x.indexOf('.')>0;x=x.substring(x.indexOf('.')+1)){
      List<String> l=d.css.get(x);
      if(l!=null)for(String s:l)if(!d.uncss.contains(x+"#"+s))out.add(s);
    }
    return out.isEmpty()?"":new JSONArray(out).toString();
  }
}
