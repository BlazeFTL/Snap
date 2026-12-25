package com.blazeftl.vidsnap;

import android.app.Dialog;
import android.graphics.Color;
import android.webkit.CookieManager;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.*;
import androidx.media3.ui.PlayerView;
import java.util.*;

class Preview{
  static ExoPlayer player;

  static void pause(){if(player!=null)player.pause();}

  static MediaItem item(String url,boolean hls){
    MediaItem.Builder b=new MediaItem.Builder();
    int at=url.lastIndexOf("#dash=");
    if(at>0)b.setUri(url.substring(0,at)).setMimeType(MimeTypes.APPLICATION_MPD);
    else{b.setUri(url);if(hls)b.setMimeType(MimeTypes.APPLICATION_M3U8);}
    return b.build();
  }

  static void show(Main m,Media.Item i){
    Map<String,String> head=new HashMap<>();
    if(i.ref!=null&&i.ref.startsWith("http"))head.put("Referer",i.ref);
    DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
      .setUserAgent(i.ua).setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(head);
    DataSource.Factory data=new ResolvingDataSource.Factory(http,spec->{
      String k=CookieManager.getInstance().getCookie(spec.uri.toString());
      return k==null?spec:spec.withAdditionalHeaders(Collections.singletonMap("Cookie",k));
    });
    DefaultMediaSourceFactory factory=new DefaultMediaSourceFactory(data);
    MediaSource source=factory.createMediaSource(item(i.url,i.hls));
    boolean dash=i.url.contains("#dash=");
    if(i.audio!=null&&!i.only&&!dash)source=new MergingMediaSource(source,factory.createMediaSource(item(i.audio,i.hls)));

    m.cur.w.evaluateJavascript("document.querySelectorAll('video,audio').forEach(e=>e.pause())",null);
    ExoPlayer p=new ExoPlayer.Builder(m).build();
    player=p;
    p.setAudioAttributes(AudioAttributes.DEFAULT,true);
    if(dash&&i.w>0&&i.h>0)p.setTrackSelectionParameters(p.getTrackSelectionParameters().buildUpon().setMaxVideoSize(i.w,i.h).build());
    p.addListener(new Player.Listener(){
      @Override public void onPlayerError(PlaybackException e){m.toast("Can't play: "+e.getErrorCodeName());}
    });
    Dialog d=new Dialog(m,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    PlayerView view=new PlayerView(d.getContext());
    view.setBackgroundColor(Color.BLACK);view.setKeepScreenOn(true);view.setPlayer(p);
    d.setContentView(view);
    d.setOnDismissListener(x->{view.setPlayer(null);p.release();if(player==p)player=null;});
    d.show();
    p.setMediaSource(source);p.prepare();p.play();
  }
}
