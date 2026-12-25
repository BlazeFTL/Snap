(()=>{
const o=[];
for(const v of document.querySelectorAll('video')){
  for(const e of [v,...v.querySelectorAll('source')]){const s=e.currentSrc||e.src;if(/^http/.test(s))o.push(['v',s,''])}
  for(const t of v.querySelectorAll('track'))if(t.src&&!/thumbnails|metadata|chapters/.test(t.kind+t.label))o.push(['s',t.src,t.label||t.srclang||''])
}
try{for(const t of jwplayer().getPlaylistItem().tracks||[])if(/captions|subtitles/.test(t.kind))o.push(['s',new URL(t.file,location.href).href,t.label||''])}catch(e){}
for(const m of document.querySelectorAll('meta[property^="og:video"],link[as=video]')){const s=m.content||m.href;if(/^http.*\.(mp4|webm|m3u8|mpd)/.test(s))o.push(['v',s,''])}
const seen=window.__vsSeen||(window.__vsSeen=new WeakSet()),done=document.readyState==='complete';
let n=0;
for(const s of document.querySelectorAll('script:not([src])')){
  if(seen.has(s))continue;
  if(done)seen.add(s);
  const t=s.textContent;
  if(!/\.(mp4|m3u8|mpd)/.test(t))continue;
  for(const raw of t.match(/https?:(?:\\?\/){2}[^"'\s<>]+?\.(?:mp4|m3u8|mpd)[^"'\s<>]*/g)||[]){
    const u=raw.split(/\\u003c/i)[0].replace(/\\\//g,'/').replace(/\\u0026/gi,'&').replace(/\\u0025/g,'%').replace(/&amp;/g,'&').replace(/\\+$/,'');
    if(++n<=40)o.push(['v',u,''])
  }
}
const pic=document.querySelector('video[poster]')?.poster||document.querySelector('meta[property="og:image"]')?.content;
if(/^http/.test(pic))o.push(['p',pic,''])
return o
})()
