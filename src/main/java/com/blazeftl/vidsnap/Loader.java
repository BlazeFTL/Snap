package com.blazeftl.vidsnap;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

class Loader extends View{
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path=new Path();
  private final float d;
  Loader(Context c){
    super(c);d=c.getResources().getDisplayMetrics().density;
    p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(4*d);
    setContentDescription("Loading");
  }
  @Override protected void onDraw(Canvas c){
    long t=SystemClock.uptimeMillis();
    float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-5*d;
    float start=t%1400/1400f*360,sweep=190+90*(float)Math.sin(t%2200/2200f*2*Math.PI);
    path.reset();
    for(float a=0;a<=sweep;a+=3){
      double g=Math.toRadians(start+a);
      float q=r+2*d*(float)Math.sin(g*8),x=cx+q*(float)Math.cos(g),y=cy+q*(float)Math.sin(g);
      if(a==0)path.moveTo(x,y);else path.lineTo(x,y);
    }
    p.setColor(Main.P);c.drawPath(path,p);
    postInvalidateOnAnimation();
  }
}
