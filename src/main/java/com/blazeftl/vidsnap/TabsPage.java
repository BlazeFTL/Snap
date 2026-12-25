package com.blazeftl.vidsnap;

import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

class TabsPage{
  static final int BUTTON=0xffd6c6fb,DANGER=0xffc62a4b;
  final Main m;
  final Set<Main.Tab> sel=new HashSet<>();
  final List<Main.Tab> shown=new ArrayList<>();
  boolean selecting;Main.Tab anchor;String query="";
  Dialog d;TextView title;View others,hint;LinearLayout list,bottom;ScrollView scroll;EditText find;

  TabsPage(Main m){this.m=m;}

  void show(){
    selecting=false;anchor=null;sel.clear();query="";
    m.shot(m.cur);
    d=m.screen();
    LinearLayout root=m.column();root.setBackgroundColor(Main.BG);
    LinearLayout head=new LinearLayout(m);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(m.dp(4),m.dp(8),m.dp(12),m.dp(8));
    head.addView(m.ibtn(R.drawable.ic_back,Main.INK,d::dismiss));
    title=m.text("",20);title.setPadding(m.dp(8),0,0,0);head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
    others=m.chip(R.drawable.ic_close_others,"Close others",this::closeOthers);
    head.addView(others,-2,m.dp(40));
    root.addView(head);

    find=new EditText(m);find.setSingleLine();find.setHint("Search tabs");find.setTextSize(15);
    find.setBackground(m.box(14));find.setPadding(m.dp(14),0,m.dp(14),0);find.setVisibility(View.GONE);
    find.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence s,int a,int b,int c){}
      public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString().trim().toLowerCase();render();}
      public void afterTextChanged(Editable e){}
    });
    LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,m.dp(48));fp.setMargins(m.dp(12),0,m.dp(12),m.dp(8));
    root.addView(find,fp);

    hint=hint();hint.setVisibility(m.sp.getBoolean("tabhint",true)?View.VISIBLE:View.GONE);
    LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.setMargins(m.dp(12),0,m.dp(12),m.dp(8));
    root.addView(hint,hp);

    list=m.column();list.setPadding(m.dp(12),m.dp(4),m.dp(12),m.dp(12));
    scroll=new ScrollView(m);scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    bottom=new LinearLayout(m);bottom.setGravity(Gravity.CENTER_VERTICAL);bottom.setPadding(m.dp(10),m.dp(8),m.dp(10),m.dp(10));
    bottom.setClipToPadding(false);root.addView(bottom,-1,-2);
    d.setContentView(root);
    d.setOnKeyListener((x,code,e)->{
      if(code!=KeyEvent.KEYCODE_BACK||!selecting&&find.getVisibility()!=View.VISIBLE)return false;
      if(e.getAction()==KeyEvent.ACTION_UP){
        if(selecting)stop();else search();
      }
      return true;
    });
    m.chrome(d);
    d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    d.show();
    render();
    scroll.post(()->{
      View v=list.findViewWithTag(m.cur);
      if(v!=null)scroll.scrollTo(0,Math.max(0,v.getTop()-scroll.getHeight()/3));
    });
  }

  View hint(){
    LinearLayout h=new LinearLayout(m);h.setGravity(Gravity.CENTER_VERTICAL);h.setBackground(m.fill(Main.TONAL,16));
    h.setPadding(m.dp(12),m.dp(4),0,m.dp(4));
    h.addView(m.img(R.drawable.ic_info,Main.P),m.dp(22),m.dp(22));
    TextView t=m.text("Swipe right: close. Swipe left: pin or unpin. Long press one tab, then another: select the range.",13);
    t.setPadding(m.dp(10),0,0,0);h.addView(t,new LinearLayout.LayoutParams(0,-2,1));
    ImageView x=m.ibtn(R.drawable.ic_close,Main.SUB,()->{m.sp.edit().putBoolean("tabhint",false).apply();h.setVisibility(View.GONE);});
    x.setContentDescription("Hide tips");h.addView(x);
    return h;
  }

  void render(){
    if(d==null||!d.isShowing())return;
    sel.retainAll(m.tabs);
    list.removeAllViews();shown.clear();
    for(Main.Tab t:m.tabs){
      if(!query.isEmpty()&&!(m.name(t)+" "+t.url).toLowerCase().contains(query))continue;
      shown.add(t);card(t);
    }
    if(shown.isEmpty()){TextView e=m.text("No matching tabs",15);e.setGravity(Gravity.CENTER);list.addView(e,-1,m.dp(96));}
    title.setText(selecting?sel.size()+" selected":"Tabs ("+m.tabs.size()+")");
    others.setVisibility(selecting?View.GONE:View.VISIBLE);
    bar();
  }

  void card(Main.Tab t){
    LinearLayout r=new LinearLayout(m);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(m.dp(8),m.dp(8),m.dp(4),m.dp(8));r.setTag(t);
    GradientDrawable g=m.fill(selecting&&sel.contains(t)?Main.TONAL:0xffffffff,16);
    if(t==m.cur)g.setStroke(m.dp(3),Main.P);
    r.setBackground(m.ripple(g));

    boolean home=t.url.equals(Main.HOME);
    ImageView thumb=new ImageView(m);thumb.setBackground(m.fill(Main.TONAL,10));thumb.setClipToOutline(true);
    if(t.shot!=null){thumb.setImageBitmap(t.shot);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);}
    else{thumb.setImageDrawable(m.ic(home?R.drawable.ic_home:R.drawable.ic_globe,Main.P));thumb.setScaleType(ImageView.ScaleType.CENTER);}
    r.addView(thumb,m.dp(88),m.dp(72));

    LinearLayout col=m.column();col.setPadding(m.dp(10),0,m.dp(4),0);
    TextView name=m.text(m.name(t),15);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);col.addView(name);
    TextView sub=m.text(home?"Home":AdBlock.host(t.url),13);sub.setTextColor(Main.SUB);sub.setSingleLine();
    if(t.pinned){
      sub.setText("Pinned · "+sub.getText());sub.setTextColor(Main.P);
      m.lead(sub,R.drawable.ic_pin,Main.P);sub.setCompoundDrawablePadding(m.dp(4));
    }
    col.addView(sub);
    r.addView(col,new LinearLayout.LayoutParams(0,-2,1));

    if(selecting){
      ImageView ok=m.img(R.drawable.ic_check,Main.P);ok.setPadding(m.dp(12),m.dp(12),m.dp(12),m.dp(12));
      ok.setVisibility(sel.contains(t)?View.VISIBLE:View.INVISIBLE);r.addView(ok,m.dp(48),m.dp(48));
    }else{
      ImageView x=m.ibtn(R.drawable.ic_close,Main.SUB,()->{m.close(t);render();});
      x.setContentDescription("Close tab");r.addView(x);
    }
    r.setOnClickListener(v->{
      if(selecting){if(!sel.remove(t))sel.add(t);render();}
      else{d.dismiss();m.select(t);}
    });
    r.setOnLongClickListener(v->{range(t);return true;});
    if(!selecting)swipe(r,t);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=m.dp(6);list.addView(r,lp);
  }

  void range(Main.Tab t){
    int a=shown.indexOf(anchor),b=shown.indexOf(t);
    if(!selecting||a<0){selecting=true;sel.add(t);}
    else for(int i=Math.min(a,b);i<=Math.max(a,b);i++)sel.add(shown.get(i));
    anchor=t;
    m.h.post(this::render);
  }
  void stop(){selecting=false;anchor=null;sel.clear();render();}

  void swipe(View row,Main.Tab t){
    int slop=ViewConfiguration.get(m).getScaledTouchSlop();
    row.setOnTouchListener(new View.OnTouchListener(){
      float x,y;boolean drag;
      public boolean onTouch(View r,MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){x=e.getRawX();y=e.getRawY();drag=false;return false;}
        float dx=e.getRawX()-x,dy=e.getRawY()-y;
        if(a==MotionEvent.ACTION_MOVE&&!drag&&Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)){
          drag=true;r.getParent().requestDisallowInterceptTouchEvent(true);
          MotionEvent c=MotionEvent.obtain(e);c.setAction(MotionEvent.ACTION_CANCEL);r.onTouchEvent(c);c.recycle();
        }
        if(!drag)return false;
        if(a==MotionEvent.ACTION_MOVE){r.setTranslationX(dx);r.setAlpha(Math.max(.3f,1-Math.abs(dx)/r.getWidth()));}
        else if(a==MotionEvent.ACTION_UP&&Math.abs(dx)>r.getWidth()*.3f){
          m.h.post(()->{
            if(dx>0)m.close(t);else m.pin(t,!t.pinned);
            render();
          });
        }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)r.animate().translationX(0).alpha(1).setDuration(150);
        return true;
      }
    });
  }

  void bar(){
    bottom.removeAllViews();
    View space=new View(m);
    if(selecting){
      tool(R.drawable.ic_close,"Cancel selection",this::stop);
      bottom.addView(space,new LinearLayout.LayoutParams(0,1,1));
      tool(R.drawable.ic_select_all,"Select all",()->{sel.addAll(shown);render();});
      tool(R.drawable.ic_pin,"Pin or unpin selected",this::pinSelected);
      tool(R.drawable.ic_delete,"Close selected",()->{List<Main.Tab> l=new ArrayList<>(sel);selecting=false;sel.clear();closeAll(l);});
      return;
    }
    LinearLayout pill=new LinearLayout(m);pill.setBackground(m.fill(0xffe7e5ec,28));
    ImageView s=m.ibtn(R.drawable.ic_search,Main.INK,this::search);s.setContentDescription("Search tabs");
    ImageView more=m.ibtn(R.drawable.ic_more,Main.INK,this::more);more.setContentDescription("Tab options");
    pill.addView(s,m.dp(44),m.dp(48));pill.addView(more,m.dp(44),m.dp(48));
    bottom.addView(pill);
    bottom.addView(space,new LinearLayout.LayoutParams(0,1,1));
    tool(R.drawable.ic_up,"Scroll to first tab",()->scroll.smoothScrollTo(0,0));
    tool(R.drawable.ic_down,"Scroll to last tab",()->scroll.smoothScrollTo(0,list.getHeight()));
    tool(R.drawable.ic_add_end,"New tab at end",()->{d.dismiss();m.newTab(Main.HOME,true);});
    tool(R.drawable.ic_add,"New tab after current",()->{d.dismiss();m.newTab(Main.HOME,false);});
  }
  void tool(int icon,String label,Runnable click){
    ImageView v=m.ibtn(icon,Main.INK,click);v.setBackground(m.ripple(m.fill(BUTTON,14)));
    v.setElevation(m.dp(3));v.setContentDescription(label);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(m.dp(48),m.dp(48));lp.leftMargin=m.dp(6);bottom.addView(v,lp);
  }

  void search(){
    InputMethodManager k=m.getSystemService(InputMethodManager.class);
    if(find.getVisibility()==View.VISIBLE){
      k.hideSoftInputFromWindow(find.getWindowToken(),0);find.setText("");find.setVisibility(View.GONE);
    }else{
      find.setVisibility(View.VISIBLE);find.requestFocus();find.post(()->k.showSoftInput(find,0));
    }
  }

  void more(){
    Dialog x=new Dialog(m);x.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout p=m.column();
    m.item(p,x,R.drawable.ic_check,"Select tabs",()->{selecting=true;render();});
    m.item(p,x,R.drawable.ic_select_all,"Select all",()->{selecting=true;sel.addAll(shown);render();});
    m.item(p,x,R.drawable.ic_history,"Recently closed tabs",this::recent);
    m.item(p,x,R.drawable.ic_close_others,"Close duplicate tabs",this::closeDuplicates);
    if(hint.getVisibility()!=View.VISIBLE)m.item(p,x,R.drawable.ic_info,"Show tips",()->{
      m.sp.edit().putBoolean("tabhint",true).apply();hint.setVisibility(View.VISIBLE);
    });
    LinearLayout all=m.item(p,x,R.drawable.ic_delete,"Close all tabs",()->{
      List<Main.Tab> l=new ArrayList<>();
      for(Main.Tab t:m.tabs)if(!t.pinned)l.add(t);
      closeAll(l);
    });
    ((ImageView)all.getChildAt(0)).setColorFilter(DANGER);((TextView)all.getChildAt(1)).setTextColor(DANGER);
    m.overlay(x,p,Gravity.BOTTOM|Gravity.START,m.dp(72));
  }

  void closeAll(List<Main.Tab> l){
    for(Main.Tab t:l)m.close(t);
    render();
  }
  void closeOthers(){
    List<Main.Tab> l=new ArrayList<>();
    for(Main.Tab t:m.tabs)if(t!=m.cur&&!t.pinned)l.add(t);
    if(l.isEmpty())m.toast("No other unpinned tabs");
    else{closeAll(l);m.toast("Closed "+l.size()+" tab(s)");}
  }
  void closeDuplicates(){
    Set<String> seen=new HashSet<>();
    for(Main.Tab t:m.tabs)if(t.pinned||t==m.cur)seen.add(t.url);
    List<Main.Tab> l=new ArrayList<>();
    for(Main.Tab t:m.tabs)if(!t.pinned&&t!=m.cur&&!seen.add(t.url))l.add(t);
    closeAll(l);
    m.toast("Closed "+l.size()+" duplicate(s)");
  }
  void pinSelected(){
    boolean on=false;
    for(Main.Tab t:sel)if(!t.pinned)on=true;
    for(Main.Tab t:new ArrayList<>(m.tabs))if(sel.contains(t))m.pin(t,on);
    stop();
  }
  void recent(){
    Dialog x=m.screen();LinearLayout p=m.page(x,"Recently closed"),g=m.group(p,null);
    for(String[] c:m.closed)Main.oneLine(m.row(g,R.drawable.ic_history,c[1],c[0],()->{
      m.closed.remove(c);x.dismiss();d.dismiss();m.newTab(c[0],true);
    }));
    if(m.closed.isEmpty())m.row(g,R.drawable.ic_history,"Nothing closed yet",null,()->{});
  }
}
