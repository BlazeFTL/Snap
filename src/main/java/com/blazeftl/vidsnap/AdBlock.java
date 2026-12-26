package com.blazeftl.vidsnap;

import android.content.ContentResolver;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.*;

class AdBlock {
  static class Src{
    final String id;String name,url;boolean on=true;
    Src(String i,String n,String u){id=i;name=n;url=u;}
    Src copy(){Src s=new Src(id,name,url);s.on=on;return s;}
  }
  static final String U="https://ublockorigin.github.io/uAssetsCDN/",MIRROR="https://ublockorigin.pages.dev/",G="https://filters.adtidy.org/extension/ublock/filters/";
  static final String[][] LISTS={
    {"uBlock filters – Ads",U+"filters/filters.min.txt"},
    {"uBlock filters – Badware risks",U+"filters/badware.min.txt"},
    {"uBlock filters – Privacy",U+"filters/privacy.min.txt"},
    {"uBlock filters – Quick fixes",U+"filters/quick-fixes.min.txt"},
    {"uBlock filters – Unbreak",U+"filters/unbreak.min.txt"},
    {"uBlock filters – Experimental",U+"filters/experimental.min.txt"},
    {"EasyList",U+"thirdparties/easylist.txt"},
    {"AdGuard – Mobile Ads",G+"11.txt"},
    {"EasyPrivacy",U+"thirdparties/easyprivacy.txt"},
    {"Online Malicious URL Blocklist","https://malware-filter.gitlab.io/urlhaus-filter/urlhaus-filter-agh-online.txt"},
    {"Peter Lowe’s Ad and tracking server list","https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=1&mimetype=plaintext"},
    {"EasyList – Cookie Notices",U+"thirdparties/easylist-cookies.txt"},
    {"uBlock filters – Cookie Notices",U+"filters/annoyances-cookies.txt"},
    {"AdGuard – Cookie Notices",G+"18.txt"},
    {"EasyList – Social Widgets",U+"thirdparties/easylist-social.txt"},
    {"AdGuard – Social Widgets",G+"4.txt"},
    {"EasyList – Other Annoyances",U+"thirdparties/easylist-annoyances.txt"},
    {"EasyList – Chat Widgets",U+"thirdparties/easylist-chat.txt"},
    {"EasyList – AI Widgets",U+"thirdparties/easylist-ai.txt"},
    {"EasyList – Newsletter Notices",U+"thirdparties/easylist-newsletters.txt"},
    {"EasyList – Notifications",U+"thirdparties/easylist-notifications.txt"},
    {"AdGuard – Popup Overlays",G+"19.txt"},
    {"AdGuard – Mobile App Banners",G+"20.txt"},
    {"AdGuard – Other Annoyances",G+"21.txt"},
    {"AdGuard – Widgets",G+"22.txt"},
    {"uBlock filters – Annoyances",U+"filters/annoyances.min.txt"}
  };
  static final Pattern TOKEN=Pattern.compile("(?<=[^a-z0-9*])[a-z0-9]{3,}(?=[^a-z0-9*])"),WORD=Pattern.compile("[a-z0-9]{3,}"),
    DOMAIN=Pattern.compile("\\|\\|[A-Za-z0-9.-]+\\^(\\$.*)?"),SIMPLE=Pattern.compile("^[.#][\\w-]+"),SEP=Pattern.compile("#@?[$%?]*#"),
    HOSTS=Pattern.compile("(?:0\\.0\\.0\\.0|127\\.0\\.0\\.1|::1?)\\s+([^\\s#]+).*"),NAME=Pattern.compile("[a-z0-9_-]+(\\.[a-z0-9_-]+)+"),
    PROC=Pattern.compile(":(has-text|contains|matches-[a-z-]+|min-text-length|upward|nth-ancestor|xpath|remove|remove-attr|remove-class|min-text|others|watch-attr|if|if-not|-abp-[a-z-]+)\\(|\\[-ext-"),
    HIDE=Pattern.compile("(?:^|,)(elemhide|ehide|generichide|ghide)(?:,|$)"),
    OPTS=Pattern.compile("~?[a-z0-9_-]+(=[^,]*)?(,~?[a-z0-9_-]+(=[^,]*)?)*"),STYLE=Pattern.compile("([^{]+)\\{([^}]*)\\}\\s*");
  static final Set<String> TRUST=new HashSet<>(Arrays.asList("rpnt","replace-node-text","prevent-clipboard-write")),
    STOP=new HashSet<>(Arrays.asList("http","https","www","com")),
    SLD=new HashSet<>(Arrays.asList("co","com","net","org","gov","edu","ac","or","ne","mil","gob","go","sch","web","my","biz","gen","ind","res","firm","nom","in","tv","id","lg","asn"));
  static final int BLOCK=0,ALLOW=1,CSS=2,JS=3,UN=4,GEN=5,HIGH=6,EHIDE=7,GHIDE=8,REDIR=9,UNREDIR=10,TABLES=11,MAGIC=0x534e4733;
  static final int SCRIPT=1,IMAGE=2,STYLESHEET=4,XHR=8,FRAME=16,MEDIA=32,FONT=64,OTHER=128,PING=256,WS=512,OBJECT=1024,SUB=2047,DOC=2048,POPUP=4096;
  static final Map<String,Integer> TYPE=new HashMap<>();
  static{
    String[] names={"script","image","stylesheet css","xmlhttprequest xhr","subdocument frame","media","font","other","ping beacon","websocket","object"};
    for(int i=0;i<names.length;i++)for(String n:names[i].split(" "))TYPE.put(n,1<<i);
  }
  static final Rule[] NONE={};

