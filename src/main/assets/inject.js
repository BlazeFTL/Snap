(()=>{
const B=window.__B__;if(!B)return;
let h=location.hostname;
if(!h)try{h=new URL(self.origin).hostname}catch(e){}
if(!h)return;
const P=JSON.parse,T=setTimeout.bind(window),doc=document,
up=Array.from(location.ancestorOrigins||[],o=>{try{return new URL(o).hostname}catch(e){return''}}),
d=P(B.page(h,JSON.stringify(up)));
__S__
if(d.s.length)snagRun(d.s);

const collapse=e=>{
  const t=e.target,s=t&&(t.currentSrc||t.src);
  if(typeof s==='string'&&/^(http|ws)/.test(s)&&/^(IMG|IFRAME|EMBED|OBJECT)$/.test(t.tagName)&&(e.type==='error'||t.tagName==='IFRAME')&&B.blocked(s,location.href,t.tagName))t.style.setProperty('display','none','important');
};
doc.addEventListener('error',collapse,true);
doc.addEventListener('load',collapse,true);
const WS=window.WebSocket;
if(WS)window.WebSocket=new Proxy(WS,{construct(t,a,n){
  try{if(B.blocked(new URL(a[0],location.href).href,location.href,'WS'))a[0]='wss://0.0.0.0:1'}catch(e){}
  return Reflect.construct(t,a,n);
}});

const sh=new CSSStyleSheet(),
rule=r=>sh.insertRule(r,sh.cssRules.length),
add=a=>{for(const s of a){const i=s.indexOf(':style(');try{rule(i<0?s+'{display:none!important}':s.slice(0,i)+'{'+s.slice(i+7,-1)+'}')}catch(e){}}},
use=()=>{if(!doc.adoptedStyleSheets.includes(sh))doc.adoptedStyleSheets=[...doc.adoptedStyleSheets,sh]};
add(d.c);
for(const g of d.h){try{rule(g.join(',')+'{display:none!important}')}catch(e){add(g)}}
use();

if(d.p.length){
  const OP=/:(has-text|contains|-abp-contains|matches-css-before|matches-css-after|matches-css|matches-attr|matches-path|matches-media|upward|nth-ancestor|xpath|min-text-length|others|watch-attr|if-not|if|-abp-has|has|not|style|remove-attr|remove-class|remove)\(/y,
  PROC=/:(has-text|contains|-abp-|matches-|upward|nth-ancestor|xpath|min-text-length|others|watch-attr|if-not|if\(|remove)/,
  SUB=['if','if-not','has','not','-abp-has'],ACT=['style','remove','remove-attr','remove-class'];
  const parse=s=>{
    const out=[];let css='',q='',br=0,par=0;
    for(let i=0;i<s.length;i++){
      const c=s[i];
      if(c==='\\'){css+=s.substr(i++,2);continue}
      if(q){if(c===q)q=''}
      else if((c==='"'||c==="'")&&br)q=c;
      else if(c==='[')br++;else if(c===']')br--;
      else if(c==='(')par++;else if(c===')')par--;
      else if(c===':'&&!br&&!par){
        OP.lastIndex=i;const m=OP.exec(s);
        if(m){
          const from=OP.lastIndex;let j=from,n=1;
          for(;j<s.length;j++){const x=s[j];if(x==='\\'){j++;continue}if(x==='(')n++;else if(x===')'&&!--n)break}
          const op=m[1],arg=s.slice(from,j);
          if((op==='has'||op==='not')&&!PROC.test(arg))css+=s.slice(i,j+1);
          else{if(css){out.push(['',css]);css=''}out.push([op,SUB.includes(op)?parse(arg):arg])}
          i=j;continue;
        }
      }
      css+=c;
    }
    if(css)out.push(['',css]);
    return out;
  };
  const esc=a=>a.replace(/[.*+?^${}()|[\]\\]/g,'\\$&'),
  unq=a=>a.trim().replace(/^(["'])([\s\S]*)\1$/,'$2'),
  re=(a,exact)=>{const m=/^\/([\s\S]*)\/([a-z]*)$/.exec(a);if(m)return new RegExp(m[1],m[2]);a=esc(unq(a).replace(/\\(.)/g,'$1'));return new RegExp(exact?'^'+a+'$':a)};
  const step=(nodes,css)=>{
    const out=new Set();
    for(const n of nodes){
      if(/^\s*[+~]/.test(css)){
        const p=n.parentElement;if(!p)continue;
        let i=1,x=n;while((x=x.previousElementSibling))i++;
        for(const e of p.querySelectorAll(':scope>:nth-child('+i+')'+css))out.add(e);
      }else if(/^\s*>|^\s/.test(css))for(const e of n.querySelectorAll(':scope '+css))out.add(e);
      else if(n.matches(css))out.add(n);
    }
    return[...out];
  };
  const test=(op,a)=>{
    let r,v;
    switch(op){
      case'has-text':case'contains':case'-abp-contains':r=re(a);return n=>r.test(n.textContent);
      case'matches-css':case'matches-css-before':case'matches-css-after':{
        const i=a.indexOf(':'),p=a.slice(0,i).trim(),ps=op==='matches-css'?null:'::'+op.slice(12);
        r=re(a.slice(i+1).trim(),true);return n=>r.test(getComputedStyle(n,ps).getPropertyValue(p));
      }
      case'matches-attr':{
        const i=a.indexOf('=',a.startsWith('/')?a.indexOf('/',1):0);
        r=re(unq(i<0?a:a.slice(0,i)),true);v=i<0?null:re(unq(a.slice(i+1)),true);
        return n=>Array.from(n.attributes).some(x=>r.test(x.name)&&(!v||v.test(x.value)));
      }
      case'matches-path':{const not=a[0]==='!';r=re(not?a.slice(1):a);return()=>r.test(location.pathname+location.search)!==not}
      case'matches-media':return()=>matchMedia(a).matches;
      case'min-text-length':return n=>n.textContent.length>=+a;
      case'if':case'has':case'-abp-has':return n=>run(a,n).length>0;
      case'if-not':case'not':return n=>!run(a,n).length;
      default:return()=>true;
    }
  };
  const compile=tasks=>tasks.filter(t=>!ACT.includes(t[0])).map(([op,a])=>{
    if(op==='')return nodes=>step(nodes,a);
    if(op==='upward'||op==='nth-ancestor')return nodes=>{
      const out=new Set();
      for(let n of nodes){
        if(/^\d+$/.test(a)){for(let i=+a;i&&n;i--)n=n.parentElement}
        else n=n.parentElement&&n.parentElement.closest(a);
        if(n)out.add(n);
      }
      return[...out];
    };
    if(op==='xpath')return nodes=>{
      const out=new Set();
      for(const n of nodes){const x=doc.evaluate(a,n,null,7,null);for(let i=0;i<x.snapshotLength;i++){const e=x.snapshotItem(i);if(e.nodeType===1)out.add(e)}}
      return[...out];
    };
    if(op==='others')return nodes=>{
      const keep=new Set(nodes),path=new Set(),out=[];
      for(let n of nodes)for(n=n.parentElement;n;n=n.parentElement)path.add(n);
      const walk=p=>{for(const e of p.children)if(path.has(e))walk(e);else if(!keep.has(e)&&!/^(HEAD|SCRIPT|STYLE)$/.test(e.tagName))out.push(e)};
      if(nodes.length&&doc.documentElement)walk(doc.documentElement);
      return out;
    };
    const f=test(op,a);return nodes=>nodes.filter(f);
  });
  const cache=new Map(),run=(tasks,root)=>{
    let fs=cache.get(tasks);if(!fs)cache.set(tasks,fs=compile(tasks));
    const first=tasks[0];let nodes,i=0;
    if(first&&first[0]===''){
      nodes=root?step([root],/^\s*[>+~]/.test(first[1])?first[1]:' '+first[1]):Array.from(doc.querySelectorAll(first[1]));i=1;
    }else if(first&&first[0]==='xpath')nodes=[root||doc.documentElement];
    else nodes=root?[root]:Array.from(doc.querySelectorAll('*'));
    for(;i<fs.length&&nodes.length;i++)nodes=fs[i](nodes);
    return nodes;
  };
  const mark='data-'+Math.random().toString(36).slice(2,8),marks=new Map(),
  markFor=css=>{let m=marks.get(css);if(!m){m={a:mark+marks.size,old:new Set(),now:new Set()};rule('['+m.a+']{'+css+'}');marks.set(css,m)}return m};
  const jobs=[];
  for(const s of d.p)try{
    const t=parse(s),act=t.find(x=>ACT.includes(x[0]))||['style','display:none!important'];
    jobs.push({t,op:act[0],a:act[1],m:act[0]==='style'?markFor(act[1]):null,re:act[0]==='remove-attr'||act[0]==='remove-class'?re(act[1],true):null});
  }catch(e){}
  let timer=0,cost=0;
  const apply=()=>{
    timer=0;const start=performance.now();
    for(const j of jobs)try{
      for(const n of run(j.t)){
        if(j.op==='style')j.m.now.add(n);
        else if(j.op==='remove')n.remove();
        else if(j.op==='remove-attr'){for(const x of Array.from(n.attributes))if(j.re.test(x.name))n.removeAttribute(x.name)}
        else for(const c of Array.from(n.classList))if(j.re.test(c))n.classList.remove(c);
      }
    }catch(e){}
    for(const m of marks.values()){
      for(const n of m.now)if(!n.hasAttribute(m.a))n.setAttribute(m.a,'');
      for(const n of m.old)if(!m.now.has(n))n.removeAttribute(m.a);
      m.old=m.now;m.now=new Set();
    }
    use();cost=performance.now()-start;
  },later=()=>{if(!timer)timer=T(apply,Math.max(150,cost*10))};
  new MutationObserver(later).observe(doc,{childList:true,subtree:true,attributes:true,characterData:true});
  doc.addEventListener('DOMContentLoaded',apply);
  later();
}

if(!d.g)return;
const seen=new Set(),deep=new Set(),flat=new Set();let timer=0;
const scan=()=>{
  timer=0;const t=[],chk=x=>{if(!seen.has(x)){seen.add(x);t.push(x)}},
  one=e=>{if(e.id&&typeof e.id==='string')chk('#'+e.id);if(e.classList)for(const c of e.classList)chk('.'+c)};
  for(const r of deep){one(r);for(const e of r.querySelectorAll('[id],[class]'))one(e)}
  for(const e of flat)one(e);
  deep.clear();flat.clear();
  if(t.length)add(P(B.generic(h,JSON.stringify(t))));
  use();
},queue=()=>{if(!timer)timer=T(scan,300)};
new MutationObserver(m=>{
  for(const x of m){
    if(x.type==='attributes')flat.add(x.target);
    else for(const n of x.addedNodes)if(n.nodeType===1)deep.add(n);
  }
  if(deep.size||flat.size)queue();
}).observe(doc,{childList:true,subtree:true,attributes:true,attributeFilter:['id','class']});
if(doc.documentElement){deep.add(doc.documentElement);queue()}
})()
