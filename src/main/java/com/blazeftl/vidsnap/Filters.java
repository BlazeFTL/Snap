package com.blazeftl.vidsnap;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.format.DateUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

class Filters{
  static final int ADD=7,RELINK=8;
  static final int[] ICONS={
    R.drawable.ic_ads,R.drawable.ic_bug,R.drawable.ic_privacy,R.drawable.ic_bolt,R.drawable.ic_wrench,R.drawable.ic_flask,
    R.drawable.ic_ads,R.drawable.ic_phone,R.drawable.ic_privacy,R.drawable.ic_warning,R.drawable.ic_server,
    R.drawable.ic_cookie,R.drawable.ic_cookie,R.drawable.ic_cookie,R.drawable.ic_people,R.drawable.ic_people,
    R.drawable.ic_annoy,R.drawable.ic_chat,R.drawable.ic_sparkle,R.drawable.ic_mail,R.drawable.ic_bell,
    R.drawable.ic_layers,R.drawable.ic_banner,R.drawable.ic_annoy,R.drawable.ic_widgets,R.drawable.ic_annoy
  };
  final Main m;
  private Runnable refresh;
  private TextView total;
  private String relink;
  Filters(Main m){this.m=m;}

  void show(){
    Dialog d=m.screen();
    ImageView more=m.ibtn(R.drawable.ic_more,Main.INK,()->{});
    more.setContentDescription("More");
    more.setOnClickListener(v->popup(v,
      new int[]{R.drawable.ic_add,R.drawable.ic_download,R.drawable.ic_reload,R.drawable.ic_reset},
      new String[]{"Add list","Import from storage","Update all","Reset to default"},
      new Runnable[]{()->form(null),()->pick(ADD),()->{m.ads.update(true);redraw();},this::reset}));
    LinearLayout p=m.page(d,"Filter lists",more);
    p.addView(m.pages.adSwitch(),-1,-2);
    total=m.text("",16);
    total.setTextColor(Main.P);total.setTypeface(null,1);total.setPadding(m.dp(12),m.dp(14),m.dp(12),m.dp(4));
    total.setOnClickListener(v->{if(!m.ads.busy()&&m.ads.missing()>0){m.ads.update(false);redraw();}});
    p.addView(total);
    LinearLayout list=m.column();
    refresh=()->{total.setText(m.ads.summary());fill(list);};
    p.addView(m.status(false,this::redraw));
    p.addView(list,-1,-2);
    d.setOnDismissListener(x->refresh=null);
    redraw();
  }
  private void redraw(){if(refresh!=null)refresh.run();}

  private void fill(LinearLayout list){
    list.removeAllViews();
    LinearLayout g=m.group(list,"Lists");
    for(AdBlock.Src s:m.ads.sources())row(g,s);
    if(g.getChildCount()==0)m.row(g,R.drawable.ic_filter,"No filter lists","Add one or reset to default",()->{});
  }

  private static int icon(String id){
    for(int i=0;i<AdBlock.LISTS.length;i++)if(AdBlock.id(AdBlock.LISTS[i][1]).equals(id))return ICONS[i];
    return R.drawable.ic_filter;
  }
  private static String location(String u){
    String s=Uri.parse(u).getLastPathSegment();
    if(s==null)return "Local file";
    s=s.replaceFirst("^raw:","").replaceFirst("^primary:","Internal storage/");
    return s.contains("/")?s:"Local file";
  }
  private String info(AdBlock.Src s){
    java.io.File f=m.ads.file(s);
    String from=s.url.startsWith("http")?AdBlock.host(s.url):location(s.url);
    String file=f.exists()?Media.size(f.length())+"  ·  "+DateUtils.getRelativeTimeSpanString(f.lastModified(),
      System.currentTimeMillis(),DateUtils.MINUTE_IN_MILLIS,DateUtils.FORMAT_ABBREV_RELATIVE):"Not downloaded";
    int[] n=m.ads.stats.get(s.id);
    return from+"  ·  "+file+(n==null?"":String.format("\n%,d filters  ·  %,d domains",n[0],n[1]));
  }
  private TextView line(String s,int size,int color){
    TextView t=m.text(s,size);t.setTextColor(color);t.setPadding(0,0,0,0);t.setIncludeFontPadding(false);
    t.setLineSpacing(m.dp(2),1);return t;
  }