  static class Rule{String host,pat,redirect;Pattern re;int types,party,prio;boolean typed,important,nav,mc,regex,plain,only;String[] domains,deny,to,method;}
  static class Req{String u,raw,uh,ph,method;int m;boolean third;long[] keys=new long[64];int n;
    void key(long h){if(n==keys.length)keys=Arrays.copyOf(keys,n*2);keys[n++]=h;}
  }

  static class Builder{
    final List<Map<Long,Object>> tables=new ArrayList<>();
    final Set<String> net=new HashSet<>(),bad=new HashSet<>();
    boolean trusted=true;
    Builder(){for(int i=0;i<TABLES;i++)tables.add(new HashMap<>());}

    @SuppressWarnings("unchecked") void put(int t,String k,String v){
      Map<Long,Object> m=tables.get(t);
      long h=hash(k);
      Object o=m.get(h);
      if(o==null)m.put(h,v);
      else if(o instanceof String){
        if(!o.equals(v)){List<String> l=new ArrayList<>(2);l.add((String)o);l.add(v);m.put(h,l);}
      }else((List<String>)o).add(v);
    }

    int add(String l){
      if(l.isEmpty()||l.charAt(0)=='!'||l.charAt(0)=='[')return 0;
      if(l.indexOf('#')>=0){
        Matcher s=SEP.matcher(l);
        boolean found=s.find();
        if(l.charAt(0)=='#'&&!(found&&s.start()==0))return 0;
        if(found){cosmetic(l.substring(0,s.start()),s.group(),l.substring(s.end()));return 1;}
      }
      if(l.contains("$$")||l.contains("$@$"))return 1;
      Matcher h=HOSTS.matcher(l);
      if(h.matches()){
        String d=h.group(1).toLowerCase(Locale.ROOT);
        if(d.indexOf('.')<0||d.startsWith("localhost")||d.equals("0.0.0.0"))return 0;
        l="||"+d+"^";
      }else if(NAME.matcher(l).matches())l="||"+l+"^";
      int o=l.lastIndexOf('$');
      if(o>=0&&l.indexOf("badfilter",o)>0){
        List<String> p=new ArrayList<>(Arrays.asList(l.substring(o+1).split(",")));
        if(p.remove("badfilter")){bad.add(p.isEmpty()?l.substring(0,o):l.substring(0,o+1)+String.join(",",p));return 1;}
      }
      net.add(l);
      return DOMAIN.matcher(l).matches()?2:1;
    }

    void cosmetic(String hosts,String sep,String sel){
      if(sep.indexOf('%')>=0)return;
      boolean un=sep.indexOf('@')>=0;
      if(sep.indexOf('$')>=0){
        Matcher c=STYLE.matcher(sel);
        if(!c.matches())return;
        sel=c.group(1).trim()+(c.group(2).matches(".*\\bremove\\s*:\\s*true.*")?":remove()":":style("+c.group(2).trim()+")");
      }
      boolean js=sel.startsWith("+js("),proc=!js&&PROC.matcher(sel).find();
      if(sel.isEmpty()||sel.startsWith("^")||!js&&!proc&&sel.indexOf('{')>=0&&!sel.contains(":style("))return;
      if(js&&!un&&!trusted){
        String name=sel.substring(4).split("[,)]",2)[0].trim().replaceFirst("\\.js$","");
        if(name.startsWith("trusted-")||TRUST.contains(name))return;
      }
      boolean positive=false;
      if(!hosts.isEmpty())for(String h:hosts.split(",")){
        h=h.trim();
        boolean not=h.startsWith("~");
        if(not)h=h.substring(1);else positive=true;
        put(un||not?UN:js?JS:CSS,h,sel);
      }
      if(positive)return;
      if(un){if(hosts.isEmpty())put(UN,"*",sel);return;}
      if(js){put(JS,"*",sel);return;}
      if(proc)return;
      Matcher m=SIMPLE.matcher(sel);
      if(m.find())put(GEN,m.group(),sel);
      else put(HIGH,"*",sel);
    }

    boolean hide(String x){
      int o=x.lastIndexOf('$');
      if(o<0)return false;
      String opt=x.substring(o+1);
      Matcher m=HIDE.matcher(opt);
      if(!m.find())return false;
      int t=m.group(1).startsWith("e")?EHIDE:GHIDE;
      if(x.startsWith("||"))put(t,x.substring(2).split("[\\^/:?*$]",2)[0],"");
      else for(String s:opt.split(","))
        if(s.startsWith("domain="))for(String d:s.substring(7).split("\\|"))if(!d.startsWith("~"))put(t,d,"");
      return true;
    }

    void emit(boolean allow,Rule r,String k,String x){
      if(r.redirect!=null){
        put(allow?UNREDIR:REDIR,k,x);
        if(allow||r.only)return;
      }
      put(allow?ALLOW:BLOCK,k,x);
    }

