package com.blazeftl.vidsnap;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

class Wave extends View{
  float progress,shown;boolean wavy=true;
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path=new Path();
  final float d;
  Wave(Context c){
    super(c);d=c.getResources().getDisplayMetrics().density;
    p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(4*d);
  }
  void set(float v,boolean w){progress=Math.max(0,Math.min(1,v));wavy=w;invalidate();}
  float y(float x,float phase,float wl){return getHeight()/2f+(wavy?3*d:0)*(float)Math.sin((x-phase)/wl*2*Math.PI);}
  protected void onDraw(Canvas c){
    shown=progress<shown?progress:shown+(progress-shown)*.12f;
    float w=getWidth(),mid=getHeight()/2f,pad=2*d,end=pad+(w-2*pad)*shown,wl=32*d,phase=SystemClock.uptimeMillis()%1000/1000f*wl;
    p.setShader(null);p.setColor(Accent.mix(.17f));
    if(end+8*d<w-pad)c.drawLine(end+8*d,mid,w-pad,mid,p);
    p.setColor(Main.P);p.setShader(new LinearGradient(0,0,w,0,Main.P,Main.P2,Shader.TileMode.CLAMP));
    path.reset();path.moveTo(pad,y(pad,phase,wl));
    for(float x=pad;x<=end;x+=2*d)path.lineTo(x,y(x,phase,wl));
    c.drawPath(path,p);
    c.drawPoint(w-pad,mid,p);
    if(wavy||progress-shown>.001f)postInvalidateOnAnimation();
  }
}
