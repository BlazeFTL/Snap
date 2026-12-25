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
    PROC=Pattern.compile(":(has-text|contains|matches-[a-z-]+|upward|nth-ancestor|xpath|remove|remove-attr|remove-class|min-text|others|watch-attr|if|if-not|-abp-[a-z-]+)\\(|\\[-ext-"),
    HIDE=Pattern.compile("(?:^|,)(elemhide|ehide|generichide|ghide)(?:,|$)");
  static final Set<String> TYPES=new HashSet<>(Arrays.asList("script","image","xmlhttprequest","xhr","subdocument","frame","stylesheet","css","media","object","other","ping","websocket","font")),
    STOP=new HashSet<>(Arrays.asList("http","https","www","com")),
    SLD=new HashSet<>(Arrays.asList("co","com","net","org","gov","edu","ac","or","ne","mil","gob","go","sch","web","my","biz","gen","ind","res","firm","nom","in","tv","id","lg","asn"));
  static final int BLOCK=0,ALLOW=1,CSS=2,JS=3,UN=4,GEN=5,HIGH=6,EHIDE=7,GHIDE=8,TABLES=9,MAGIC=0x534e4732;
  static final Rule[] NONE={};

  static class Rule{String host,pat;Pattern re;int party;boolean popup,important,nav;String[] domains,deny;}

  static class Builder{
    final List<Map<Long,Object>> tables=new ArrayList<>();
    final Set<String> net=new HashSet<>(),bad=new HashSet<>();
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
      boolean un=sep.equals("#@#");
      if(!un&&!sep.equals("##"))return;
      boolean js=sel.startsWith("+js(");
      if(sel.isEmpty()||sel.startsWith("^")||!js&&(sel.indexOf('{')>=0&&!sel.contains(":style(")||PROC.matcher(sel).find()))return;
      boolean positive=false;
      if(!hosts.isEmpty())for(String h:hosts.split(",")){
        boolean not=h.startsWith("~");
        if(not)h=h.substring(1);else positive=true;
        put(un||not?UN:js?JS:CSS,h,sel);
      }
      if(positive)return;
      if(un){if(hosts.isEmpty())put(UN,"*",sel);return;}
      if(js){put(JS,"*",sel);return;}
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

    void finish(){
      net.removeAll(bad);
      List<String> later=new ArrayList<>();
      Map<String,Integer> freq=new HashMap<>();
      for(String l:net){
        boolean allow=l.startsWith("@@");
        String x=allow?l.substring(2):l;
        if(allow&&hide(x))continue;
        Rule r=parse(x.startsWith("$")?"*"+x:x);
        if(r==null)continue;
        if(r.host!=null){
          int o=x.lastIndexOf('$');
          put(allow?ALLOW:BLOCK,r.host,r.pat!=null?x:o<0?"":x.substring(o));
          continue;
        }
        later.add(l);
        for(Matcher m=TOKEN.matcher(r.pat);m.find();)freq.merge(m.group(),1,Integer::sum);
      }
      net.clear();
      for(String l:later){
        boolean allow=l.startsWith("@@");
        String x=allow?l.substring(2):l;
        if(x.startsWith("$"))x="*"+x;
        Rule r=parse(x);
        String key=null;
        int best=Integer.MAX_VALUE;
        for(Matcher m=TOKEN.matcher(r.pat);m.find();){
          String g=m.group();
          int n=STOP.contains(g)?Integer.MAX_VALUE-1:freq.get(g);
          if(n<best){best=n;key=g;}
        }
        int t=allow?ALLOW:BLOCK;
        if(key!=null){put(t,key,x);continue;}
        boolean any=false;
        if(r.domains!=null)for(String d:r.domains)if(!d.startsWith("~")){put(t,"@"+d,x);any=true;}
        if(!any&&r.popup)put(t,"",x);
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
    int find(int t,String k){
      long h=hash(k);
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
    Rule[] rules(int t,String k){
      int at=find(t,k);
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

  static Rule parse(String l){
    Rule r=new Rule();
    boolean typed=false,doc=false;
    int o=l.lastIndexOf('$');
    if(o>=0){
      for(String s:l.substring(o+1).split(",")){
        if(s.equals("third-party")||s.equals("3p")||s.equals("~first-party")||s.equals("~1p"))r.party=3;
        else if(s.equals("first-party")||s.equals("1p")||s.equals("~third-party")||s.equals("~3p"))r.party=1;
        else if(s.equals("popup"))r.popup=true;
        else if(s.equals("important"))r.important=true;
        else if(s.startsWith("domain=")||s.startsWith("from="))r.domains=s.substring(s.indexOf('=')+1).split("\\|");
        else if(s.startsWith("denyallow="))r.deny=s.substring(10).split("\\|");
        else if(s.equals("all")||s.equals("doc")||s.equals("document"))doc=true;
        else if(TYPES.contains(s))typed=true;
        else if(!s.equals("match-case")&&!s.equals("_"))return null;
      }
      l=l.substring(0,o);
    }
    r.nav=doc||!typed&&r.party==0&&r.domains==null&&r.deny==null;
    if(l.length()>1&&l.startsWith("/")&&l.endsWith("/"))return null;
    if(l.isEmpty())return r;
    String s=l.toLowerCase(Locale.ROOT);
    if(s.startsWith("||")){
      int e=2;
      while(e<s.length()&&(Character.isLetterOrDigit(s.charAt(e))||s.charAt(e)=='.'||s.charAt(e)=='-'))e++;
      String h=s.substring(2,e);
      if(h.indexOf('.')>0&&!h.endsWith(".")&&(e==s.length()||"^/:?".indexOf(s.charAt(e))>=0)){
        r.host=h;
        if(e<s.length()&&!s.substring(e).equals("^"))r.pat=s;
        return r;
      }
    }
    r.pat=s;
    return r;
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
  static int suffix(String[] p){int n=p.length;return n>2&&p[n-1].length()==2&&SLD.contains(p[n-2])?2:1;}
  static String site(String u){
    String h=host(u);String[] p=h.split("\\.");int n=p.length;
    if(n<3||h.matches("[\\d.]+"))return h;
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

  private static int hit(Db d,int table,List<String> keys,String u,String uh,String ph,boolean third,boolean pop){
    int out=0;
    for(String k:keys){
      for(Rule r:d.rules(table,k)){
        if(out==1&&!r.important)continue;
        if(pop?!(r.popup||r.pat==null&&(r.nav||table==ALLOW)):r.popup)continue;
        if(r.party==3&&!third||r.party==1&&third||r.domains!=null&&!on(r.domains,ph))continue;
        if(r.deny!=null&&Arrays.stream(r.deny).anyMatch(x->under(uh,x)))continue;
        if(r.pat!=null){
          if(r.re==null)try{r.re=Pattern.compile(regex(r.pat));}catch(Exception e){r.re=Pattern.compile("(?!)");}
          if(!r.re.matcher(u).find())continue;
        }
        if(table==ALLOW)return 1;
        if(r.important)return 2;
        out=1;
      }
    }
    return out;
  }

  boolean blocks(String u,String page,boolean pop){
    Db d=db;
    if(!enabled||d==null)return false;
    u=u.toLowerCase(Locale.ROOT);
    String uh=host(u),ph=host(page);
    boolean third=!site(u).equals(site(page));
    List<String> keys=new ArrayList<>();
    for(String x=uh;x.indexOf('.')>0;x=x.substring(x.indexOf('.')+1))keys.add(x);
    Matcher w=WORD.matcher(u);
    while(w.find())keys.add(w.group());
    keys.add("");
    for(String x:keys(ph))if(!x.equals("*"))keys.add("@"+x);
    int b=hit(d,BLOCK,keys,u,uh,ph,third,pop);
    return b==2||b==1&&hit(d,ALLOW,keys,u,uh,ph,third,pop)==0;
  }

  static boolean env(String e){
    for(String or:e.split("\\|\\|")){
      boolean all=true;
      for(String t:or.split("&&")){
        t=t.replaceAll("[()\\s]","");
        boolean not=t.startsWith("!");
        if(not)t=t.substring(1);
        all&=(t.equals("env_chromium")||t.equals("env_mobile")||t.equals("ext_ublock"))!=not;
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

  private static final String EMPTY="{\"s\":[],\"c\":[],\"h\":[],\"g\":false}";
  String page(String h){
    Db d=db;
    if(!enabled||d==null)return EMPTY;
    List<String> k=keys(h);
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
    JSONArray calls=new JSONArray();
    for(String x:js)if(x.endsWith(")"))calls.put(new JSONArray(args(x.substring(4,x.length()-1))));
    return "{\"s\":"+calls+",\"c\":"+new JSONArray(css)+",\"h\":"+high+",\"g\":"+generic+"}";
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