    void finish(){
      net.removeAll(bad);
      List<String> later=new ArrayList<>();
      Map<String,Integer> freq=new HashMap<>();
      for(String l:net){
        boolean allow=l.startsWith("@@");
        String x=allow?l.substring(2):l;
        if(allow&&hide(x))continue;
        if(x.startsWith("$"))x="*"+x;
        Rule r=parse(x);
        if(r==null)continue;
        if(r.host!=null){
          int o=options(x);
          emit(allow,r,r.host,r.pat!=null?x:o<0?"":x.substring(o));
          continue;
        }
        later.add(l);
        if(!r.regex&&r.pat!=null)for(Matcher m=TOKEN.matcher(r.pat.toLowerCase(Locale.ROOT));m.find();)freq.merge(m.group(),1,Integer::sum);
        for(String g:literals(r))for(int i=0;i+4<=g.length();i++)freq.merge("~"+g.substring(i,i+4),1,Integer::sum);
      }
      net.clear();
      for(String l:later){
        boolean allow=l.startsWith("@@");
        String x=allow?l.substring(2):l;
        if(x.startsWith("$"))x="*"+x;
        Rule r=parse(x);
        String key=null;
        int best=Integer.MAX_VALUE;
        if(!r.regex&&r.pat!=null)for(Matcher m=TOKEN.matcher(r.pat.toLowerCase(Locale.ROOT));m.find();){
          String g=m.group();
          int n=STOP.contains(g)?Integer.MAX_VALUE-1:freq.get(g);
          if(n<best){best=n;key=g;}
        }
        if(key==null){
          String gram=null;
          for(String g:literals(r))for(int i=0;i+4<=g.length();i++){
            String k="~"+g.substring(i,i+4);
            if(freq.get(k)<best){best=freq.get(k);gram=k;}
          }
          List<String> own=new ArrayList<>();
          if(r.domains!=null)for(String d:r.domains)if(!d.startsWith("~"))own.add("@"+d);
          if(!own.isEmpty()&&(own.size()<=16||gram==null)){for(String d:own)emit(allow,r,d,x);continue;}
          key=gram!=null?gram:"";
        }
        emit(allow,r,key,x);
      }
    }

