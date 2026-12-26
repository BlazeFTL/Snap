package com.blazeftl.vidsnap;

import android.content.SharedPreferences;

class Accent{
  static final String[] NAMES={"Violet","Blue","Teal","Green","Orange","Rose","Sunset","Ocean","Aurora","Candy","Forest","Royal"};
  static final int[][] C={{0xff5e35b1},{0xff1565c0},{0xff00796b},{0xff2e7d32},{0xffc84b00},{0xffc2185b},
    {0xffe65100,0xffc2185b},{0xff1565c0,0xff00897b},{0xff6a1b9a,0xff00838f},{0xffd81b60,0xff7b1fa2},{0xff2e7d32,0xff00838f},{0xff283593,0xff8e24aa}};

  static int index(SharedPreferences sp){int i=sp.getInt("theme",0);return i>=0&&i<C.length?i:0;}
  static void load(SharedPreferences sp){
    int[] c=C[index(sp)];
    Main.P=c[0];Main.P2=c[c.length-1];
    Main.TONAL=mix(.1f);Main.BG=mix(.04f);Main.MENU=mix(.035f);
  }
  static int mix(float k){
    int out=0xff000000;
    for(int s=0;s<24;s+=8)out|=Math.round(255-(255-(Main.P>>s&255))*k)<<s;
    return out;
  }
  private static String hex(int c){return String.format("#%06x",c&0xffffff);}
  static String home(){
    String a=hex(Main.P),b=hex(Main.P2);
    return "(()=>{const s=document.createElement('style');s.textContent='body{background:"+hex(Main.BG)+"}h1{color:"+a
      +"}button{background:linear-gradient(135deg,"+a+","+b+")}b,b img{background:"+hex(Main.TONAL)+";color:"+a
      +"}';document.documentElement.append(s);document.querySelectorAll('stop').forEach((e,i)=>e.setAttribute('stop-color',i?'"+a+"':'"+b+"'))})()";
  }
}
