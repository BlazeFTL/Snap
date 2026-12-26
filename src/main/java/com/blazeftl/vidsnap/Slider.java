package com.blazeftl.vidsnap;

import android.content.Context;
import android.graphics.*;
import android.widget.SeekBar;

class Slider extends SeekBar{
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path=new Path();
  private final float d;
  Slider(Context c){
    super(c);d=c.getResources().getDisplayMetrics().density;
    setBackground(null);setSplitTrack(false);
    int side=Math.round(10*d);setPadding(side,0,side,0);
  }
  @Override protected void onDraw(Canvas c){
    float w=getWidth(),mid=getHeight()/2f,l=getPaddingLeft(),span=w-l-getPaddingRight();
    int min=getMin(),max=getMax(),now=getProgress();
    float x=l+span*(now-min)/(max-min),gap=8*d;
    Shader fill=new LinearGradient(0,0,w,0,Main.P,Main.P2,Shader.TileMode.CLAMP);
    p.setColor(Main.P);p.setShader(fill);
    segment(c,0,x-gap,mid,8*d,2*d);
    p.setShader(null);p.setColor(Accent.mix(.2f));
    segment(c,x+gap,w,mid,2*d,8*d);
    for(int v=max-min<=8?min:max;v<=max;v++){
      float at=l+span*(v-min)/(max-min);
      if(Math.abs(at-x)<gap+2*d)continue;
      p.setColor(at<x?0xffffffff:Main.P);
      c.drawCircle(at,mid,2*d,p);
    }
    p.setColor(Main.P);p.setShader(fill);
    c.drawRoundRect(x-2*d,mid-20*d,x+2*d,mid+20*d,2*d,2*d,p);
  }
  private void segment(Canvas c,float a,float b,float mid,float left,float right){
    if(b<=a)return;
    path.reset();
    path.addRoundRect(a,mid-8*d,b,mid+8*d,new float[]{left,left,right,right,right,right,left,left},Path.Direction.CW);
    c.drawPath(path,p);
  }
}