    @SuppressWarnings("unchecked") void write(File out,long sig)throws IOException{
      File part=new File(out.getPath()+".blob"),tmp=new File(out.getPath()+".tmp");
      long[][] keys=new long[TABLES][];
      int[][] at=new int[TABLES][];
      try(DataOutputStream b=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(part)))){
        for(int t=0;t<TABLES;t++){
          Map<Long,Object> m=tables.get(t);
          long[] k=new long[m.size()];
          int i=0;
          for(long x:m.keySet())k[i++]=x;
          Arrays.sort(k);
          keys[t]=k;at[t]=new int[k.length];
          for(i=0;i<k.length;i++){
            Object o=m.get(k[i]);
            Collection<String> l=o instanceof String?Collections.singletonList((String)o):new TreeSet<>((List<String>)o);
            at[t][i]=b.size();
            b.writeInt(l.size());
            for(String s:l){
              byte[] x=s.getBytes(StandardCharsets.UTF_8);
              int n=Math.min(x.length,65535);
              b.writeShort(n);b.write(x,0,n);
            }
          }
          m.clear();
        }
      }
      try(DataOutputStream d=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
        d.writeInt(MAGIC);d.writeLong(sig);
        for(long[] k:keys)d.writeInt(k.length);
        for(int t=0;t<TABLES;t++){
          for(long x:keys[t])d.writeLong(x);
          for(int x:at[t])d.writeInt(x);
        }
        Files.copy(part.toPath(),d);
      }
      part.delete();
      if(!tmp.renameTo(out))throw new IOException("rename");
    }
  }

  static class Db{
    final ByteBuffer b;
    final long sig;
    final int[] n=new int[TABLES],start=new int[TABLES];
    final int blob;
    final Map<Integer,Rule[]> cache=new ConcurrentHashMap<>();
    final Set<String> high=new LinkedHashSet<>(),styled=new LinkedHashSet<>();
    private String chunks;

    Db(ByteBuffer b){
      this.b=b;sig=b.getLong(4);
      int p=12+TABLES*4;
      for(int t=0;t<TABLES;t++){n[t]=b.getInt(12+t*4);start[t]=p;p+=n[t]*12;}
      blob=p;
    }
    int find(int t,String k){return find(t,hash(k));}
    int find(int t,long h){
      int lo=0,hi=n[t]-1;
      while(lo<=hi){
        int mid=lo+hi>>>1;
        long v=b.getLong(start[t]+mid*8);
        if(v<h)lo=mid+1;else if(v>h)hi=mid-1;else return b.getInt(start[t]+n[t]*8+mid*4);
      }
      return -1;
    }
    String[] read(int at){
      ByteBuffer d=b.duplicate();
      ((java.nio.Buffer)d).position(blob+at);
      String[] out=new String[d.getInt()];
      for(int i=0;i<out.length;i++){
        byte[] x=new byte[d.getShort()&0xffff];
        d.get(x);
        out[i]=new String(x,StandardCharsets.UTF_8);
      }
      return out;
    }
    Rule[] rules(int t,long h){
      int at=find(t,h);
      if(at<0)return NONE;
      Rule[] r=cache.get(at);
      if(r==null){
        List<Rule> l=new ArrayList<>();
        for(String s:read(at)){Rule x=parse(s);if(x!=null)l.add(x);}
        r=l.toArray(NONE);
        if(cache.size()>8000)cache.clear();
        cache.put(at,r);
      }
      return r;
    }
    void add(int t,String k,Set<String> out){
      int at=find(t,k);
      if(at>=0)Collections.addAll(out,read(at));
    }
    Set<String> gather(int t,List<String> keys){
      Set<String> out=new LinkedHashSet<>();
      for(String k:keys)add(t,k,out);
      return out;
    }
    boolean any(int t,List<String> keys){
      for(String k:keys)if(find(t,k)>=0)return true;
      return false;
    }
    synchronized String chunks(){
      if(chunks==null){
        for(String s:gather(HIGH,Collections.singletonList("*"))){if(s.contains(":style("))styled.add(s);else high.add(s);}
        chunks=chunk(high,Collections.emptySet()).toString();
      }
      return chunks;
    }
  }

  static JSONArray chunk(Set<String> all,Set<String> off){
    JSONArray out=new JSONArray(),c=new JSONArray();
    for(String s:all){
      if(off.contains(s))continue;
      c.put(s);
      if(c.length()==256){out.put(c);c=new JSONArray();}
    }
    if(c.length()>0)out.put(c);
    return out;
  }

  volatile Db db;
  volatile boolean enabled=true;
  volatile Map<String,int[]> stats=new HashMap<>();
  volatile String error;
  volatile int gen;
  private volatile int total;
  private volatile float compiling=-1;
  private final AtomicInteger jobs=new AtomicInteger(),got=new AtomicInteger();
  private final ExecutorService worker=Executors.newSingleThreadExecutor();
  final File dir;
  private final ContentResolver resolver;
  private List<Src> srcs;

  AdBlock(File d,ContentResolver r){
    dir=d;resolver=r;readSources();load();
    new File(d,"0.txt").delete();new File(d,"1.txt").delete();
    try{
      for(String l:Files.readAllLines(new File(d,"stats").toPath())){
        String[] p=l.split("\t");
        stats.put(p[0],new int[]{Integer.parseInt(p[1]),Integer.parseInt(p[2])});
      }
    }catch(IOException|RuntimeException e){}
  }

  static String id(String u){return Integer.toHexString(u.hashCode());}
  static List<Src> defaults(){
    List<Src> l=new ArrayList<>();
    for(String[] d:LISTS)l.add(new Src(id(d[1]),d[0],d[1]));
    return l;
  }
  private void readSources(){
    try{
      JSONArray a=new JSONArray(new String(Files.readAllBytes(new File(dir,"lists.json").toPath()),StandardCharsets.UTF_8));
      List<Src> l=new ArrayList<>();
      for(int i=0;i<a.length();i++){
        JSONObject o=a.getJSONObject(i);
        Src s=new Src(o.getString("i"),o.getString("n"),o.getString("u"));
        s.on=o.getBoolean("on");l.add(s);
      }
      srcs=l;
    }catch(IOException|JSONException e){srcs=defaults();}
  }
  private void writeSources(){
    try{
      JSONArray a=new JSONArray();
      for(Src s:srcs)a.put(new JSONObject().put("i",s.id).put("n",s.name).put("u",s.url).put("on",s.on));
      Files.write(new File(dir,"lists.json").toPath(),a.toString().getBytes(StandardCharsets.UTF_8));
    }catch(IOException|JSONException e){}
  }
  synchronized List<Src> sources(){
    List<Src> l=new ArrayList<>();
    for(Src s:srcs)l.add(s.copy());
    return l;
  }
  synchronized void put(Src s){
    int i=0;
    while(i<srcs.size()&&!srcs.get(i).id.equals(s.id))i++;
    if(i==srcs.size())srcs.add(s.copy());
    else{
      if(!srcs.get(i).url.equals(s.url))file(s).delete();
      srcs.set(i,s.copy());
    }
    writeSources();
  }
  synchronized void remove(String id){
    for(Iterator<Src> i=srcs.iterator();i.hasNext();){
      Src s=i.next();
      if(s.id.equals(id)){file(s).delete();i.remove();}
    }
    writeSources();
  }
  synchronized void reset(){
    List<Src> d=defaults();
    for(Src s:srcs)if(d.stream().noneMatch(x->x.id.equals(s.id)&&x.url.equals(s.url)))file(s).delete();
    srcs=d;
    new File(dir,"lists.json").delete();
  }
  File file(Src s){return new File(dir,"c"+s.id+".txt");}

  boolean busy(){return jobs.get()>0;}
  String status(){return compiling>=0?"Compiling filters…":total>0?"Downloading filter lists "+got.get()+"/"+total+"…":"Updating filters…";}
  float fraction(){return compiling>=0?.7f+.3f*compiling:total>0?.7f*got.get()/total:0;}
  int missing(){int n=0;for(Src s:sources())if(s.on&&!file(s).exists())n++;return n;}
  String summary(){
    long f=0,d=0;
    for(Src s:sources()){
      int[] n=s.on?stats.get(s.id):null;
      if(n!=null){f+=n[0];d+=n[1];}
    }
    int m=missing();
    return String.format("%,d filters  ·  %,d domains",f,d)+(m>0?"\n"+m+" lists missing. Tap to retry.":"")+(error!=null?"\n"+error:"");
  }

  void update(boolean force){update(force,null);}
  void update(String only){update(false,only);}
  private void update(boolean force,String only){
    jobs.incrementAndGet();
    worker.execute(()->{
      try{
        int failed=download(force,only);
        long sig=signature();
        Db d=db;
        if(d==null||d.sig!=sig)compile(sig);
        error=failed>0?failed+" list(s) failed to update":null;
      }catch(Throwable e){error="Update failed: "+e.getClass().getSimpleName();}
      finally{total=0;compiling=-1;jobs.decrementAndGet();gen++;}
    });
  }

  private int download(boolean force,String only)throws InterruptedException{
    List<Src> need=new ArrayList<>();
    long now=System.currentTimeMillis();
    for(Src s:sources()){
      boolean one=s.id.equals(only);
      if(!s.on&&!one)continue;
      File f=file(s);
      if(force||one||!f.exists()||s.url.startsWith("http")&&now-f.lastModified()>345600000L)need.add(s);
    }
    got.set(0);total=need.size();
    AtomicInteger failed=new AtomicInteger();
    ExecutorService pool=Executors.newFixedThreadPool(6);
    for(Src s:need)pool.execute(()->{
      File f=file(s),t=new File(f.getPath()+".tmp");
      boolean ok=false;
      if(s.url.startsWith("http")){
        for(String src:s.url.startsWith(U)?new String[]{s.url,MIRROR+s.url.substring(U.length())}:new String[]{s.url}){
          try(Writer w=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(t),StandardCharsets.UTF_8))){
            fetch(src,w,0);
          }catch(Exception e){continue;}
          ok=t.renameTo(f);
          break;
        }
      }else{
        try(InputStream in=resolver.openInputStream(Uri.parse(s.url))){
          Files.copy(in,t.toPath(),StandardCopyOption.REPLACE_EXISTING);
          ok=t.renameTo(f);
        }catch(Exception e){}
      }
      if(!ok)failed.incrementAndGet();
      t.delete();
      got.incrementAndGet();
    });
    pool.shutdown();
    pool.awaitTermination(10,TimeUnit.MINUTES);
    return failed.get();
  }

  static void fetch(String url,Writer w,int depth)throws IOException{
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
    c.setConnectTimeout(15000);c.setReadTimeout(30000);
    if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
    try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
      boolean first=true;
      for(String l;(l=r.readLine())!=null;first=false){
        if(first&&l.startsWith("<"))throw new IOException("Not a filter list");
        if(depth<3&&l.startsWith("!#include ")){
          String p=l.substring(10).trim();
          if(!p.contains(":")&&!p.contains(".."))fetch(new URL(new URL(url),p).toString(),w,depth+1);
          continue;
        }
        w.write(l);w.write('\n');
      }
    }
  }

  long signature(){
    StringBuilder s=new StringBuilder();
    for(Src x:sources()){if(!x.on)continue;File f=file(x);s.append(x.id).append(x.url).append(f.length()).append(f.lastModified());}
    return hash(s.toString());
  }

  void compile(long sig)throws IOException{
    compiling=0;
    Builder b=new Builder();
    Map<String,int[]> st=new HashMap<>();
    List<Src> u=sources();
    List<String> lines=new ArrayList<>();
    for(int i=0;i<u.size();i++){
      Src src=u.get(i);
      b.trusted=src.url.startsWith(U)||src.url.startsWith(MIRROR);
      if(!src.on){
        int[] o=stats.get(src.id);
        if(o!=null){st.put(src.id,o);lines.add(src.id+"\t"+o[0]+"\t"+o[1]);}
        continue;
      }
      File f=file(src);
      if(!f.exists())continue;
      int[] n=new int[2];
      try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
        ArrayDeque<Boolean> stack=new ArrayDeque<>();
        for(String l;(l=r.readLine())!=null;){
          l=l.trim();
          if(l.startsWith("!#if "))stack.push(env(l.substring(5)));
          else if(l.equals("!#else")){if(!stack.isEmpty())stack.push(!stack.pop());}
          else if(l.equals("!#endif"))stack.poll();
          else if(!stack.contains(false)){
            int k=b.add(l);
            if(k>0)n[0]++;
            if(k==2)n[1]++;
          }
        }
      }
      st.put(src.id,n);
      lines.add(src.id+"\t"+n[0]+"\t"+n[1]);
      compiling=.7f*(i+1)/u.size();
    }
    b.finish();
    compiling=.85f;
    b.write(new File(dir,"db"),sig);
    Files.write(new File(dir,"stats").toPath(),lines);
    stats=st;
    load();
  }

  private void load(){
    try(FileChannel c=FileChannel.open(new File(dir,"db").toPath(),StandardOpenOption.READ)){
      ByteBuffer m=c.map(FileChannel.MapMode.READ_ONLY,0,c.size());
      if(m.getInt(0)==MAGIC)db=new Db(m);
    }catch(IOException|RuntimeException e){}
  }

  static long hash(String s){
    long h=0xcbf29ce484222325L;
    for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x100000001b3L;
    return h;
  }

  static int options(String l){
    int o=l.lastIndexOf('$');
    if(o<0||!l.startsWith("/"))return o;
    int i=l.lastIndexOf("/$");
    if(i>0&&OPTS.matcher(l.substring(i+2)).matches())return i+1;
    return l.endsWith("/")?-1:o;
  }

  static Rule parse(String l){
    Rule r=new Rule();
    int pos=0,neg=0,o=options(l);
    if(o>=0){
      for(String s:l.substring(o+1).split(",")){
        int q=s.indexOf('=');
        String k=q<0?s:s.substring(0,q),v=q<0?"":s.substring(q+1);
        boolean not=k.startsWith("~");
        Integer t=TYPE.get(not?k.substring(1):k);
        if(t!=null){if(not)neg|=t;else pos|=t;continue;}
        switch(k){
          case "third-party":case "3p":case "~first-party":case "~1p":r.party=3;break;
          case "first-party":case "1p":case "~third-party":case "~3p":r.party=1;break;
          case "strict1p":case "strict-first-party":r.party=2;break;
          case "strict3p":case "strict-third-party":r.party=4;break;
          case "popup":case "popunder":pos|=POPUP;break;
          case "document":case "doc":pos|=DOC;break;
          case "all":pos|=SUB|DOC|POPUP;break;
          case "important":r.important=true;break;
          case "domain":case "from":r.domains=v.split("\\|");break;
          case "to":r.to=v.split("\\|");break;
          case "denyallow":r.deny=v.split("\\|");break;
          case "method":r.method=v.split("\\|");break;
          case "match-case":r.mc=true;break;
          case "redirect":case "redirect-rule":{
            int c=v.lastIndexOf(':');
            if(c>0&&v.substring(c+1).matches("-?\\d{1,6}")){r.prio=Integer.parseInt(v.substring(c+1));v=v.substring(0,c);}
            r.redirect=v;r.only=k.length()>8;break;
          }
          case "empty":r.redirect="noop.txt";break;
          case "mp4":r.redirect="noop-1s.mp4";pos|=MEDIA;break;
          case "reason":break;
          default:if(!k.matches("_+"))return null;
        }
      }
      l=l.substring(0,o);
    }
    r.typed=(pos|neg)!=0;
    r.types=(pos!=0?pos:SUB)&~neg;
    r.nav=!r.typed&&r.party==0&&r.domains==null&&r.deny==null&&r.to==null&&r.method==null;
    if(l.length()>2&&l.startsWith("/")&&l.endsWith("/")){r.regex=true;r.pat=l.substring(1,l.length()-1);return r;}
    String s=r.mc?l:l.toLowerCase(Locale.ROOT);
    if(s.startsWith("||")){
      int e=2;
      while(e<s.length()&&(Character.isLetterOrDigit(s.charAt(e))||s.charAt(e)=='.'||s.charAt(e)=='-'))e++;
      String h=s.substring(2,e).toLowerCase(Locale.ROOT);
      if(h.indexOf('.')>0&&!h.endsWith(".")&&(e==s.length()||"^/:?".indexOf(s.charAt(e))>=0)){
        r.host=h;
        if(e<s.length()&&!s.substring(e).equals("^"))r.pat=s;
        return r;
      }
    }
    while(s.startsWith("*"))s=s.substring(1);
    while(s.endsWith("*"))s=s.substring(0,s.length()-1);
    if(!s.isEmpty()){r.pat=s;r.plain=s.indexOf('*')<0&&s.indexOf('^')<0&&s.indexOf('|')<0;}
    return r;
  }

  static List<String> literals(Rule r){
    List<String> out=new ArrayList<>();
    String p=r.pat;
    if(p==null)return out;
    if(!r.regex){for(String s:p.toLowerCase(Locale.ROOT).split("[*^|]+"))if(s.length()>=4)out.add(s);return out;}
    StringBuilder b=new StringBuilder();
    int depth=0;
    for(int i=0;i<p.length();i++){
      char c=p.charAt(i);
      int lit=-1;
      if(c=='\\'&&i+1<p.length()){char x=p.charAt(++i);if(!Character.isLetterOrDigit(x))lit=x;}
      else if(c=='['){while(++i<p.length()&&p.charAt(i)!=']')if(p.charAt(i)=='\\')i++;}
      else if(c=='(')depth++;
      else if(c==')')depth--;
      else if(c=='|'){if(depth==0){out.clear();return out;}}
      else if(c=='?'||c=='*'||c=='{'){
        if(b.length()>0)b.setLength(b.length()-1);
        if(c=='{')while(i<p.length()-1&&p.charAt(i)!='}')i++;
      }else if("+.^$".indexOf(c)<0)lit=c;
      if(lit>=0&&depth==0)b.append(Character.toLowerCase((char)lit));
      else{if(b.length()>=4)out.add(b.toString());b.setLength(0);}
    }
    if(b.length()>=4)out.add(b.toString());
    return out;
  }

  static String regex(String s){
    String a="",z="";
    if(s.startsWith("||")){a="^[a-z-]+://([^/?#]*\\.)?";s=s.substring(2);}
    else if(s.startsWith("|")){a="^";s=s.substring(1);}
    if(s.endsWith("|")){z="$";s=s.substring(0,s.length()-1);}
    StringBuilder b=new StringBuilder(a);
    for(char c:s.toCharArray()){
      if(c=='*')b.append(".*");
      else if(c=='^')b.append("([^a-zA-Z0-9_.%-]|$)");
      else if(Character.isLetterOrDigit(c))b.append(c);
      else b.append('\\').append(c);
    }
    return b+z;
  }

  static String host(String u){String h=Uri.parse(u).getHost();return h==null?"":h.toLowerCase();}
  static int suffix(String[] p){int n=p.length;return n>2&&p[n-1].length()==2&&SLD.contains(p[n-2])?2:1;}
  static final Pattern IP=Pattern.compile("[\\d.]+");
  static String site(String u){return base(host(u));}
  static String base(String h){
    String[] p=h.split("\\.");int n=p.length;
    if(n<3||IP.matcher(h).matches())return h;
    return String.join(".",Arrays.copyOfRange(p,n-suffix(p)-1,n));
  }
  static boolean under(String h,String d){return h.equals(d)||h.endsWith("."+d);}
  static boolean on(String[] ds,String h){
    boolean any=false,yes=false;
    List<String> k=null;
    for(String d:ds){
      boolean not=d.startsWith("~");
      if(not)d=d.substring(1);
      boolean m;
      if(d.endsWith(".*")){if(k==null)k=keys(h);m=k.contains(d);}
      else m=under(h,d);
      if(not){if(m)return false;}else{any=true;yes|=m;}
    }
    return !any||yes;
  }

  static boolean method(String[] ms,String m){
    boolean any=false;
    for(String x:ms){
      if(x.startsWith("~")){if(x.substring(1).equalsIgnoreCase(m))return false;}
      else{if(x.equalsIgnoreCase(m))return true;any=true;}
    }
    return !any;
  }

  static boolean match(Rule r,Req q,boolean allow){
    if((q.m&DOC)!=0){
      if(r.typed?(r.types&q.m)==0:!allow&&!(r.pat==null&&r.nav))return false;
    }else if((r.types&q.m)==0)return false;
    if(r.party!=0){
      boolean same=q.uh.equals(q.ph);
      if(r.party==1&&q.third||r.party==3&&!q.third||r.party==2&&!same||r.party==4&&same)return false;
    }
    if(r.domains!=null&&!on(r.domains,q.ph))return false;
    if(r.to!=null&&!on(r.to,q.uh))return false;
    if(r.method!=null&&!method(r.method,q.method))return false;
    if(r.deny!=null)for(String x:r.deny)if(under(q.uh,x))return false;
    if(r.pat==null)return true;
    String u=r.mc?q.raw:q.u;
    if(r.plain)return u.contains(r.pat);
    if(r.re==null)try{r.re=Pattern.compile(r.regex?r.pat:regex(r.pat),r.mc?0:Pattern.CASE_INSENSITIVE);}
    catch(Exception e){r.re=Pattern.compile("(?!)");}
    return r.re.matcher(u).find();
  }

  private static int hit(Db d,int table,Req q,boolean allow){
    int out=0;
    for(int i=0;i<q.n;i++){
      for(Rule r:d.rules(table,q.keys[i])){
        if(out==1&&!r.important||!match(r,q,allow))continue;
        if(allow)return 1;
        if(r.important)return 2;
        out=1;
      }
    }
    return out;
  }

  static long hash(long h,String s,int a,int b){
    for(int i=a;i<b;i++)h=(h^s.charAt(i))*0x100000001b3L;
    return h;
  }

  String check(String url,String page,int type,String method){
    Db d=db;
    if(!enabled||d==null)return null;
    Req q=new Req();
    q.raw=url;q.u=url.toLowerCase(Locale.ROOT);q.uh=host(q.u);q.ph=host(page);q.m=type;q.method=method;
    q.third=!base(q.uh).equals(base(q.ph));
    for(String x=q.uh;x.indexOf('.')>0;x=x.substring(x.indexOf('.')+1))q.key(hash(x));
    Matcher w=WORD.matcher(q.u);
    while(w.find())q.key(hash(0xcbf29ce484222325L,q.u,w.start(),w.end()));
    long gram=hash("~");
    for(int i=0,end=Math.min(q.u.length(),2048)-4;i<=end;i++)q.key(hash(gram,q.u,i,i+4));
    q.key(hash(""));
    for(String x:keys(q.ph))if(!x.equals("*"))q.key(hash("@"+x));
    int b=hit(d,BLOCK,q,false);
    if(b==0||b==1&&hit(d,ALLOW,q,true)!=0)return null;
    if((type&DOC)!=0)return "";
    Rule best=null;
    for(int i=0;i<q.n;i++)for(Rule r:d.rules(REDIR,q.keys[i]))if((best==null||r.prio>best.prio)&&match(r,q,false))best=r;
    if(best==null)return "";
    for(int i=0;i<q.n;i++)for(Rule r:d.rules(UNREDIR,q.keys[i]))
      if((r.redirect.isEmpty()||r.redirect.equals(best.redirect))&&match(r,q,true))return "";
    return best.redirect;
  }

  boolean blocks(String u,String page){return check(u,page,DOC|POPUP,"get")!=null;}
  boolean blocked(String u,String page,String tag){
    int t=tag.equals("IMG")?IMAGE:tag.equals("IFRAME")?FRAME:tag.equals("WS")?WS:OBJECT|MEDIA;
    return check(u,page,t,"get")!=null;
  }

  static int type(String u,Map<String,String> h){
    String a=h.get("Accept");
    if(a==null)a="";
    if(a.startsWith("text/html")||"iframe".equals(h.get("Sec-Fetch-Dest")))return FRAME;
    if(a.startsWith("text/css"))return STYLESHEET;
    if(a.startsWith("image/"))return IMAGE;
    if(a.startsWith("video/")||a.startsWith("audio/"))return MEDIA;
    int e=u.indexOf('?');
    String p=e<0?u:u.substring(0,e);
    p=p.substring(p.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
    int dot=p.lastIndexOf('.');
    switch(dot<0?"":p.substring(dot+1)){
      case "js":case "mjs":return SCRIPT;
      case "css":return STYLESHEET;
      case "png":case "jpg":case "jpeg":case "gif":case "webp":case "svg":case "avif":case "ico":return IMAGE|XHR|PING;
      case "woff":case "woff2":case "ttf":case "otf":return FONT;
      case "mp4":case "webm":case "m3u8":case "mpd":case "ts":case "m4s":case "mp3":return MEDIA|XHR;
      case "json":return XHR;
      default:return SCRIPT|XHR|OTHER|PING|MEDIA|FONT|OBJECT|WS;
    }
  }

  static boolean env(String e){
    for(String or:e.split("\\|\\|")){
      boolean all=true;
      for(String t:or.split("&&")){
        t=t.replaceAll("[()\\s]","");
        boolean not=t.startsWith("!");
        if(not)t=t.substring(1);
        all&=(t.equals("env_chromium")||t.equals("env_mobile")||t.equals("cap_user_stylesheet")||t.equals("ext_ublock"))!=not;
      }
      if(all)return true;
    }
    return false;
  }
  static List<String> keys(String h){
    String[] p=h.split("\\.");
    int n=p.length,t=suffix(p);
    String ps=String.join(".",Arrays.copyOfRange(p,Math.max(0,n-t),n));
    List<String> k=new ArrayList<>();
    k.add("*");
    for(String x=h;x.length()>ps.length();x=x.substring(x.indexOf('.')+1)){
      k.add(x);k.add(x.substring(0,x.length()-ps.length())+"*");
      if(x.indexOf('.')<0)break;
    }
    return k;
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

  private static final String ALIASES="1x1-transparent.gif=1x1.gif;2x2-transparent.png=2x2.png;3x2-transparent.png=3x2.png;32x32-transparent.png=32x32.png;amazon-adsystem.com/aax2/amzn_ads.js=amazon_ads.js;ampproject.org/v0.js=ampproject_v0.js;static.chartbeat.com/chartbeat.js=chartbeat.js;doubleclick.net/instream/ad_status.js=doubleclick_instream_ad_status.js;google-analytics.com/analytics.js=google-analytics_analytics.js;googletagmanager_gtm.js=google-analytics_analytics.js;googletagmanager.com/gtm.js=google-analytics_analytics.js;google-analytics.com/cx/api.js=google-analytics_cx_api.js;google-analytics.com/ga.js=google-analytics_ga.js;google-analytics.com/inpage_linkid.js=google-analytics_inpage_linkid.js;google-ima3=google-ima.js;google-ima3-dai=google-ima-dai.js;googlesyndication.com/adsbygoogle.js=googlesyndication_adsbygoogle.js;googlesyndication-adsbygoogle=googlesyndication_adsbygoogle.js;googletagservices.com/gpt.js=googletagservices_gpt.js;googletagservices-gpt=googletagservices_gpt.js;silent-noeval.js=noeval-silent.js;fuckadblock.js-3.2.0=nofab.js;noopmp3-0.1s=noop-0.1s.mp3;abp-resource:blank-mp3=noop-0.1s.mp3;noopmp4-1s=noop-1s.mp4;abp-resource:blank-mp4=noop-1s.mp4;noopframe=noop.html;noopjs=noop.js;abp-resource:blank-js=noop.js;noopjson=noop.json;nooptext=noop.txt;noopvast-2.0=noop-vast2.xml;noopvast-3.0=noop-vast3.xml;noopvast-4.0=noop-vast4.xml;noop-vmap1.0.xml=noop-vmap1.xml;noopvmap-1.0=noop-vmap1.xml;widgets.outbrain.com/outbrain.js=outbrain-widget.js;popads.net.js=popads.js;prevent-popads-net.js=popads.js;scorecardresearch.com/beacon.js=scorecardresearch_beacon.js";
  static String resource(String n){
    for(String x:ALIASES.split(";")){
      int i=x.indexOf('=');
      if(x.substring(0,i).equals(n))return x.substring(i+1);
    }
    return n;
  }
  static String mime(String f){
    String x=f.substring(f.lastIndexOf('.')+1);
    switch(x){
      case "js":return "application/javascript";
      case "json":return "application/json";
      case "css":return "text/css";
      case "html":return "text/html";
      case "xml":return "text/xml";
      case "gif":return "image/gif";
      case "png":return "image/png";
      case "mp3":return "audio/mpeg";
      case "mp4":return "video/mp4";
      default:return "text/plain";
    }
  }

  private static final String EMPTY="{\"s\":[],\"c\":[],\"p\":[],\"h\":[],\"g\":false}";
  String page(String h,String up){
    Db d=db;
    if(!enabled||d==null)return EMPTY;
    List<String> k=keys(h),frames=new ArrayList<>();
    frames.add(h);
    try{JSONArray a=new JSONArray(up);for(int i=0;i<a.length();i++)frames.add(a.getString(i));}catch(JSONException e){}
    for(String f:frames)for(String x:keys(f))if(!x.equals("*"))k.add(x+">>");
    Set<String> off=d.gather(UN,k),css=d.gather(CSS,k),js=d.gather(JS,k);
    boolean ehide=d.any(EHIDE,k),generic=!ehide&&!d.any(GHIDE,k);
    String high="[]";
    if(generic){
      high=d.chunks();
      if(!Collections.disjoint(d.high,off))high=chunk(d.high,off).toString();
      css.addAll(d.styled);
    }
    if(ehide)css.clear();
    css.removeAll(off);js.removeAll(off);
    if(off.contains("+js()"))js.clear();
    JSONArray calls=new JSONArray(),plain=new JSONArray(),proc=new JSONArray();
    for(String x:js)if(x.endsWith(")"))calls.put(new JSONArray(args(x.substring(4,x.length()-1))));
    for(String x:css)(PROC.matcher(x).find()?proc:plain).put(x);
    return "{\"s\":"+calls+",\"c\":"+plain+",\"p\":"+proc+",\"h\":"+high+",\"g\":"+generic+"}";
  }
  String generic(String h,String tokens){
    Db d=db;
    if(!enabled||d==null)return "[]";
    try{
      JSONArray t=new JSONArray(tokens);
      Set<String> out=new LinkedHashSet<>();
      for(int i=0;i<t.length();i++)d.add(GEN,t.getString(i),out);
      out.removeAll(d.gather(UN,keys(h)));
      return new JSONArray(out).toString();
    }catch(JSONException e){return "[]";}
  }
}
