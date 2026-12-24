package com.blazeftl.snag;

import android.net.Uri;
import org.json.*;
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
    final Map<String,List<String>> css=new HashMap<>(),js=new HashMap<>(),un=new HashMap<>(),gen=new HashMap<>();
    final Set<String> high=new LinkedHashSet<>(),ehide=new HashSet<>(),ghide=new HashSet<>();
    final Map<String,int[]> stats=new HashMap<>();
  }
  volatile Db db=new Db();
  volatile boolean enabled=true;
  final File dir;
  AdBlock(File d){dir=d;}

  List<String> custom(){try{return Files.readAllLines(new File(dir,"lists").toPath());}catch(IOException e){return new ArrayList<>();}}
  void custom(List<String> l){try{Files.write(new File(dir,"lists").toPath(),l);}catch(IOException e){}}
  List<String> urls(){List<String> u=new ArrayList<>(Arrays.asList(LISTS));u.addAll(custom());return u;}
  File file(int i,String u){return new File(dir,(i<LISTS.length?""+i:"c"+Integer.toHexString(u.hashCode()))+".txt");}

  void update(boolean force,Runnable done){new Thread(()->{synchronized(this){
    parse();
    boolean got=false;
    List<String> u=urls();
    for(int i=0;i<u.size();i++){
      File f=file(i,u.get(i)),t=new File(f.getPath()+".tmp");
      if(!force&&f.exists()&&System.currentTimeMillis()-f.lastModified()<345600000L)continue;
      try(InputStream in=new URL(u.get(i)).openStream()){
        Files.copy(in,t.toPath(),StandardCopyOption.REPLACE_EXISTING);
        if(t.renameTo(f))got=true;
      }catch(IOException e){}
    }
    if(got)parse();
    if(done!=null)done.run();
  }}).start();}

  void parse(){
    Db d=new Db();
    List<String> u=urls();
    for(int i=0;i<u.size();i++)
      try(BufferedReader r=new BufferedReader(new FileReader(file(i,u.get(i))))){
        ArrayDeque<Boolean> st=new ArrayDeque<>();
        int[] n=new int[2];
        for(String l;(l=r.readLine())!=null;){
          l=l.trim();
          if(l.startsWith("!#if "))st.push(env(l.substring(5)));
          else if(l.equals("!#else")){if(!st.isEmpty())st.push(!st.pop());}
          else if(l.equals("!#endif"))st.poll();
          else if(!st.contains(false)){
            add(d,l);
            if(!l.isEmpty()&&!l.startsWith("!")&&!l.startsWith("[")&&!l.startsWith("# ")){n[0]++;if(DOMAIN.matcher(l).matches())n[1]++;}
          }
        }
        d.stats.put(u.get(i),n);
      }catch(IOException e){}
    db=d;
  }

  static final Pattern DOMAIN=Pattern.compile("\\|\\|[A-Za-z0-9.-]+\\^(\\$.*)?");
  static void add(Db d,String l){
    if(l.isEmpty()||l.startsWith("!")||l.startsWith("[")||l.startsWith("# ")||l.contains("#?#")||l.contains("#$#"))return;
    int x=l.indexOf("#@#");
    boolean un=x>=0;
    if(!un)x=l.indexOf("##");
    if(x>=0){
      String sel=l.substring(x+(un?3:2));
      boolean js=sel.startsWith("+js(");
      if(sel.startsWith("^")||!js&&(sel.contains("{")&&!sel.contains(":style(")||sel.matches(".*:(has-text|matches-[a-z-]+|upward|xpath|remove|min-text|others|watch-attr)\\(.*")))return;
      boolean positive=false;
      if(x>0)for(String h:l.substring(0,x).split(",")){
        boolean not=h.startsWith("~");
        if(not)h=h.substring(1);else positive=true;
        put(un||not?d.un:js?d.js:d.css,h,sel);
      }
      if(!positive){
        Matcher m=SIMPLE.matcher(sel);
        if(un){if(x==0)put(d.un,"*",sel);}
        else if(js)put(d.js,"*",sel);
        else if(m.find())put(d.gen,m.group(),sel);
        else d.high.add(sel);
      }
      return;
    }
    boolean allow=l.startsWith("@@");
    if(allow)l=l.substring(2);
    Rule r=new Rule();
    int hide=0;
    int o=l.lastIndexOf('$');
    if(o>=0){
      for(String s:l.substring(o+1).split(",")){
        if(s.equals("third-party")||s.equals("3p"))r.party=3;
        else if(s.equals("first-party")||s.equals("1p")||s.equals("~third-party")||s.equals("~3p"))r.party=1;
        else if(s.equals("popup"))r.popup=true;
        else if(s.startsWith("domain=")||s.startsWith("from="))r.domains=s.substring(s.indexOf('=')+1).split("\\|");
        else if(allow&&s.matches("elemhide|ehide|generichide|ghide"))hide=s.startsWith("e")?2:1;
        else if(!s.matches("script|image|xmlhttprequest|xhr|subdocument|frame|stylesheet|css|media|object|other|ping|websocket|font|all|important|doc|document"))return;
      }
      l=l.substring(0,o);
    }
    if(hide>0){
      if(l.startsWith("||"))(hide==2?d.ehide:d.ghide).add(l.substring(2).split("[\\^/:?*]")[0]);
      return;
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
  boolean blocks(String u,String page,boolean pop){if(!enabled)return false;Db d=db;u=u.toLowerCase();return hit(d.block,u,page,pop)&&!hit(d.allow,u,page,pop);}

  static final Pattern SIMPLE=Pattern.compile("^[.#][\\w-]+");
  static void put(Map<String,List<String>> m,String k,String v){m.computeIfAbsent(k,x->new ArrayList<>()).add(v);}
  static boolean env(String e){
    for(String or:e.split("\\|\\|")){
      boolean all=true;
      for(String t:or.split("&&")){
        t=t.replaceAll("[()\\s]","");
        boolean not=t.startsWith("!");
        if(not)t=t.substring(1);
        all&=(t.equals("env_chromium")||t.equals("env_mobile"))!=not;
      }
      if(all)return true;
    }
    return false;
  }
  static String name(String u){
    String s=site(u);
    if(s.isEmpty())return u.split(":")[0];
    return s.matches("[\\d.]+")?s:s.split("\\.")[0];
  }
  static List<String> keys(String h){
    String[] p=h.split("\\.");
    int n=p.length,t=n>2&&p[n-1].length()==2&&p[n-2].length()<=3?2:1;
    String ps=String.join(".",Arrays.copyOfRange(p,Math.max(0,n-t),n));
    List<String> k=new ArrayList<>();
    k.add("*");
    for(String x=h;x.length()>ps.length();x=x.substring(x.indexOf('.')+1)){
      k.add(x);k.add(x.substring(0,x.length()-ps.length())+"*");
      if(x.indexOf('.')<0)break;
    }
    return k;
  }
  static Set<String> gather(Map<String,List<String>> m,List<String> keys){
    Set<String> out=new LinkedHashSet<>();
    for(String k:keys){List<String> l=m.get(k);if(l!=null)out.addAll(l);}
    return out;
  }
  static List<String> args(String s){
    List<String> out=new ArrayList<>();
    int n=s.length(),i=0;
    while(i<=n){
      while(i<n&&s.charAt(i)==' ')i++;
      if(i<n&&"'\"`".indexOf(s.charAt(i))>=0){
        char q=s.charAt(i);
        int e=s.indexOf(q,i+1);
        while(e>0&&s.charAt(e-1)=='\\')e=s.indexOf(q,e+1);
        int c=e+1;
        while(e>0&&c<n&&s.charAt(c)==' ')c++;
        if(e>0&&(c>=n||s.charAt(c)==',')){
          out.add(s.substring(i+1,e).replace("\\"+q,""+q));i=c+1;continue;
        }
      }
      StringBuilder b=new StringBuilder();
      while(i<n&&s.charAt(i)!=','){
        if(s.charAt(i)=='\\'&&i+1<n&&s.charAt(i+1)==',')i++;
        b.append(s.charAt(i++));
      }
      out.add(b.toString().trim());i++;
    }
    return out;
  }

  String page(String h){
    if(!enabled)return "{\"s\":[],\"c\":[],\"g\":false}";
    Db d=db;
    List<String> k=keys(h);
    Set<String> off=gather(d.un,k),css=gather(d.css,k),js=gather(d.js,k);
    boolean ehide=!Collections.disjoint(d.ehide,k),generic=!ehide&&Collections.disjoint(d.ghide,k);
    if(generic)css.addAll(d.high);
    if(ehide)css.clear();
    css.removeAll(off);js.removeAll(off);
    if(off.contains("+js()"))js.clear();
    JSONArray calls=new JSONArray();
    for(String x:js)if(x.endsWith(")"))calls.put(new JSONArray(args(x.substring(4,x.length()-1))));
    try{return new JSONObject().put("s",calls).put("c",new JSONArray(css)).put("g",generic).toString();}
    catch(JSONException e){return "{\"s\":[],\"c\":[]}";}
  }
  String generic(String h,String tokens){
    if(!enabled)return "[]";
    Db d=db;
    try{
      JSONArray t=new JSONArray(tokens);
      List<String> k=new ArrayList<>();
      for(int i=0;i<t.length();i++)k.add(t.getString(i));
      Set<String> out=gather(d.gen,k);
      out.removeAll(gather(d.un,keys(h)));
      return new JSONArray(out).toString();
    }catch(JSONException e){return "[]";}
  }
}