  private void row(LinearLayout g,AdBlock.Src s){
    LinearLayout r=new LinearLayout(m);r.setGravity(Gravity.CENTER_VERTICAL);
    int n=g.getChildCount();
    if(n>0)g.getChildAt(n-1).setBackground(m.card(n==1?22:4,4));
    r.setBackground(m.card(n==0?22:4,22));
    r.setPadding(m.dp(14),m.dp(8),m.dp(2),m.dp(8));
    ImageView icon=m.img(icon(s.id),Main.P);
    r.addView(icon,m.dp(22),m.dp(22));
    LinearLayout c=m.column();c.setPadding(m.dp(12),0,m.dp(4),0);
    c.addView(line(s.name,15,Main.INK));
    TextView sub=line(info(s),12,Main.SUB);sub.setPadding(0,m.dp(3),0,0);c.addView(sub);
    r.addView(c,new LinearLayout.LayoutParams(0,-2,1));
    Switch w=new Switch(m);Pages.tint(w);w.setChecked(s.on);
    w.setContentDescription("Enable "+s.name);
    Runnable dim=()->{icon.setAlpha(s.on?1f:.4f);c.setAlpha(s.on?1f:.5f);};
    dim.run();
    w.setOnCheckedChangeListener((v,on)->{
      s.on=on;m.ads.put(s);dim.run();total.setText(m.ads.summary());m.ads.update(false);
    });
    r.addView(w,-2,m.dp(40));
    ImageView more=m.ibtn(R.drawable.ic_more,Main.SUB,()->{});
    more.setPadding(m.dp(7),m.dp(13),m.dp(7),m.dp(13));
    more.setContentDescription("Options for "+s.name);
    more.setOnClickListener(v->popup(v,
      new int[]{R.drawable.ic_reload,R.drawable.ic_edit,R.drawable.ic_delete},
      new String[]{"Update","Edit","Delete"},
      new Runnable[]{()->{m.ads.update(s.id);m.toast("Updating "+s.name);},()->form(s),()->delete(s)}));
    r.addView(more,m.dp(36),m.dp(48));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=m.dp(2);
    g.addView(r,lp);
  }

  private void popup(View anchor,int[] icons,String[] labels,Runnable[] acts){
    LinearLayout p=m.column();p.setPadding(0,m.dp(4),0,m.dp(4));
    p.setBackground(m.fill(Main.MENU,18));p.setClipToOutline(true);
    PopupWindow w=new PopupWindow(p,m.dp(232),-2,true);
    for(int i=0;i<labels.length;i++)m.item(p,w::dismiss,icons[i],labels[i],acts[i]);
    w.setBackgroundDrawable(m.fill(Main.MENU,18));w.setElevation(m.dp(8));
    w.showAsDropDown(anchor,0,-anchor.getHeight(),Gravity.END);
  }

  private EditText field(LinearLayout p,String hint,String value,int type){
    EditText e=new EditText(m);e.setSingleLine();e.setHint(hint);e.setText(value);e.setTextSize(15);e.setInputType(type);
    e.setBackground(m.box(14));e.setPadding(m.dp(16),0,m.dp(16),0);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,m.dp(52));lp.topMargin=m.dp(10);
    p.addView(e,lp);return e;
  }
  private void rename(AdBlock.Src s,EditText name){
    String n=name.getText().toString().trim();
    if(!n.isEmpty()){s.name=n;m.ads.put(s);redraw();}
  }
  private void form(AdBlock.Src s){
    boolean add=s==null,local=!add&&!s.url.startsWith("http");
    Dialog d=new Dialog(m);
    LinearLayout p=m.panel(add?"Add list":"Edit list");
    EditText name=field(p,add?"Name (optional)":"Name",add?"":s.name,InputType.TYPE_CLASS_TEXT);
    EditText url=local?null:field(p,"https://example.com/filters.txt",add?"":s.url,
      InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
    if(local){
      LinearLayout g=m.group(p,"Storage location");
      m.row(g,R.drawable.ic_folder,"Change file",location(s.url),()->{rename(s,name);d.dismiss();relink=s.id;pick(RELINK);});
    }
    LinearLayout b=new LinearLayout(m);b.setPadding(0,m.dp(16),0,0);
    b.addView(m.pages.pill("Cancel",false,d::dismiss),m.pages.weight(m.dp(48),0));
    b.addView(m.pages.pill(add?"Add":"Save",true,()->{
      String n=name.getText().toString().trim(),u=url==null?s.url:url.getText().toString().trim();
      if(url!=null){
        if(!u.matches("(?i)https?://\\S+")){m.toast("Enter a valid URL");return;}
        for(AdBlock.Src x:m.ads.sources())if(x.url.equals(u)&&(add||!x.id.equals(s.id))){m.toast("Already added");return;}
      }
      if(add){
        String last=Uri.parse(u).getLastPathSegment();
        if(n.isEmpty())n=last==null?u:last;
        m.ads.put(new AdBlock.Src(newId(),n,u));
        m.ads.update(false);
      }else{
        boolean moved=!u.equals(s.url);
        if(!n.isEmpty())s.name=n;
        s.url=u;m.ads.put(s);
        if(moved)m.ads.update(s.id);
      }
      d.dismiss();redraw();
    }),m.pages.weight(m.dp(48),10));
    p.addView(b);
    m.show(d,p);
    d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  }
  private static String newId(){return UUID.randomUUID().toString().substring(0,8);}

  private void delete(AdBlock.Src s){
    new AlertDialog.Builder(m).setTitle("Delete list?").setMessage(s.name)
      .setPositiveButton("Delete",(a,b)->{m.ads.remove(s.id);m.ads.update(false);redraw();})
      .setNegativeButton("Cancel",null).show();
  }
  private void reset(){
    new AlertDialog.Builder(m).setTitle("Reset to default?")
      .setMessage("Added and imported lists will be removed. Built-in lists will be restored and turned on.")
      .setPositiveButton("Reset",(a,b)->{m.ads.reset();m.ads.update(false);redraw();})
      .setNegativeButton("Cancel",null).show();
  }

  private void pick(int code){
    try{
      m.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,code==ADD),code);
    }catch(ActivityNotFoundException e){m.toast("No file picker found");}
  }
  private String display(Uri u){
    try(Cursor c=m.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
      if(c!=null&&c.moveToFirst())return c.getString(0);
    }catch(Exception e){}
    String s=u.getLastPathSegment();
    return s==null?"Imported list":s;
  }
  void result(int code,Intent data){
    List<Uri> picked=new ArrayList<>();
    ClipData clip=data.getClipData();
    if(clip!=null)for(int i=0;i<clip.getItemCount();i++)picked.add(clip.getItemAt(i).getUri());
    else if(data.getData()!=null)picked.add(data.getData());
    if(picked.isEmpty())return;
    for(Uri u:picked){
      try{m.getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
      catch(SecurityException e){}
      AdBlock.Src found=null;
      for(AdBlock.Src x:m.ads.sources())if(code==RELINK?x.id.equals(relink):x.url.equals(u.toString()))found=x;
      if(found==null){
        if(code==RELINK)return;
        found=new AdBlock.Src(newId(),display(u),u.toString());
      }
      found.url=u.toString();
      m.ads.put(found);
      if(code==RELINK)m.ads.update(found.id);
    }
    if(code==ADD){m.ads.update(false);m.toast("Imported "+picked.size()+" list(s)");}
    redraw();
  }
}
