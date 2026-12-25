// 한자 합성 — 게임 코드 (data/*.js 다음에 불러옴)
const $=s=>document.querySelector(s);
const HZF='"Noto Serif JP","Noto Serif CJK JP","Hiragino Mincho ProN","Yu Mincho",serif';
const NATIVE=(window.Capacitor&&window.Capacitor.Plugins)||{};
// 진동: 앱(Capacitor)은 Haptics, 안드로이드 웹은 navigator.vibrate, 아이폰 웹(iOS 18+)은 숨긴 스위치 체크박스를 눌러 '톡'
const VIBE={on:(()=>{try{return localStorage.getItem('hm_vibe')!=='0';}catch(e){return true;}})()};
const HPAT={LIGHT:14,MEDIUM:24,HEAVY:[24,55,38]};   // 웹 진동 길이(ms). HEAVY=합성 '찰싹-쿵'
const IOS=/iP(hone|ad|od)/.test(navigator.userAgent)||(navigator.platform==='MacIntel'&&navigator.maxTouchPoints>1);
let iosSw=null;
function iosTick(){if(!iosSw){const l=document.createElement('label');l.setAttribute('aria-hidden','true');
    l.style.cssText='position:fixed;left:-200px;top:0;width:40px;height:30px;opacity:0;pointer-events:none';
    const i=document.createElement('input');i.type='checkbox';i.setAttribute('switch','');i.tabIndex=-1;l.appendChild(i);
    l.addEventListener('click',e=>e.stopPropagation());document.body.appendChild(l);iosSw=l;}
  iosSw.click();}
// 앱: Haptics.impact(파형 진동)가 일부 삼성 폰에서 안 느껴져서, 단순한 길이 진동(Haptics.vibrate)을 씀. [진동, 쉼, 진동] ms
const HNAT={LIGHT:[20],MEDIUM:[35],HEAVY:[30,55,50]};
function haptic(s){if(!VIBE.on)return;s=s||'LIGHT';
  try{const H=NATIVE.Haptics;
    if(H&&H.vibrate){const p=HNAT[s]||HNAT.LIGHT,go=ms=>{const r=H.vibrate({duration:ms});r&&r.catch&&r.catch(()=>{});};
      go(p[0]);if(p[2])setTimeout(()=>go(p[2]),p[0]+p[1]);return;}
    if(navigator.vibrate){navigator.vibrate(HPAT[s]||14);return;}
    if(IOS){iosTick();if(s==='HEAVY')setTimeout(iosTick,90);}
  }catch(e){}}

// (글자 데이터 BASE·COMP·STAGES 등은 data/hanja.js)
const STROKES={};
const D={};BASE.forEach(x=>D[x.c]={...x,base:true});COMP.forEach(x=>D[x.c]={...x});
// RAD → data/rad.js
const radOf=c=>RAD[c]||(D[c].base?c:radOf(D[c].p.find(q=>q!==D[c].s)||D[c].p[0]));   // 새로 넣은 글자는 뜻 부분을 따라 내려감
// POS → data/pos.js
const pkey=(a,b)=>[a,b].sort().join('+');
const RECIPE={},RECIPES={};COMP.forEach(x=>{const k=pkey(x.p[0],x.p[1]);(RECIPES[k]=RECIPES[k]||[]).push(x.c);if(!RECIPE[k])RECIPE[k]=x.c;});   // 같은 재료로 여러 글자 → 고르기 팝업
// EXW → data/exw.js
const TYPE={'통글자':{l:'통글자 · 통째로 익혀요',col:'#5b6b7a'},'부품':{l:'부품 · 다른 글자 속에 들어가요',col:'#8a7a6a'},'상형':{l:'상형자 · 모양을 본뜸',col:'#7a6a55'},'지사':{l:'지사자 · 표시로 뜻을 가리킴',col:'#8a6d1f'},'회의':{l:'회의자 · 뜻+뜻',col:'var(--mean)'},'형성':{l:'형성자 · 뜻+소리',col:'var(--snd)'},'회의·형성':{l:'회의 겸 형성 · 뜻도 소리도',col:'#7a4fa0'}};
const ko=c=>`${D[c].hun} ${D[c].eum}`;
const furi=c=>{const x=D[c];const k=(x.kun||'').split('・')[0];return k?k.split('.')[0]:x.on.split('・')[0];};
const kunShow=k=>k?k.split('・').map(s=>s.includes('.')?s.replace(/\.(.*)$/,'<span style="opacity:.55">($1)</span>'):s).join('・'):'—';

/* ======================================================================
   상태
   ====================================================================== */
const SAVE='hanja-merge-v1';
let seq=1,Z=10;
const stageOf={};STAGES.forEach((st,i)=>st.r.forEach(c=>stageOf[c]=i));
const cstage=c=>stageOf[c]??Math.max(...D[c].p.map(cstage));
function fresh(){return{v:2,owned:STAGES[0].r.slice(),stage:0,tiles:[],first:true,hintN:3,hintProg:0,hint:null};}
let S;try{S=JSON.parse(localStorage.getItem(SAVE));}catch(e){}
let migrated=false;
if(S&&S.v===1){S.v=2;S.stage=0;S.owned=S.owned.filter(c=>D[c]);migrated=true;}   // 이전 기록 이어받기
if(!S||S.v!==2)S=fresh();
const compCount=()=>COMP.filter(x=>S.owned.includes(x.c)).length;
function syncStages(){
  const newly=[];
  while(S.stage+1<STAGES.length&&compCount()>=STAGES[S.stage+1].need){S.stage++;STAGES[S.stage].r.forEach(c=>{if(!S.owned.includes(c))S.owned.push(c);});newly.push(S.stage);}
  return newly;
}
syncStages();
for(let i=0;i<=S.stage;i++)STAGES[i].r.forEach(c=>{if(!S.owned.includes(c))S.owned.push(c);});   // 나중에 추가한 기본 카드(숫자 등)
if(S.hintN==null){S.hintN=3;S.hintProg=0;S.hint=null;}   // 힌트 도입 전 기록
S.tiles.forEach(t=>seq=Math.max(seq,t.id+1));
const save=()=>{try{localStorage.setItem(SAVE,JSON.stringify(S))}catch(e){}};

/* ======================================================================
   공통
   ====================================================================== */
let toastT;
function toast(h){const t=$('#toast');t.innerHTML=h;t.classList.add('on');clearTimeout(toastT);toastT=setTimeout(()=>t.classList.remove('on'),2300);}
let DLG_BACK=null;   // 창마다 뒤로가기 때 할 일(없으면 창 닫기)
function openDlg(html){DLG_BACK=null;const v=$('#veil');v.innerHTML=html;v.classList.add('on');return v.firstElementChild;}
let afterClose=null;
function closeDlg(){const v=$('#veil');v.classList.remove('on');v.innerHTML='';const f=afterClose;afterClose=null;f&&f();}
$('#veil').addEventListener('pointerdown',e=>{if(e.target.id==='veil')closeDlg();});
function updateCount(){
  $('#bookCount').textContent=`${S.owned.length}/${Object.keys(D).length}`;
  $('#bookBtn').style.setProperty('--p',(S.owned.length/Object.keys(D).length*100).toFixed(1)+'%');   // 버튼 아래 얇은 막대 = 모은 비율
  const nx=STAGES[S.stage+1],pill=$('#nextPill');
  if(!nx){pill.innerHTML='🎉 모든 부수 해방!';return;}
  pill.innerHTML=`🔒 ${S.stage+1}단계 해방까지 <b>${nx.need-compCount()}자</b>`;
}

/* ======================================================================
   보드 · 타일
   ====================================================================== */
const board=$('#board'),TW=66,TH=72;
const bw=()=>board.clientWidth,bh=()=>board.clientHeight;
const TOP=()=>{const r=$('#bookBtn').getBoundingClientRect();return Math.round(r.bottom-board.getBoundingClientRect().top)+6;},   // 도감 버튼 줄 바로 아래까지 (해방 알약 자리도 사용)
      _unused=BOTTOM=()=>110;
const clampT=(t,free)=>{t.x=Math.max(4,Math.min(bw()-TW-4,t.x));t.y=Math.max(TOP(),Math.min(bh()-TH-(free?4:BOTTOM()),t.y));};
const elOf=t=>board.querySelector(`.tile[data-id="${t.id}"]`);
const pos=(el,t)=>el.style.translate=`${t.x}px ${t.y}px`;   // translate 속성으로 위치 → scale 효과가 제자리에서 커지고 작아짐
function tileEl(t,anim){
  const el=document.createElement('div');
  el.className='tile '+(D[t.c].base?'base':'comp')+(anim?' '+anim:'');
  el.dataset.id=t.id;el.style.zIndex=++Z;
  el.innerHTML=`<span class="g">${t.c}</span><span class="k">${ko(t.c)}</span>`;
  pos(el,t);bindTile(el,t);board.appendChild(el);
  if(anim)setTimeout(()=>el.classList.remove(anim),500);
  return el;
}
// 타일이 해방 알약 밑에 있으면 알약을 흐리게
function pillCheck(){const pl=$('#nextPill');if(!pl)return;const r=pl.getBoundingClientRect();
  pl.classList.toggle('faded',[...board.querySelectorAll('.tile')].some(t=>{const q=t.getBoundingClientRect();return q.right>r.left&&q.left<r.right&&q.bottom>r.top&&q.top<r.bottom;}));}
function renderBoard(){board.querySelectorAll('.tile').forEach(e=>e.remove());S.tiles.forEach(t=>{clampT(t);tileEl(t);});updateEmpty();}
function updateEmpty(){   // 보드가 비면 가운데 큰 안내를 ＋ 버튼 안내로 바꿈
  const h=$('#boardHint'),e=!S.tiles.length;$('#emptyHint').innerHTML='';h.classList.toggle('empty',e);
  h.innerHTML=e?'<span class="big"><b class="pl">+</b> 눌러 한자 쓰기</span><span class="sub">아래 버튼으로 한자를 써서 꺼내 보세요</span>'
              :'<span class="big">끌어서 겹치면 합성</span><span class="sub">붙이는 방향이 중요해요 · 길게 누르면 복사</span>';}
function addTile(c,x,y,anim='pop'){
  const t={id:seq++,c,x:x??(bw()/2-TW/2+(Math.random()*120-60)),y:y??(bh()*0.42+(Math.random()*100-50))};
  clampT(t);S.tiles.push(t);tileEl(t,anim);updateEmpty();save();return t;
}
function removeTile(t){S.tiles=S.tiles.filter(x=>x!==t);const el=elOf(t);el&&el.remove();updateEmpty();}
// 합칠 대상: 겹치거나(중심 48px 안), 옆·위아래로 면이 맞닿을 만큼 가까운 카드(맞닿음 = near)
function nearest(t,skip){
  let best=null,bd=1e9;
  for(const o of S.tiles){if(o===t||o===skip)continue;const dx=Math.abs(o.x-t.x),dy=Math.abs(o.y-t.y),d=Math.hypot(dx,dy);
    const ok=d<48||(dx<TW+18&&dy<TH*0.6)||(dy<TH+18&&dx<TW*0.6);
    if(ok&&d<bd){bd=d;best=o;}}
  return best;
}
const isNear=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y)>=48;
// 대상 카드(b)의 d쪽 면에 딱 붙는 자리 (2px 겹쳐서 이음새가 안 보이게)
const snapPos=(b,d)=>({L:{x:b.x-TW+2,y:b.y},R:{x:b.x+TW-2,y:b.y},T:{x:b.x,y:b.y-TH+2},B:{x:b.x,y:b.y+TH-2}})[d]||{x:b.x,y:b.y};
const overlap=(a,b)=>{const p=a.getBoundingClientRect(),q=b.getBoundingClientRect();const ix=Math.min(p.right,q.right)-Math.max(p.left,q.left),iy=Math.min(p.bottom,q.bottom)-Math.max(p.top,q.top);return ix>p.width*.45&&iy>p.height*.45;};
const inRect=(el,x,y)=>{const r=el.getBoundingClientRect();return x>=r.left-6&&x<=r.right+6&&y>=r.top-6&&y<=r.bottom+6;};
// 찰싹 붙기 상수: 놓친 뒤에도 STICK px까지는 버팀, 바깥쪽으로 당길 땐 OUT, 안쪽으로 밀 땐 IN, 옆으로는 SIDE 만큼만 따라옴
const GOO={STICK:50,OUT:.3,IN:.12,SIDE:.2};
const OUTV={L:[-1,0],R:[1,0],T:[0,-1],B:[0,1]};
function bindTile(el,t){
  el.addEventListener('pointerdown',e=>{e.preventDefault();dragTile(el,t,e.pointerId,e.clientX,e.clientY,null);});
}
// 끌기 한 번. src가 있으면 '꾹 눌러 복사'로 막 생긴 복사본: 손을 안 떼고 그대로 끌고 감(원본 위에서는 합치지 않음)
function dragTile(el,t,pid,px,py,src){
    try{el.setPointerCapture(pid);}catch(_){}
    const r=board.getBoundingClientRect(),ox=px-r.left-t.x,oy=py-r.top-t.y,sx=px,sy=py;
    let moved=false,target=null,overTrash=false,dup=false,gT=null,gD=null,raf=0,relax=false,skip=src;
    let cx=t.x,cy=t.y,vx=0,vy=0,sq=0,vs=0,tox=0,toy=0,tvx=0,tvy=0,wob=null;   // 끄는 카드 위치·속도, 눌림, 대상 카드 밀림
    const goo=$('#goo'),gD_=$('#gooD'),gT_=$('#gooT'),gB_=$('#gooB');
    const glue=(tg,d)=>{const te=elOf(tg);if(!te)return;gT=tg;gD=d;
      if(wob&&wob.t===tg){wob.el.style.scale='';wob=null;}
      if(d==='C'){el.classList.add('glued','into');te.classList.add('glued','absorb');}   // 가운데: 안으로 빨려 들어가는 느낌
      else{goo.style.zIndex=++Z;te.style.zIndex=++Z;el.style.zIndex=++Z;
        el.classList.add('gooed');te.classList.add('gooed');goo.classList.add('on');
        const o=OUTV[d];tvx=-o[0]*3.2;tvy=-o[1]*3.2;vs=.055;}   // 부딪힌 쪽으로 살짝 밀리고 둘 다 눌림
      haptic('LIGHT');};
    const unglue=(peel)=>{if(!gT)return;const te=elOf(gT);
      if(te){te.classList.remove('glued','absorb','gooed');
        if(peel&&gD!=='C'){const o=OUTV[gD];wob={t:gT,el:te,x:tox,y:toy,vx:o[0]*3,vy:o[1]*3};}   // 떼어 낼 때 끌려왔다 돌아감
        else{te.style.scale='';pos(te,gT);}}
      el.classList.remove('glued','into','gooed');el.style.scale='';goo.classList.remove('on');
      gT=null;gD=null;tox=toy=tvx=tvy=sq=vs=0;relax=true;};
    const goal=()=>{if(!gT)return[t.x,t.y];
      if(gD==='C')return[gT.x+(t.x-gT.x)*.5,gT.y+(t.y-gT.y)*.5];
      const s=snapPos(gT,gD),o=OUTV[gD],dx=t.x-s.x,dy=t.y-s.y,a=dx*o[0]+dy*o[1],px=dx-a*o[0],py=dy-a*o[1],k=a<0?GOO.IN:GOO.OUT;
      return[s.x+o[0]*a*k+px*GOO.SIDE,s.y+o[1]*a*k+py*GOO.SIDE];};
    const rr=(n,x,y,w,h,sx_,sy_)=>{n.setAttribute('x',x);n.setAttribute('y',y);n.setAttribute('width',Math.max(0,w));n.setAttribute('height',Math.max(0,h));
      n.setAttribute('transform',`translate(${x+w/2} ${y+h/2}) scale(${sx_} ${sy_}) translate(${-x-w/2} ${-y-h/2})`);};
    const step=()=>{   // 한 프레임: 스프링 계산 → 카드·끈적이 그리기. 아직 움직이는 중이면 true
      const [gx,gy]=goal();
      if(!gT&&!relax){cx=gx;cy=gy;vx=vy=0;}
      else{const k=gT?.3:.38,dmp=gT?.62:.55;vx=vx*dmp+(gx-cx)*k;vy=vy*dmp+(gy-cy)*k;cx+=vx;cy+=vy;
        if(!gT&&Math.hypot(gx-cx,gy-cy)<.6&&Math.hypot(vx,vy)<.6){relax=false;cx=gx;cy=gy;}}
      el.style.translate=`${cx}px ${cy}px`;
      let busy=relax||(gT&&(Math.hypot(gx-cx,gy-cy)>.3||Math.hypot(vx,vy)>.3));
      if(wob){wob.vx=wob.vx*.7-wob.x*.3;wob.vy=wob.vy*.7-wob.y*.3;wob.x+=wob.vx;wob.y+=wob.vy;
        wob.el.style.translate=`${wob.t.x+wob.x}px ${wob.t.y+wob.y}px`;
        if(Math.hypot(wob.x,wob.y,wob.vx,wob.vy)<.15){pos(wob.el,wob.t);wob=null;}else busy=true;}
      if(gT&&gD!=='C'){const te=elOf(gT);
        tvx=tvx*.68-tox*.3;tvy=tvy*.68-toy*.3;tox+=tvx;toy+=tvy;vs=vs*.7-sq*.3;sq+=vs;
        const hz=gD==='L'||gD==='R',ax=hz?1-sq:1+sq*.6,ay=hz?1+sq*.6:1-sq,tx=gT.x+tox,ty=gT.y+toy;
        if(te){te.style.translate=`${tx}px ${ty}px`;te.style.scale=`${ax} ${ay}`;}el.style.scale=`${ax} ${ay}`;
        rr(gT_,tx+1.5,ty+1.5,TW-3,TH-3,ax,ay);rr(gD_,cx+1.5,cy+1.5,TW-3,TH-3,ax,ay);
        // 두 카드 사이 '목': 벌어질수록 가늘어짐(엿가락)
        let gap,bx,by,bw,bh;
        if(hz){const lx=gD==='L'?cx+TW:tx+TW,rx2=gD==='L'?tx:cx;gap=rx2-lx;const f=Math.min(1,Math.max(0,gap/14)),th=TH*(.72-.54*f);
          bx=lx-14;bw=gap+28;by=(cy+ty)/2+TH/2-th/2;bh=th;}
        else{const ty1=gD==='T'?cy+TH:ty+TH,by2=gD==='T'?ty:cy;gap=by2-ty1;const f=Math.min(1,Math.max(0,gap/14)),th=TW*(.72-.54*f);
          by=ty1-14;bh=gap+28;bx=(cx+tx)/2+TW/2-th/2;bw=th;}
        gB_.setAttribute('rx',Math.min(bw,bh)/2);rr(gB_,bx,by,bw,bh,1,1);
        if(Math.abs(sq)>.002||Math.abs(vs)>.002||Math.hypot(tox,toy,tvx,tvy)>.15)busy=true;}
      return busy;};
    const loop=()=>{raf=0;if(step())raf=requestAnimationFrame(loop);};
    const kick=()=>{if(!raf)loop();};
    el.style.zIndex=++Z;el.classList.add('drag');
    let lx=px,ly=py;
    const detach=()=>{el.removeEventListener('pointermove',move);el.removeEventListener('pointerup',up);el.removeEventListener('pointercancel',up);};
    const lp=src?0:setTimeout(()=>{if(moved)return;dup=true;haptic('MEDIUM');
      detach();el.classList.remove('drag');
      const c=addTile(t.c,t.x,t.y);   // 같은 자리에 복사본 → 손가락을 따라감
      toast(`<span class="hzf">${t.c}</span> 복사!`);
      const ce=elOf(c);ce&&dragTile(ce,c,pid,lx,ly,t);},520);
    const move=ev=>{
      if(ev.pointerId!==pid)return;
      lx=ev.clientX;ly=ev.clientY;
      if(!moved&&!src&&Math.hypot(ev.clientX-sx,ev.clientY-sy)<7)return;
      if(dup)return;
      if(!moved)mateOn(t);
      moved=true;clearTimeout(lp);$('#trash').classList.add('on');document.body.classList.add('dragging');
      t.x=ev.clientX-r.left-ox;t.y=ev.clientY-r.top-oy;clampT(t,true);pillCheck();
      if(skip&&(Math.abs(t.x-skip.x)>=TW*.8||Math.abs(t.y-skip.y)>=TH*.8))skip=null;   // 원본에서 벗어나면 그때부터 원본과도 합칠 수 있음
      let nt=nearest(t,skip),d=nt?relDir(t,nt):null;
      if(gT&&gD!=='C'&&(!nt||nt===gT)&&d!=='C'){const s=snapPos(gT,gD);if(Math.hypot(t.x-s.x,t.y-s.y)<GOO.STICK){nt=gT;d=gD;}}   // 붙은 뒤엔 조금 멀어져도 버팀
      target=nt;
      if(target!==gT||d!==gD){unglue(true);if(target)glue(target,d);}
      kick();
      overTrash=inRect($('#trash'),ev.clientX,ev.clientY)||overlap($('#trash'),el);$('#trash').classList.toggle('hot',overTrash);el.classList.toggle('overTrash',overTrash);
    };
    const up=ev=>{
      if(ev.pointerId!==pid)return;
      detach();mateOff();
      clearTimeout(lp);el.classList.remove('drag','overTrash');$('#trash').classList.remove('on','hot');document.body.classList.remove('dragging');
      if(raf){cancelAnimationFrame(raf);raf=0;}
      const gd=gD;unglue(false);relax=false;if(wob){wob.el.style.scale='';pos(wob.el,wob.t);wob=null;}
      setTimeout(pillCheck,320);
      if(dup){save();return;}
      if(src&&(!moved||skip)){const d=relDir(t,src);bounceOff(t,src,d==='C'?'R':d);save();return;}   // 복사본을 원본 위에 두고 떼면 옆으로 비켜 줌
      if(!moved){if(ev.type==='pointerup')openDetail(t.c,true);return;}
      if(overTrash){removeTile(t);haptic('LIGHT');save();return;}
      if(target){const rel=gd||relDir(t,target);
        if(rel!=='C'){const sp=snapPos(target,rel);t.x=sp.x;t.y=sp.y;}   // 붙인 자리에 가지런히 남김(합성 안 될 때)
        pos(el,t);merge(t,target,rel,rel!=='C');}
      else{pos(el,t);const oy=t.y;clampT(t);if(t.y!==oy){el.classList.add('glide');pos(el,t);setTimeout(()=>el.classList.remove('glide'),300);}}   // 버튼 영역에 놓으면 살짝 위로
      save();
    };
    el.addEventListener('pointermove',move);el.addEventListener('pointerup',up);el.addEventListener('pointercancel',up);
}
function burst(x,y){
  for(let i=0;i<12;i++){const b=document.createElement('div');b.className='burst';const a=i/12*Math.PI*2,d=50+Math.random()*30;
    b.style.left=x+'px';b.style.top=y+'px';b.style.setProperty('--dx',Math.cos(a)*d+'px');b.style.setProperty('--dy',Math.sin(a)*d+'px');
    b.style.background=i%2?'var(--gold)':'var(--seal)';board.appendChild(b);setTimeout(()=>b.remove(),650);}
}
// ── 합성 방향: 끌어온 카드(a)가 대상(b)의 어느 쪽에 놓였는지 ───────────
const relDir=(a,b)=>{const dx=a.x-b.x,dy=a.y-b.y;if(Math.max(Math.abs(dx),Math.abs(dy))<TW*0.28)return'C';return Math.abs(dx)>=Math.abs(dy)?(dx<0?'L':'R'):(dy<0?'T':'B');};
const DIRKO={L:'왼쪽',R:'오른쪽',T:'위',B:'아래',O:'바깥(감싸게)',I:'안쪽'};
function reqOf(c,part){const P=POS[c],x=D[c];if(!P||!x)return'';return x.p[0]===x.p[1]?P[0]+P[1]:(x.p[0]===part?P[0]:P[1]);}
function fitDir(c,part,rel){const q=reqOf(c,part);if(!q)return'any';if(rel==='C')return/[OI]/.test(q)?'yes':'center';return q.includes(rel)?'yes':'no';}
// 헷갈리는 부품(土↔士, 八↔儿, 日↔冃)을 잘못 쓴 것 같으면 짚어 줌. 만들어질 글자는 안 밝힘
const LOOK={'土':['士'],'士':['土'],'八':['儿'],'儿':['八'],'日':['冃'],'冃':['日']};
function lookalike(a,b,rel){
  for(const [x,y,swap] of [[a.c,b.c,'a'],[b.c,a.c,'b']])for(const alt of (LOOK[x]||[])){
    const L=RECIPES[pkey(alt,y)]||[];if(!L.length)continue;
    const part=swap==='a'?alt:a.c,fit=L.some(c=>['yes','any'].includes(fitDir(c,part,rel||'C')));
    if(fit&&D[alt])return `헷갈리는 부품이에요! <span class="hzf">${x}</span>(${ko(x)}) 대신 <span class="hzf">${alt}</span>(${ko(alt)})${josa(alt,'을','를')} 쓰면 합쳐져요`;}
  return '';
}
// 짝 카드 반짝이기(설정에서 끌 수 있음): 카드를 집으면 합칠 수 있는 카드가 반짝, 아직 못 만든 새 한자가 나오는 짝은 ✨
const MATE={on:(()=>{try{return localStorage.getItem('hm_mate')!=='0';}catch(e){return true;}})()};
function mateOn(t){if(!MATE.on)return;
  for(const o of S.tiles){if(o===t)continue;const r=RECIPES[pkey(t.c,o.c)];if(!r||!r.length)continue;
    const e=elOf(o);if(!e)continue;e.classList.add('mate');if(r.some(c=>!S.owned.includes(c)))e.classList.add('mateNew');}}
function mateOff(){board.querySelectorAll('.tile.mate').forEach(e=>e.classList.remove('mate','mateNew'));}
// 합성 안 될 때: 대상 카드의 d쪽으로 살짝 떨어지게 튕겨 냄(대상 카드는 반대로 움찔)
function bounceOff(a,b,d){
  const o=OUTV[d]||OUTV.R,GAP=20,ea=elOf(a),eb=elOf(b),x0=a.x,y0=a.y;
  const put=o=>{if(o[0])a.x=b.x+o[0]*(TW+GAP);else a.y=b.y+o[1]*(TH+GAP);clampT(a);};
  put(o);if(Math.abs(a.x-b.x)<TW&&Math.abs(a.y-b.y)<TH)put([-o[0],-o[1]]);   // 보드 끝이라 못 가면 반대쪽으로
  if(ea){ea.classList.remove('glide');pos(ea,a);
    const L=Math.hypot(a.x-x0,a.y-y0)||1,ux=(a.x-x0)/L,uy=(a.y-y0)/L,at=k=>({translate:`${a.x+ux*k}px ${a.y+uy*k}px`});
    if(ea.animate)ea.animate([{translate:`${x0}px ${y0}px`,easing:'cubic-bezier(.15,.8,.3,1)'},{...at(12),offset:.4,easing:'ease-in-out'},{...at(-3),offset:.72,easing:'ease-out'},at(0)],{duration:420});}   // 휙 튕겨 나갔다 살짝 돌아와 멈춤
  if(eb&&eb.animate)eb.animate([{transform:'none'},{transform:`translate(${-o[0]*6}px,${-o[1]*6}px)`},{transform:'none'}],{duration:300,easing:'ease-out'});
}
function merge(a,b,rel,near){
  const opts=RECIPES[pkey(a.c,b.c)]||[];
  if(near){   // 맞닿게만 놓았을 때: 그 방향으로 합쳐지는 게 있으면 합성, 아니면 그냥 그 자리에 둠(정리하려고 붙여 둔 것일 수 있음)
    const ok=opts.filter(c=>['yes','any'].includes(fitDir(c,a.c,rel)));
    if(ok.length){ok.length>1?pickMerge(a,b,ok):doMerge(a,b,ok[0]);return;}
    bounceOff(a,b,rel);   // 살짝 튕겨 내고 이유는 알려 줌
    if(opts.length){const where=[...new Set(opts.flatMap(c=>[...reqOf(c,a.c)].map(k=>DIRKO[k])).filter(Boolean))].join(' 또는 ');
      const lk=lookalike(a,b,rel);toast(`이 방향으로는 안 돼요. <span class="hzf">${a.c}</span>${josa(a.c,'을','를')} <span class="hzf">${b.c}</span>의 <b>${where}</b>에 붙여 보세요`+(lk?`<br>${lk}`:''));return;}
    const lk=lookalike(a,b,rel);if(lk){toast(lk);return;}
    toast(`<span class="hzf">${a.c}</span> + <span class="hzf">${b.c}</span> 는 합쳐지지 않아요`);return;
  }
  if(rel&&opts.length){
    const f=opts.map(c=>fitDir(c,a.c,rel)),yes=opts.filter((c,i)=>f[i]==='yes'),any=opts.filter((c,i)=>f[i]==='any');
    const go=L=>L.length>1?pickMerge(a,b,L):doMerge(a,b,L[0]);
    if(yes.length)return go(yes);
    if(any.length)return go(any);
    if(rel==='C')return go(opts);                       // 정중앙에 겹치면 방향을 안 따짐
    // 방향이 틀림: 튕겨 내고 어느 쪽에 붙이는지 알려 줌(글자는 안 밝힘)
    bounceOff(a,b,rel);haptic('LIGHT');
    const where=[...new Set(opts.flatMap(c=>[...reqOf(c,a.c)].map(k=>DIRKO[k])).filter(Boolean))].join(' 또는 ');
    const lk=lookalike(a,b,rel);toast(`방향이 달라요! <span class="hzf">${a.c}</span>${josa(a.c,'을','를')} <span class="hzf">${b.c}</span>의 <b>${where}</b>에 붙여 보세요`+(lk?`<br>${lk}`:''));
    return;
  }
  if(opts.length>1){pickMerge(a,b,opts);return;}
  const res=opts[0];
  if(!res){
    const d=relDir(a,b);bounceOff(a,b,d==='C'?'R':d);
    haptic('LIGHT');toast(lookalike(a,b,rel)||`<span class="hzf">${a.c}</span> + <span class="hzf">${b.c}</span> 는 합쳐지지 않아요`);
    return;
  }
  doMerge(a,b,res);
}
// 같은 재료로 만들 수 있는 글자가 둘 이상이면: 어느 글자를 만들지 고르게 해서 '붙는 자리'를 배우게 함
function pickMerge(a,b,opts){
  const card=c=>`<button class="pkc" data-c="${c}"><span class="g">${c}</span><span class="k">${ko(c)}</span>${D[c].pick?`<span class="h">${D[c].pick}</span>`:''}${S.owned.includes(c)?'':'<span class="nw">NEW</span>'}</button>`;
  const d=openDlg(`<div class="dlg pick"><div class="dlg-h"><b>어느 글자를 만들까요?</b><button class="xbtn" aria-label="닫기">✕</button></div>
    <p class="pq"><span class="hzf">${a.c}</span> + <span class="hzf">${b.c}</span>로 만들 수 있는 글자가 ${opts.length}개예요.<br>부품이 <b>어디에 붙는지</b> 잘 보고 골라 보세요.</p>
    <div class="pks">${opts.map(card).join('')}</div></div>`);
  d.querySelector('.xbtn').onclick=closeDlg;
  d.querySelectorAll('.pkc').forEach(x=>x.onclick=()=>{closeDlg();if(S.tiles.includes(a)&&S.tiles.includes(b))doMerge(a,b,x.dataset.c);});
}
function doMerge(a,b,res){
  const x=b.x,y=b.y;removeTile(a);removeTile(b);
  addTile(res,x,y);burst(x+TW/2,y+TH/2);haptic('HEAVY');
  document.dispatchEvent(new CustomEvent('hm:merge',{detail:res}));
  const isNew=!S.owned.includes(res);
  if(isNew){S.owned.push(res);hintOnNew(res);const newly=syncStages();updateCount();save();
    setTimeout(()=>openDetail(res,false,true,newly.length?()=>setTimeout(()=>showUnlock(newly),250):null),420);}
  else toast(`<span class="hzf">${a.c}</span> + <span class="hzf">${b.c}</span> = <span class="hzf">${res}</span> ${ko(res)}`);
}
/* ── 힌트: 막혔을 때 지금 가진 글자로 만들 수 있는 한자를 단계적으로 ───────
   1단계 뜻 + 부품 하나 → 2단계 부품 둘 → 보드에 꺼내기
   힌트 1개 = 글자 하나(2단계·꺼내기는 추가 비용 없음). 새 한자 3자마다 1개 충전, 최대 3개 */
const HINT_MAX=3,HINT_EVERY=3;
const josa=(c,a,b)=>{const k=D[c].eum.charCodeAt(0)-0xAC00;return k>=0&&k<11172&&k%28?a:b;};
const hintable=()=>COMP.filter(x=>!S.owned.includes(x.c)&&x.p.every(p=>S.owned.includes(p)));
const canMake=c=>!D[c].base&&D[c].p.every(p=>S.owned.includes(p));
// 먼저 알려 주는 부품: 형성자는 뜻 부분(소리 부분이 아닌 쪽), 아니면 첫 부품
const freePart=c=>{const x=D[c];return x.s&&x.p.includes(x.s)?x.p.find(p=>p!==x.s)||x.p[0]:x.p[0];};
function hintPick(){
  const L=hintable();if(!L.length)return null;
  const lo=Math.min(...L.map(x=>cstage(x.c))),pool=L.filter(x=>cstage(x.c)===lo);   // 지금 단계에 가까운 것부터
  return pool[Math.floor(Math.random()*Math.min(pool.length,6))].c;
}
function hintOnNew(c){
  let done=false,got=false;
  if(S.hint&&S.hint.c===c){S.hint=null;done=true;}
  if(S.hintN<HINT_MAX&&++S.hintProg>=HINT_EVERY){S.hintN++;S.hintProg=0;got=true;}
  if(got)hintNote('힌트 1개가 생겼어요!',`${done?'힌트 글자도 완성! · ':''}남은 힌트 ${S.hintN}/${HINT_MAX}`);
  else if(done)hintNote('힌트 글자를 만들었어요!',`남은 힌트 ${S.hintN}/${HINT_MAX}`,false);
  if(S.hintN>=HINT_MAX)S.hintProg=0;
  hintBadge();
}
// 위에서 내려오는 힌트 알림: 새 한자 해설·해방 창이 닫힌 뒤에 보여 줌, 누르면 힌트 열기
let hnT=null,hnW=null;
function hintNote(title,sub,act=true){
  clearInterval(hnW);const t0=Date.now();
  hnW=setInterval(()=>{if($('#veil').classList.contains('on')&&Date.now()-t0<60000)return;if(Date.now()-t0<600)return;clearInterval(hnW);
    const n=$('#hintNote');n.innerHTML=`<span class="bulb">💡</span><span><b>${title}</b><small>${sub}</small></span>${act?'<span class="go">힌트 보기</span>':''}`;
    n.onclick=()=>{n.classList.remove('on');if(act)openHint();};
    n.classList.add('on');haptic('LIGHT');clearTimeout(hnT);hnT=setTimeout(()=>n.classList.remove('on'),4200);},250);
}
function hintBadge(){const b=$('#hintBtn');b.querySelector('.n').textContent=S.hintN;b.classList.toggle('zero',!S.hintN&&!S.hint);b.classList.toggle('has',!!S.hint);}
function hintMeta(){return S.hintN>=HINT_MAX?`남은 힌트 ${S.hintN}/${HINT_MAX}`:`남은 힌트 ${S.hintN}/${HINT_MAX} · 새 한자 ${HINT_EVERY-S.hintProg}자 더 만들면 1개 충전`;}
function openHint(){
  if(S.hint&&(S.owned.includes(S.hint.c)||!D[S.hint.c]))S.hint=null;
  const card=(c,q)=>q?`<div class="hc q"><b>？</b><small>${q===true?'':q}</small></div>`:`<div class="hc"><b>${c}</b><small>${ko(c)}</small></div>`;
  const head=`<div class="dlg-h"><b>💡 힌트</b><button class="xbtn" aria-label="닫기">✕</button></div>`;
  let body;
  if(!S.hint){
    const L=hintable();
    if(!L.length)body=`<div class="say">지금 가진 글자로 만들 수 있는 한자를<br><b>모두 모았어요!</b> 🎉</div>
      <div class="meta">${STAGES[S.stage+1]?`${S.stage+1}단계를 해방하면 새 부수가 생겨요.`:'모든 단계를 해방했어요.'}</div>`;
    else if(!S.hintN)body=`<div class="say">힌트를 다 썼어요.</div><div class="meta">새 한자를 ${HINT_EVERY-S.hintProg}자 더 만들면 1개 충전돼요.<br>지금 가진 글자로 만들 수 있는 한자가 <b>${L.length}자</b> 있어요.</div>`;
    else body=`<div class="say">지금 가진 글자로 만들 수 있는 한자가<br><b>${L.length}자</b> 남아 있어요.</div><div class="meta">${hintMeta()}</div>
      <div class="col"><button class="primary use">힌트 1개 쓰기</button></div>`;
  }else{
    const x=D[S.hint.c],lv=S.hint.lv,mp=freePart(S.hint.c),op=x.p[0]===mp?x.p[1]:x.p[0];
    body=`<div class="eq">${card(mp)}<span class="op">+</span>${lv>=2?card(op):card('',true)}<span class="op">=</span>${card('',`${x.hun} ？`)}</div>
      <div class="say">${lv>=2?`<span class="hzf">${mp}</span>${josa(mp,'과','와')} <span class="hzf">${op}</span>${josa(op,'을','를')} 겹쳐 보세요.${reqOf(S.hint.c,op)?`<br><span class="hzf">${op}</span>${josa(op,'을','를')} <span class="hzf">${mp}</span>의 <b>${DIRKO[reqOf(S.hint.c,op)[0]]}</b>에 붙여요.`:''}`
        :`뜻이 <b>'${x.hun}'</b>인 글자예요.<br><span class="hzf">${mp}</span>${josa(mp,'이','가')} 들어가요. 나머지 하나는 뭘까요?`}</div>
      <div class="meta">${hintMeta()}</div>
      <div class="col">${lv<2?`<button class="primary more">하나 더 알려 주기</button>`:`<button class="primary spawn">두 글자 보드에 꺼내기</button>`}
        <button class="lnk swap">${S.hintN?'다른 글자로 바꾸기 (힌트 1개)':''}</button></div>`;
  }
  const d=openDlg(`<div class="dlg hint">${head}${body}</div>`);
  d.querySelector('.xbtn').onclick=closeDlg;
  const q=k=>d.querySelector(k);
  q('.use')&&(q('.use').onclick=()=>{const c=hintPick();if(!c)return;S.hintN--;S.hint={c,lv:1};save();hintBadge();openHint();});
  q('.more')&&(q('.more').onclick=()=>{S.hint.lv=2;save();openHint();});
  q('.spawn')&&(q('.spawn').onclick=()=>{const x=D[S.hint.c],cx=bw()/2,y=Math.max(TOP()+40,bh()*0.3);
    // 이미 보드에 있는 부품은 그대로 두고, 없는 부품만 그 옆 빈자리에 꺼냄
    const same=x.p[0]===x.p[1],have=same?S.tiles.filter(t=>t.c===x.p[0]).slice(0,2):x.p.map(p=>S.tiles.find(t=>t.c===p)).filter(Boolean);
    const need=same?2-have.length:x.p.filter(p=>!S.tiles.some(t=>t.c===p)).length,miss=same?Array(need).fill(x.p[0]):x.p.filter(p=>!S.tiles.some(t=>t.c===p));
    const free=(px,py)=>px>=4&&px<=bw()-TW-4&&py>=TOP()&&py<=bh()-TH-BOTTOM()&&!S.tiles.some(t=>Math.abs(t.x-px)<TW+6&&Math.abs(t.y-py)<TH+6);
    miss.forEach((p,i)=>{let px=cx+(i?26:-TW-26),py=y+i*8;const a=have[0]||S.tiles.find(t=>t.c===miss[0]&&i);
      if(a){const q=(reqOf(S.hint.c,p)||'R')[0],side={L:[a.x-TW-20,a.y],R:[a.x+TW+20,a.y],T:[a.x,a.y-TH-16],B:[a.x,a.y+TH+16],O:[a.x+TW+20,a.y],I:[a.x+TW+20,a.y]}[q]||[a.x+TW+20,a.y];
        const C=[side,[a.x+TW+20,a.y],[a.x-TW-20,a.y],[a.x,a.y+TH+16],[a.x,a.y-TH-16]].find(([u,v])=>free(u,v));if(C)[px,py]=C;}
      const nt=addTile(p,px,py);if(!have.length)have.push(nt);});
    closeDlg();$('#book').classList.remove('on');toast(`<span class="hzf">${x.p[0]}</span>${josa(x.p[0],'을','를')} <span class="hzf">${x.p[1]}</span> 위로 끌어 겹쳐 보세요`);});
  const sw=q('.swap');if(sw){if(!S.hintN)sw.remove();else sw.onclick=()=>{const old=S.hint.c;let c=hintPick(),k=0;while(c===old&&k++<8)c=hintPick();if(!c||c===old){toast('바꿀 다른 글자가 없어요');return;}S.hintN--;S.hint={c,lv:1};save();hintBadge();openHint();};}
}
$('#hintBtn').onclick=openHint;
$('#noteFab').onclick=()=>NOTE.openList();
/* ======================================================================
   나만의 단어장 (2026-12-02)
   · 주제별로 여러 개 만들 수 있음(이름 붙이기) · S.notes=[{id,name,cs:[]}]
   · 도감 상세(만든 글자만)에서 「📒 단어장에 담기」→ 어느 단어장에 담을지 고름(여러 곳 가능)
   · 단어장 안에서 공부 방식을 고름: 📋 목록 / 🃏 가리고 맞히기 / ✍️ 써 보기
   ====================================================================== */
const NOTE=(()=>{
  // 단어장은 팝업 대신 '새 화면'(오른쪽에서 밀려 들어오는 전체 화면)으로 — 안의 화면들은 이 페이지 안에서 바뀜
  const GL={openDlg:window.openDlg,closeDlg:window.closeDlg};
  const PAGE=(()=>{let el=null,inn=null;
    const ensure=()=>{if(el)return;el=document.createElement('div');el.id='notesPage';el.className='npg';el.innerHTML='<div class="npgIn"></div>';document.body.appendChild(el);inn=el.firstChild;};
    function show(html){ensure();const first=!el.classList.contains('on');inn.innerHTML=html;inn.scrollTop=0;const d=inn.firstElementChild;
      if(first)requestAnimationFrame(()=>requestAnimationFrame(()=>el.classList.add('on')));else d.classList.add('npgSwap');
      return d;}
    function close(){if(!el||!el.classList.contains('on'))return;el.classList.remove('on');setTimeout(()=>{if(!el.classList.contains('on'))inn.innerHTML='';},300);}
    return{show,close,isOpen:()=>!!el&&el.classList.contains('on')};})();
  const openDlg=html=>PAGE.show(html),closeDlg=()=>PAGE.close();
  const list=()=>S.notes||(S.notes=[]);
  const byId=id=>list().find(n=>n.id===id);
  const esc=t=>String(t).replace(/[&<>"']/g,m=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
  const make=name=>{const n={id:'n'+Date.now().toString(36)+Math.random().toString(36).slice(2,5),name:name.trim().slice(0,20),cs:[]};list().push(n);save();return n;};
  const shuffle=a=>{a=[...a];for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]];}return a;};
  const rdLine=c=>{const x=D[c];return`音 ${x.on||'—'} · 訓 ${kunShow(x.kun)}`;};
  // 새 단어장 이름 입력 줄(창 안에서 바로)
  const newRow=ph=>`<div class="nNew"><input class="nName" maxlength="20" placeholder="${ph||'새 단어장 이름 (예: 자연, 몸, JLPT N4)'}" enterkeyhint="done"><button class="primary nMk">만들기</button></div>`;
  function bindNew(d,after){const i=d.querySelector('.nName'),b=d.querySelector('.nMk');if(!i)return;
    const go=()=>{const v=i.value.trim();if(!v){i.focus();return;}const n=make(v);after(n);};
    b.onclick=go;i.onkeydown=e=>{if(e.key==='Enter')go();};}

  // ── 저장 바텀시트 (YouTube '저장 위치'처럼) ───────────────────
  // 상세 창 ✕ 옆 저장 아이콘: 담긴 단어장이 있으면 채워진 모양 + 개수
  const ICO='<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true"><path d="M12 3v11m0 0-4.5-4.5M12 14l4.5-4.5M4.5 15.5v3a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2v-3" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  const MARK=on=>`<svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path d="M6.5 3.5h11a1 1 0 0 1 1 1V21l-6.5-4.6L5.5 21V4.5a1 1 0 0 1 1-1z" fill="${on?'currentColor':'none'}" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/></svg>`;
  function saveBtn(c){const k=list().filter(n=>n.cs.includes(c)).length;
    return`<button class="saveBtn ${k?'on':''}" aria-label="단어장에 저장">${ICO}${k?`<b>${k}</b>`:''}</button>`;}
  // 바텀시트 틀: 아래에서 올라오고, 손잡이·머리를 끌어내리거나 바깥을 누르면 내려감
  const SHEET=(()=>{
    let w=null,cb=null;
    function close(after){if(!w)return;const s=w.querySelector('.sheet');w.classList.remove('on');s.style.transform='';
      const ww=w;w=null;setTimeout(()=>ww.remove(),260);const f=after||cb;cb=null;f&&setTimeout(f,240);}   // 다 내려간 뒤 다음 화면
    function open(html,onClose){if(w)w.remove();cb=onClose||null;
      w=document.createElement('div');w.className='sheetW';
      w.innerHTML=`<div class="sheetBg"></div><div class="sheet" role="dialog"><div class="sheetGrab"><i></i></div>${html}</div>`;
      document.body.appendChild(w);requestAnimationFrame(()=>requestAnimationFrame(()=>w&&w.classList.add('on')));
      const s=w.querySelector('.sheet');w.querySelector('.sheetBg').onclick=()=>close();
      let y0=null,dy=0,t0=0,h0=0;   // 끌어내리면 닫힘(펼친 상태면 원래 높이로), 끌어올리면 화면 가득 펼침
      const down=e=>{if(e.target.closest('button,input'))return;y0=e.clientY;dy=0;t0=performance.now();h0=s.getBoundingClientRect().height;s.style.transition='none';try{e.currentTarget.setPointerCapture(e.pointerId);}catch(_){}};
      const move=e=>{if(y0==null)return;dy=e.clientY-y0;
        if(dy>=0){s.style.height='';s.style.maxHeight='';s.style.transform=`translateY(${dy}px)`;}
        else{s.style.transform='';const h=Math.min(innerHeight-24,h0-dy)+'px';s.style.height=h;s.style.maxHeight=h;}};
      const up=()=>{if(y0==null)return;y0=null;s.style.transition='';const v=dy/Math.max(1,performance.now()-t0);
        s.style.height='';s.style.maxHeight='';s.style.transform='';
        if(dy<-50||v<-.6)s.classList.add('full');
        else if(dy>90||v>.6){if(s.classList.contains('full'))s.classList.remove('full');else close();}};
      const head=s.querySelectorAll('.sheetGrab,.sheetH');head.forEach(h=>{h.addEventListener('pointerdown',down);h.addEventListener('pointermove',move);h.addEventListener('pointerup',up);h.addEventListener('pointercancel',up);});
      return s;}
    return{open,close};
  })();
  // 상세 창에서 저장 아이콘 → 저장 위치 시트. 줄을 누르면 담기/빼기, ＋는 시트를 내리고 새 단어장 화면으로
  function openSave(c,onChange){
    const rows=()=>{const L=list();return L.length?L.map(n=>{const on=n.cs.includes(c);
        return`<button class="sRow ${on?'on':''}" data-id="${n.id}"><span class="sThumb">${n.cs.slice(0,4).map(x=>`<i>${x}</i>`).join('')||'<i class="e">？</i>'}</span>
          <span class="sT"><b>${esc(n.name)}</b><small>${n.cs.length}자</small></span><span class="sMark">${MARK(on)}</span></button>`;}).join('')
      :'<p class="nEmpty">아직 단어장이 없어요.<br>오른쪽 위 <b>＋</b>로 주제를 정해 만들어 보세요.</p>';};
    const s=SHEET.open(`<div class="sheetH"><b>저장 위치</b><button class="sNew" aria-label="새 단어장 만들기">＋</button></div>
      <p class="sSub"><span class="hzf">${c}</span> ${ko(c)}</p><div class="sList">${rows()}</div>`);
    const bind=()=>s.querySelectorAll('.sRow').forEach(b=>b.onclick=()=>{const n=byId(b.dataset.id),k=n.cs.indexOf(c);
      if(k<0)n.cs.push(c);else n.cs.splice(k,1);save();haptic('LIGHT');s.querySelector('.sList').innerHTML=rows();bind();onChange&&onChange();
      toast(k<0?`<span class="hzf">${c}</span> → 📒 ${esc(n.name)}에 저장했어요`:`📒 ${esc(n.name)}에서 뺐어요`);});
    bind();
    s.querySelector('.sNew').onclick=()=>SHEET.close(()=>{GL.closeDlg();newNote(c,()=>{PAGE.close();openDetail(c);});});   // 시트가 내려간 뒤 새 화면으로
  }

  // ── 단어장 목록 ─────────────────────────────────────────────
  function openList(){
    const L=list();
    const d=openDlg(`<div class="dlg notes">
      <div class="dlg-h"><button class="nBack nClose" aria-label="뒤로">‹</button><b class="nTitle">나만의 단어장</b><button class="sNew" aria-label="새 단어장 만들기">＋</button></div>
      ${L.length?`<div class="nList">${L.map(n=>`<button class="nItem" data-id="${n.id}"><span class="nG">${n.cs.slice(0,4).map(c=>`<i>${c}</i>`).join('')||'<i class="e">？</i>'}</span>
        <span class="nT"><b>${esc(n.name)}</b><small>${n.cs.length}자${(k=>k?` · <em class="nDue">복습 ${k}</em>`:'')(n.cs.filter(c=>['f','w'].some(m=>{const o=srGet(c,m);return o&&o.d<=Date.now();})).length)}</small></span><span class="nA">›</span></button>`).join('')}</div>`
        :'<p class="nEmpty">주제를 정해서 단어장을 만들어 보세요.<br>오른쪽 위 <b>＋</b>를 누르면 가진 한자 중에서 골라 담을 수 있어요.</p>'}
    </div>`);
    d.querySelector('.nClose').onclick=closeDlg;   // 목록에서 뒤로 = 단어장 화면 닫기
    d.querySelectorAll('.nItem').forEach(b=>b.onclick=()=>openNote(b.dataset.id,'list'));   // 단어장은 항상 목록부터
    d.querySelector('.sNew').onclick=()=>newNote(null,null);
  }

  // ── 한자 고르기 칸(새 단어장·더 담기 공통) ─────────────────────
  function selPane(d,sel,onCount){
    const ord=Object.keys(D),all=[...S.owned].sort((a,b)=>cstage(a)-cstage(b)||(D[b].base?1:0)-(D[a].base?1:0)||ord.indexOf(a)-ord.indexOf(b));
    const grid=d.querySelector('.nSelGrid'),qi=d.querySelector('.nQ2'),qb=d.querySelector('.nSQ');
    const render=()=>{const q=qi.value.trim(),sr=q?bookSearch(q):null;qb.classList.toggle('has',!!q);
      const L=sr?all.filter(c=>sr.hits.has(c)).sort((a,b)=>sr.hits.get(a)-sr.hits.get(b)):all;
      grid.innerHTML=L.length?L.map(c=>`<button class="nSc ${sel.has(c)?'on':''}" data-c="${c}"><span class="g">${c}</span><span class="k">${ko(c)}</span><i>✓</i></button>`).join('')
        :`<p class="nEmpty">맞는 한자가 없어요</p>`;
      grid.querySelectorAll('.nSc').forEach(b=>b.onclick=()=>{const c=b.dataset.c;if(sel.has(c))sel.delete(c);else sel.add(c);b.classList.toggle('on');haptic('LIGHT');onCount();});};
    qi.oninput=render;qb.querySelector('.qx').onclick=()=>{qi.value='';render();qi.focus();};
    d.querySelector('.nAllOff').onclick=()=>{sel.clear();render();onCount();};
    render();onCount();return all;
  }
  const selHTML=n=>`<div class="bookS nSQ"><span class="qi">🔍</span><input class="nQ2" type="search" placeholder="한자 · 뜻 · 음 · ひらがな로 찾기" autocomplete="off" enterkeyhint="search"><button class="qx" aria-label="지우기">✕</button></div>
      <div class="nSelGrid"></div>
      <div class="nSelBar"><button class="ghost nAllOff">모두 풀기</button><button class="primary nPut"></button></div>`;

  // ── 새 단어장: 이름 + 가진 한자에서 여러 개 골라 담기 ─────────
  function newNote(pre,back){
    const sel=new Set(pre?[pre]:[]);
    const d=openDlg(`<div class="dlg notes nSel">
      <div class="dlg-h"><button class="nBack" aria-label="뒤로">‹</button><b class="nTitle">새 단어장</b><button class="xbtn" aria-label="닫기">✕</button></div>
      <input class="nName nNameBig" maxlength="20" placeholder="주제 (예: 자연, 몸, JLPT N4)" enterkeyhint="done">
      <p class="nSub">담을 한자를 눌러 고르세요 <small>(가진 한자 ${S.owned.length}자)</small></p>${selHTML()}</div>`);
    const nm=d.querySelector('.nName'),put=d.querySelector('.nPut');
    const count=()=>{put.textContent=sel.size?`만들고 ${sel.size}자 담기`:'만들기';};
    const all=selPane(d,sel,count);
    nm.onkeydown=e=>{if(e.key==='Enter')nm.blur();};
    const leave=()=>{if(back)back();else openList();};
    put.onclick=()=>{const v=nm.value.trim();if(!v){nm.focus();nm.classList.add('need');toast('단어장 이름을 적어 주세요');return;}
      const n=make(v);n.cs=all.filter(c=>sel.has(c));save();toast(`📒 ${esc(n.name)} 만들었어요${n.cs.length?` · ${n.cs.length}자`:''}`);
      if(back)back();else openNote(n.id,'list');};
    d.querySelector('.nBack').onclick=leave;d.querySelector('.xbtn').onclick=closeDlg;
    if(!pre)setTimeout(()=>nm.focus(),60);
  }

  // ── 있는 단어장에 더 담기/빼기 ───────────────────────────────
  function pickChars(id){
    const n=byId(id);if(!n)return openList();
    const sel=new Set(n.cs);
    const d=openDlg(`<div class="dlg notes nSel">
      <div class="dlg-h"><button class="nBack" aria-label="뒤로">‹</button><b class="nTitle">${esc(n.name)}</b><button class="xbtn" aria-label="닫기">✕</button></div>
      <p class="nSub">담을 한자를 눌러 고르세요 <small>(가진 한자 ${S.owned.length}자)</small></p>${selHTML()}</div>`);
    const put=d.querySelector('.nPut');
    const count=()=>{put.textContent=sel.size?`${sel.size}자 담기`:'담지 않고 나가기';};
    const all=selPane(d,sel,count);
    const done=()=>{n.cs=[...n.cs.filter(c=>sel.has(c)),...all.filter(c=>sel.has(c)&&!n.cs.includes(c))];save();
      if(sel.size)toast(`📒 ${esc(n.name)}에 ${sel.size}자`);openNote(n.id,'list');};
    put.onclick=done;d.querySelector('.nBack').onclick=done;d.querySelector('.xbtn').onclick=()=>{done();closeDlg();};
  }

  // ── 단어장 하나: 공부 방식 고르기 ───────────────────────────
  const MODES=[['list','📋 목록'],['flip','🃏 맞히기'],['write','✍️ 써 보기']];
  function openNote(id,mode){
    document.querySelectorAll('.nSelBar').forEach(x=>x.remove());
    const n=byId(id);if(!n)return openList();
    mode=mode||'list';n.mode=mode;save();
    const d=openDlg(`<div class="dlg notes">
      <div class="nTop"><div class="dlg-h"><button class="nBack" aria-label="단어장 목록">‹</button><b class="nTitle">${esc(n.name)} <small>${n.cs.length}자</small></b><button class="nGear" aria-label="단어장 설정">${GEAR}</button><button class="xbtn" aria-label="닫기">✕</button>${mode==='list'?'<button class="sNew nAdd" aria-label="한자 고르기">＋</button>':''}</div>
      <div class="bpSort nModes"${mode==='list'?'':' style="display:none"'}>${MODES.map(([k,l])=>`<button data-k="${k}" class="${k===mode?'on':''}">${l}</button>`).join('')}</div></div>
      <div class="nBody"></div></div>`);
    d.querySelector('.xbtn').onclick=mode==='list'?closeDlg:()=>openNote(id,'list');d.querySelector('.nBack').onclick=mode==='list'?openList:()=>openNote(id,'list');   // 시험 중엔 ‹ 없음 · ✕ = 시험 끝내고 이 단어장 목록으로
    if(mode!=='list')d.querySelector('.nBack').style.display='none';
    DLG_BACK=()=>d.querySelector('.nBack').click();   // 휴대폰 뒤로가기도 같은 순서로(시험 → 단어장 목록 → 단어장 고르기)
    d.querySelectorAll('.nModes button').forEach(b=>b.onclick=()=>openNote(id,b.dataset.k));
    d.querySelector('.nGear').onclick=()=>noteSettings(n,d);
    const add=d.querySelector('.nAdd');if(add)add.onclick=()=>pickChars(n.id);
    srBadges(d,n);   // 탭에 오늘 볼 글자 수
    const body=d.querySelector('.nBody');
    if(!n.cs.length&&mode!=='list'){body.innerHTML='<p class="nEmpty">아직 담은 한자가 없어요.<br><b>＋ 한자 고르기</b>로 담거나, 도감 상세 오른쪽 위 저장 아이콘을 눌러 보세요.</p>';return;}
    ({list:listMode,flip:flipMode,write:writeMode})[mode](n,body,d);
    return d;
  }

  // ── 간격 반복 (Anki 방식) ──────────────────────────────
  // 글자마다 공부 방식별 카드 2장: f = 뜻·읽기 맞히기, w = 손으로 쓰기  (S.srs[글자][f|w])
  // q 상태(0 새 · 1 학습 중 · 2 복습 · 3 다시 익히는 중) · s 학습 단계 · e 쉬움 계수 · i 복습 간격(일) · d 다음에 나올 시각 · l 잊은 횟수 · n 답한 횟수 · t 마지막으로 본 시각
  const SR_MIN=6e4,SR_DAY=864e5,SR_LEARN=[1,10],SR_RELEARN=[10],SR_AHEAD=20,SR_NEWDAY=20,   // 학습 단계(분) · 볼 카드가 없으면 20분 안에 나올 카드를 당겨서 · 하루 새 글자 기본 20자
    SR_MK={flip:'f',write:'w'},SR_GR=[[1,'다시'],[2,'어려움'],[3,'괜찮음'],[4,'쉬움']];
  const srDay=t=>{const x=new Date(t-4*36e5);x.setHours(4,0,0,0);return x.getTime();};   // 하루는 새벽 4시에 바뀜(Anki와 같음)
  const srGet=(c,m)=>{const o=S.srs&&S.srs[c]&&S.srs[c][m]||null;if(o&&o.q==null){o.q=o.r?2:3;o.s=0;}return o;};   // 이전 버전 기록도 이어받기
  function srNext(o,g,now){   // g: 1 다시 · 2 어려움 · 3 괜찮음 · 4 쉬움
    o=o?{...o}:{q:0,s:0,e:2.5,i:0,l:0,n:0};
    const mins=k=>{o.d=now+k*SR_MIN;},grad=i=>{o.q=2;o.s=0;o.i=Math.min(Math.max(1,Math.round(i)),3650);o.d=srDay(now)+o.i*SR_DAY;};
    if(o.q===2){   // 복습 카드
      if(g===1){o.l++;o.e=Math.max(1.3,o.e-.2);o.q=3;o.s=0;o.li=1;mins(SR_RELEARN[0]);}   // 잊음 → 10분 뒤에 다시 익히기
      else if(g===2){o.e=Math.max(1.3,o.e-.15);grad(Math.max(o.i+1,o.i*1.2));}
      else if(g===3)grad(Math.max(o.i+1,o.i*o.e));
      else{grad(Math.max(Math.round(Math.max(o.i+1,o.i*o.e))+1,o.i*o.e*1.3));o.e+=.15;}   // 쉬움은 괜찮음보다 항상 길게
    }else{   // 새 카드 · 학습 중 · 다시 익히는 중 → 분 단위 단계(1분 → 10분)를 지나면 하루 간격으로 졸업
      const L=o.q===3?SR_RELEARN:SR_LEARN;if(o.q===0)o.q=1;
      if(g===1){o.s=0;mins(L[0]);}
      else if(g===2)mins(o.s===0&&L.length>1?(L[0]+L[1])/2:L[o.s]);
      else if(g===3){if(o.s+1<L.length){o.s++;mins(L[o.s]);}else grad(o.q===3?o.li||1:1);}
      else grad(o.q===3?(o.li||1)+1:4);
    }
    o.n++;o.t=now;return o;}
  function srGrade(c,m,g){const A=S.srs||(S.srs={}),now=Date.now(),o=srGet(c,m);
    if(o&&o.q===2&&o.d>now&&g>1)return o;   // 아직 복습할 때가 아닌 글자(연습)는 맞혀도 일정 그대로 · 틀리면 다시 익히기에 넣음
    (A[c]||(A[c]={}))[m]=srNext(o,g,now);save();return A[c][m];}
  // 하루 새 글자 수 (단어장·공부 방식별)
  const srLim=n=>n.newDay===0?Infinity:(n.newDay||SR_NEWDAY);
  const srNewUsed=(n,m)=>{const N=S.srsNew;return N&&N.day===srDay(Date.now())&&N.c[n.id+m]||0;};
  function srUseNew(n,m){const t=srDay(Date.now());if(!S.srsNew||S.srsNew.day!==t)S.srsNew={day:t,c:{}};const k=n.id+m;S.srsNew.c[k]=(S.srsNew.c[k]||0)+1;save();}
  // 기억 세기: 학습 중·다시 익히는 중 < 0 · 처음 보는 글자 = 없음 · 외운 글자 = 간격 × 쉬움 × 지금 기억하고 있을 확률(간격만큼 지나면 90%)
  function srPow(c,m,now){const o=srGet(c,m);if(!o||!o.q)return null;if(o.q!==2)return -1-o.l;
    return o.i*o.e/2.5*Math.pow(.9,Math.max(0,(now-o.t)/SR_DAY)/Math.max(1,o.i));}
  function srKnow(c,now){const p=['f','w'].map(m=>srPow(c,m,now)).filter(x=>x!=null);return p.length?Math.min(...p):0;}
  const srSort=cs=>{const now=Date.now(),k=new Map(cs.map(c=>[c,srKnow(c,now)]));return cs.slice().sort((a,b)=>k.get(a)-k.get(b));};   // 잘 모르는 글자가 위로
  const srWeak=(n,m)=>{const now=Date.now();return n.cs.slice().sort((a,b)=>(srPow(a,m,now)??0)-(srPow(b,m,now)??0));};
  // 오늘 볼 카드 묶음: 새 글자(하루 제한까지) · 학습 중(20분 안) · 복습할 때가 된 글자
  function srPools(n,m){const now=Date.now(),nw=[],lrn=[],rev=[];
    for(const c of n.cs){const o=srGet(c,m);
      if(!o||!o.q)nw.push(c);else if(o.q===2){if(o.d<=now)rev.push(c);}else if(o.d<=now+SR_AHEAD*SR_MIN)lrn.push(c);}
    rev.sort((a,b)=>srPow(a,m,now)-srPow(b,m,now));lrn.sort((a,b)=>srGet(a,m).d-srGet(b,m).d);
    return{nw:nw.slice(0,Math.max(0,srLim(n)-srNewUsed(n,m))),lrn,rev};}
  // 다음 카드: 때가 된 학습 카드 → 복습·새 글자(섞어서) → 곧 나올 학습 카드 당겨서
  function srPick(n,m){const now=Date.now(),P=srPools(n,m),ln=P.lrn.filter(c=>srGet(c,m).d<=now);
    if(ln.length)return{c:ln[0],k:'l',P};
    if(P.rev.length||P.nw.length){const nw=P.nw.length&&(!P.rev.length||Math.random()<P.nw.length/(P.nw.length+P.rev.length));return nw?{c:P.nw[0],k:'n',P}:{c:P.rev[0],k:'r',P};}
    return P.lrn.length?{c:P.lrn[0],k:'l',P}:{c:null,P};}
  const srSpan=k=>k<30?`${k}일`:k<365?`${+(k/30).toFixed(1)}달`:`${+(k/365).toFixed(1)}년`;
  const srWhen=t=>{const now=Date.now();if(t-now<36e5)return`${Math.max(1,Math.ceil((t-now)/SR_MIN))}분 뒤`;
    const k=Math.round((srDay(t)-srDay(now))/SR_DAY);return k<=0?'오늘':k===1?'내일':k===2?'모레':`${srSpan(k)} 뒤`;};
  function srIv(c,m,g){const o=srGet(c,m),now=Date.now();if(o&&o.q===2&&o.d>now&&g>1)return'그대로';   // 버튼 위 간격 미리보기
    const x=srNext(o,g,now);return x.q===2?srSpan(x.i):`<${Math.ceil((x.d-now)/SR_MIN)}분`;}
  function srInfo(n,m){const now=Date.now(),os=n.cs.map(c=>srGet(c,m)).filter(o=>o&&o.q),out=[];
    const lr=os.filter(o=>o.q!==2);if(lr.length)out.push(`익히는 중 ${lr.length}자 · ${srWhen(Math.min(...lr.map(o=>o.d)))}`);
    const rv=os.filter(o=>o.q===2&&o.d>now).map(o=>srDay(o.d));if(rv.length){const t=Math.min(...rv);out.push(`다음 복습 · ${srWhen(t)} ${rv.filter(x=>x===t).length}자`);}
    const nw=n.cs.length-os.length;if(nw)out.push(`남은 새 글자 ${nw}자 · 하루 ${srLim(n)===Infinity?'제한 없음':srLim(n)+'자씩'}`);
    return out.join('<br>');}
  // 위 숫자 줄: 파랑 새 글자 · 빨강 학습 중 · 초록 복습 (지금 카드가 속한 쪽에 밑줄)
  const srCnt=(P,k,prac,undo)=>`<div class="nCnt">${prac?`<span class="cP">${prac}</span>`:`<span class="cN ${k==='n'?'on':''}">${P.nw.length}</span><span class="cL ${k==='l'?'on':''}">${P.lrn.length}</span><span class="cR ${k==='r'?'on':''}">${P.rev.length}</span>`}${1?'':`<button class="nUndoS" aria-label="되돌리기" ${undo?'':'disabled'}><svg viewBox="0 0 24 24"><path d="M9 14 4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg></button>`}</div>`;
  function srTag(c){const now=Date.now(),os=['f','w'].map(m=>srGet(c,m)).filter(o=>o&&o.q);
    if(!os.length)return'<span class="nTag t-new">새</span>';
    const k=srKnow(c,now),p=Math.max(.06,Math.min(1,Math.log(1+Math.max(0,k))/Math.log(91)));
    const bar=`<span class="nLv" style="--p:${Math.round(p*100)}%;--c:${k<0?'#c0412f':k>=21?'#3d8b4a':k>=4?'#d09a2c':'#c8653a'}"><i></i></span>`;
    if(os.some(o=>o.q===3))return'<span class="nTag t-again">다시</span>'+bar;
    if(os.some(o=>o.q===1))return'<span class="nTag t-lrn">학습</span>'+bar;
    return(os.some(o=>o.d<=now)?'<span class="nTag t-due">복습</span>':'')+bar;}
  function srBadges(d,n){d.querySelectorAll('.nModes button').forEach(b=>{const m=SR_MK[b.dataset.k];if(!m)return;
    let e=b.querySelector('.nBadge');const P=srPools(n,m),k=P.nw.length+P.lrn.length+P.rev.length;if(!k){if(e)e.remove();return;}
    if(!e){e=document.createElement('i');e.className='nBadge';b.appendChild(e);}e.textContent=k;});}
  // 오늘 볼 카드를 다 봤을 때 / 연습이 끝났을 때
  function srEnd(body,n,m,st,again,prac){const nx=srInfo(n,m);
    body.innerHTML=`<div class="nDoneBox"><div class="nScore">${st.n?'🎉':'✓'}</div><p><b style="color:var(--ink)">${prac?'연습을 마쳤어요':'오늘 볼 카드는 다 봤어요!'}</b>${st.n?`<br>이번에 ${st.n}번 답했어요${st.a?` · 다시 ${st.a}번`:''}`:''}</p>${nx?`<p class="nNx">${nx}</p>`:''}</div>
      <div class="nDoneAct"><div class="row"><button class="ghost nToList">목록으로</button><button class="primary nPractice">약한 글자 연습</button></div>
      <p class="nNx">연습은 복습 일정을 앞당기지 않아요 · 틀린 글자는 다시 익히기에 들어가요</p></div>`;
    body.querySelector('.nToList').onclick=()=>openNote(n.id,'list');body.querySelector('.nPractice').onclick=()=>again(srWeak(n,m));}
  // ⚙️ 단어장 설정(바텀시트): 이름 바꾸기 · 한자 빼기 · 단어장 삭제
  const GEAR='<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.130.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/></svg>';
  // 학습률: 맞히기는 4단계(모름·어려움·쉬움·완전쉬움)로 나눠 막대에, 써 보기는 아는 글자 비율
  // 모름 = 처음·학습 중·다시 익히는 중 / 어려움 = 복습 간격 7일 미만 / 쉬움 = 21일 미만 / 완전쉬움 = 21일 이상
  const SR_LV=[['모름','#c0412f'],['어려움','#d09a2c'],['쉬움','#3f8a4a'],['완전쉬움','#2f6aa6']];
  function srStatHTML(n){const N=n.cs.length;if(!N)return'';
    const k=[0,0,0,0];n.cs.forEach(c=>{const o=srGet(c,'f');k[!o||o.q!==2?0:o.i<7?1:o.i<21?2:3]++;});
    const fr=Math.round((k[1]+k[2]*2+k[3]*3)/(3*N)*100),pc=v=>Math.round(v/N*100);
    const kw=n.cs.filter(c=>{const o=srGet(c,'w');return o&&o.q===2;}).length,wr=pc(kw);
    return`<label class="nSetL">학습률</label><div class="nStat">
      <div class="nStH"><b>🃏 맞히기</b><span>${fr}%</span></div>
      <div class="nBar">${k.map((v,j)=>v?`<i style="flex:${v};background:${SR_LV[j][1]}"></i>`:'').join('')}</div>
      <div class="nLeg">${SR_LV.map(([l,col],j)=>`<span><i style="background:${col}"></i>${l} ${k[j]}자 · ${pc(k[j])}%</span>`).join('')}</div>
      <div class="nStH nStH2"><b>✍️ 써 보기</b><span>${wr}%</span></div>
      <div class="nStW">아는 글자 ${kw} / ${N}자</div></div>`;}
  function noteSettings(n,d){
    const back=()=>openNote(n.id,'list');   // 설정은 바텀시트가 아니라 새 화면 · ‹ 로 단어장 목록으로
    const s=openDlg(`<div class="dlg notes"><div class="nTop"><div class="dlg-h"><button class="nBack" aria-label="뒤로">‹</button><b class="nTitle">단어장 설정</b><button class="xbtn" aria-label="닫기">✕</button></div></div>
      <div class="nSet" style="padding:8px 4px 40px">${srStatHTML(n)}<label class="nSetL">이름</label><div class="nEdit"><input class="nRename" maxlength="20" value="${esc(n.name)}" enterkeyhint="done"><button class="primary nRn">저장</button></div>
        <label class="nSetL">하루 새 글자</label><div class="nNewDay">${[10,20,30,0].map(v=>`<button data-v="${v}" class="${srLim(n)===(v||Infinity)?'on':''}">${v?v+'자':'제한 없음'}</button>`).join('')}</div>
        <button class="sRow nSetEd"><span class="nSetI">✏️</span><span class="sT"><b>한자 빼기</b><small>목록에서 누른 한자를 단어장에서 빼요</small></span></button>
        <button class="sRow nSetDel"><span class="nSetI">🗑</span><span class="sT"><b>단어장 삭제</b><small>단어장만 지워져요 · 모은 한자는 그대로</small></span></button></div></div>`);
    s.querySelector('.nBack').onclick=back;s.querySelector('.xbtn').onclick=closeDlg;DLG_BACK=back;
    const inp=s.querySelector('.nRename');
    const rn=()=>{const v=inp.value.trim();if(!v){inp.focus();return;}n.name=v.slice(0,20);save();
      back();toast('이름을 바꿨어요');};
    s.querySelector('.nRn').onclick=rn;
    s.querySelectorAll('.nNewDay button').forEach(b=>b.onclick=()=>{n.newDay=+b.dataset.v;save();s.querySelectorAll('.nNewDay button').forEach(x=>x.classList.toggle('on',x===b));});inp.onkeydown=e=>{if(e.key==='Enter')rn();};
    s.querySelector('.nSetEd').onclick=()=>{const D2=openNote(n.id,'list');listMode(n,D2.querySelector('.nBody'),D2,true);};
    let armed=false;const del=s.querySelector('.nSetDel');
    del.onclick=()=>{if(!armed){armed=true;del.classList.add('warn');del.querySelector('small').textContent='한 번 더 누르면 지워져요';haptic('LIGHT');return;}
      S.notes=list().filter(x=>x!==n);save();toast(`📒 ${esc(n.name)}을(를) 지웠어요`);openList();};
  }
  // 📋 목록: 글자·뜻·읽기. 누르면 도감 상세, 편집에서 빼기·이름 바꾸기·지우기
  function listMode(n,body,d,edit){
    if(edit)return editMode(n,body,d);
    body.innerHTML=`${n.cs.length?`<div class="nGrid">${srSort(n.cs).map(c=>`<button class="nCard" data-c="${c}"><span class="g">${c}</span><span class="k">${ko(c)}</span><span class="r">${D[c].on||kunShow(D[c].kun)}</span>${srTag(c)}</button>`).join('')}</div>`
      :'<p class="nEmpty">아직 담은 한자가 없어요.<br>오른쪽 아래 <b>＋</b>로 담거나, 도감 상세 오른쪽 위 저장 아이콘을 눌러 보세요.</p>'}`;
    const bk=d.querySelector('.nBack');if(bk)bk.onclick=openList;DLG_BACK=()=>bk.click();
    body.querySelectorAll('.nCard').forEach(b=>b.onclick=()=>openDetail(b.dataset.c,false,false,()=>openNote(n.id,'list')));
  }
  // ✏️ 한자 빼기 (갤러리처럼): 카드를 눌러 고르면 아래에 '빼기' 막대 · 위 '저장'으로 끝내기
  function editMode(n,body,d){
    const sel=new Set(),top=d.querySelector('.nTop .dlg-h'),title=d.querySelector('.nTitle');
    d.querySelectorAll('.nModes,.nGear,.nAdd,.xbtn').forEach(e=>e.style.display='none');
    let sv=top.querySelector('.nSaveTop');if(!sv){sv=document.createElement('button');sv.className='primary nSaveTop';sv.textContent='저장';top.appendChild(sv);}
    const done=()=>{document.querySelectorAll('.nSelBar').forEach(x=>x.remove());openNote(n.id,'list');};sv.onclick=done;
    const bk=d.querySelector('.nBack');bk.onclick=done;DLG_BACK=done;
    const draw=()=>{
      head();
      body.innerHTML=n.cs.length?`<div class="nGrid nPick">${n.cs.map(c=>`<button class="nCard ${sel.has(c)?'sel':''}" data-c="${c}"><i class="nChk"></i><span class="g">${c}</span><span class="k">${ko(c)}</span><span class="r">${D[c].on||kunShow(D[c].kun)}</span></button>`).join('')}</div><div class="nBarGap2"></div>`
        :'<p class="nEmpty">단어장에 남은 한자가 없어요.</p>';
      bindPick(body.querySelector('.nPick'));
      bar();};
    const head=()=>{title.innerHTML=sel.size?`${sel.size}자 선택됨`:`뺄 한자 고르기 <small>${n.cs.length}자</small>`;};
    const setSel=(b,on)=>{const c=b.dataset.c;if(sel.has(c)===on)return false;on?sel.add(c):sel.delete(c);b.classList.toggle('sel',on);return true;};
    // 탭 = 바로 하나 고르기(클릭 지연 없음) · 꾹 누른 채 끌기 = 지나가는 카드를 한꺼번에 고르기/풀기(갤러리처럼)
    function bindPick(g){if(!g)return;
      let st=null;const card=(x,y)=>{const e=document.elementFromPoint(x,y);return e&&e.closest&&e.closest('.nPick .nCard');};
      const sc=g.closest('.npgIn')||document.scrollingElement;let raf=0,ly=0;
      const auto=()=>{if(!st||!st.drag)return;const h=innerHeight,v=ly<110?-(110-ly)/6:ly>h-150?(ly-h+150)/6:0;if(v){sc.scrollTop+=v;paint(st.lx,ly);}raf=requestAnimationFrame(auto);};
      const paint=(x,y)=>{const b=card(x,y);if(!b||b===st.last)return;st.last=b;   // 시작 카드부터 지금 카드까지 사이를 모두(갤러리처럼)
        const all=[...g.querySelectorAll('.nCard')],i0=all.indexOf(st.b),i1=all.indexOf(b),lo=Math.min(i0,i1),hi=Math.max(i0,i1);let ch=false;
        all.forEach((el,i)=>{ch=setSel(el,i>=lo&&i<=hi?st.on:st.orig.has(el.dataset.c))||ch;});if(ch){haptic('LIGHT');head();bar();}};
      g.addEventListener('pointerdown',e=>{const b=e.target.closest('.nCard');if(!b)return;
        st={b,x:e.clientX,y:e.clientY,lx:e.clientX,moved:false,drag:false,on:!b.classList.contains('sel'),last:null,orig:new Set(sel)};
        st.t=setTimeout(()=>{if(!st||st.moved)return;st.drag=true;haptic('MEDIUM');paint(st.x,st.y);ly=st.y;raf=requestAnimationFrame(auto);},330);});
      g.addEventListener('pointermove',e=>{if(!st)return;st.lx=e.clientX;ly=e.clientY;
        if(st.drag){paint(e.clientX,e.clientY);return;}
        if(Math.hypot(e.clientX-st.x,e.clientY-st.y)>9){st.moved=true;clearTimeout(st.t);}});
      const end=()=>{if(!st)return;clearTimeout(st.t);cancelAnimationFrame(raf);
        if(!st.drag&&!st.moved){setSel(st.b,st.on);haptic('LIGHT');head();bar();}st=null;};
      g.addEventListener('pointerup',end);g.addEventListener('pointercancel',()=>{if(st&&!st.drag){clearTimeout(st.t);st=null;}});
      g.addEventListener('touchmove',e=>{if(st&&st.drag)e.preventDefault();},{passive:false});   // 끄는 동안 화면 스크롤 막기
      g.addEventListener('contextmenu',e=>e.preventDefault());}
    const bar=()=>{let e=document.querySelector('.nSelBar');
      if(!sel.size){if(e)e.classList.remove('on');return;}
      if(!e){e=document.createElement('div');e.className='nSelBar';e.innerHTML='<button class="nSelDel"><svg viewBox="0 0 24 24"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg><span>단어장에서 빼기</span></button>';document.body.appendChild(e);
        e.querySelector('button').onclick=()=>{const k=sel.size;n.cs=n.cs.filter(c=>!sel.has(c));sel.clear();save();haptic('LIGHT');toast(`${k}자를 뺐어요`);draw();};}
      requestAnimationFrame(()=>e.classList.add('on'));};
    draw();
  }

  // 🃏 가리고 맞히기 (Anki 방식): 위 숫자 = 새 글자·학습 중·복습 · 정답 보기 → 다시/어려움/괜찮음/쉬움 (버튼 위 = 다음에 나올 때)
  function flipMode(n,body,d,deck){
    const st={n:0,a:0},hist=[];let i=0;
    const again=dk=>flipMode(n,body,d,dk);
    const show=force=>{srBadges(d,n);
      let c,k,P;
      if(force){({c,k}=force);if(!deck)P=srPools(n,'f');}
      else if(deck){if(i>=deck.length)return srEnd(body,n,'f',st,again,1);c=deck[i];k='p';}
      else{const r=srPick(n,'f');if(!r.c)return srEnd(body,n,'f',st,again);({c,k,P}=r);}
      const x=D[c],kun=kunShow(x.kun);
      body.innerHTML=`${srCnt(P,k,deck&&`연습 ${i+1} / ${deck.length}`,hist.length)}
        <button class="nFlip"><div class="nFront"><span class="g">${c}</span><small>뜻과 읽기를 떠올려 보고 눌러서 뒤집어요</small></div></button>
        <div class="nBarGap"></div>
        <div class="nAnsBar"><button class="nReveal">정답 보기</button><div class="nGrade" hidden>${SR_GR.map(([g,l])=>`<button data-g="${g}" class="g${g}"><small>${srIv(c,'f',g)}</small>${l}</button>`).join('')}</div></div>`;
      const f=body.querySelector('.nFlip'),rv=body.querySelector('.nReveal'),gr=body.querySelector('.nGrade');
      const open=()=>{if(f.classList.contains('open'))return;f.classList.add('open');haptic('LIGHT');
        f.innerHTML=`<div class="nBack2"><span class="g sm">${c}</span><hr class="nHr"><b class="nMean">${x.hun} ${x.eum}</b><div class="nRd">${x.on?`<div><i>음독</i>${x.on}</div>`:''}${kun?`<div><i>훈독</i>${kun}</div>`:''}</div></div>`;
        rv.hidden=true;gr.hidden=false;};
      f.onclick=open;rv.onclick=open;
      gr.querySelectorAll('button').forEach(b=>b.onclick=()=>{const g=+b.dataset.g,o=srGet(c,'f');
        hist.push({c,k,i,g,o:o?JSON.stringify(o):null,nw:JSON.stringify(S.srsNew||null)});   // 되돌리기용
        if(!o||!o.q)srUseNew(n,'f');srGrade(c,'f',g);st.n++;if(g===1)st.a++;if(deck)i++;show();});
      const u=body.querySelector('.nUndoS');if(u)u.onclick=()=>{const h=hist.pop();if(!h)return;
        const A=S.srs||(S.srs={});if(h.o)(A[h.c]||(A[h.c]={})).f=JSON.parse(h.o);else if(A[h.c])delete A[h.c].f;
        S.srsNew=JSON.parse(h.nw);st.n--;if(h.g===1)st.a--;i=h.i;save();haptic('LIGHT');show({c:h.c,k:h.k});};
    };show();
  }


  // ✍️ 써 보기: 뜻·읽기만 보고 한자를 손글씨로 → 획수를 다 쓰면 자동 채점
  function writeMode(n,body,d,deck){   // Anki 방식 · 맞음=괜찮음, 획순만 틀림=어려움, 모양 틀림·정답 보기=다시
    const SST={n:0,a:0},miss=[],hist=[];let i=0;   // (아래 채점 함수에서 st는 획 목록이라 이름을 따로) · hist = 이전 카드로 되돌리기
    const again=dk=>writeMode(n,body,d,dk);
    const show=force=>{srBadges(d,n);
      let c,k,P;
      if(force){({c,k}=force);if(!deck)P=srPools(n,'w');}
      else if(deck){if(i>=deck.length)return srEnd(body,n,'w',SST,again,1);c=deck[i];k='p';}
      else{const r=srPick(n,'w');if(!r.c)return srEnd(body,n,'w',SST,again);({c,k,P}=r);}
      const x=D[c],need=STROKES[c]||0,SZ=Math.min(innerWidth-90,240);let wrong=false,done=false,graded=false,rv='';
      body.innerHTML=`${srCnt(P,k,deck&&`연습 ${i+1} / ${deck.length}`,hist.length)}
        <div class="nQ"><b>${x.hun} ${x.eum}</b><small>${rdLine(c)} · ${need}획</small></div>
        <div class="padwrap" style="--pad:${SZ}px"><canvas class="nPad"></canvas><div class="scount zero">0획 / ${need}획</div></div>
        <div class="nRes"></div>
        <div class="nTools"><div class="tools"><button class="nUndo">↶ 되돌리기</button><button class="nClr">지우기</button><button class="nShow">정답 보기</button></div><button class="primary nSubmit" disabled>제출하기</button></div>`;
      mlkOffer(body.querySelector('.padwrap'));
      const sc=body.querySelector('.scount'),res=body.querySelector('.nRes'),sub=body.querySelector('.nSubmit');let wst=[];
      const ub=body.querySelector('.nUndoS');if(ub)ub.onclick=()=>{const h=hist.pop();if(!h)return;   // 이전 카드로: 그 답을 없던 일로
        const A=S.srs||(S.srs={});if(h.o)(A[h.c]||(A[h.c]={})).w=JSON.parse(h.o);else if(A[h.c])delete A[h.c].w;
        S.srsNew=JSON.parse(h.nw);SST.n--;if(h.a)SST.a--;i=h.i;save();haptic('LIGHT');show({c:h.c,k:h.k});};
      const judge=st=>{const L=[...new Set([...S.owned,c])],r=recognizeIn(st,L,5),me=r.find(y=>y.c===c);
        return r.length&&(r[0].c===c||(st.length===need&&me&&r.indexOf(me)<3&&me.d<0.12));};
      const finish=(st,shown,j)=>{done=true;   // 정답 보기를 누르면 틀린 것으로 셈 · j = inkJudge 결과(ML Kit 또는 기존 방식)
        j=j||(shown?null:{ok:judge(st),by:'old',ml:null});
        const g=shown?null:diagWrite(st,c,j.ok,j.ml,j.by==='ml'&&!j.ok),ok=!!g&&g.kind==='ok';if(!ok&&!wrong){miss.push(c);wrong=true;}
        const inkT=g?INK.add(c,st,g,j):0;   // 제출한 획 기록(정답 보기는 기록 안 함)
        if(!graded){graded=true;const gg=shown?1:ok?3:g.kind==='order'?2:1,o0=srGet(c,'w'),prac=o0&&o0.q===2&&o0.d>Date.now()&&gg>1;   // 처음 낸 답으로만 복습 계산
          hist.push({c,k,i,a:gg===1,o:o0?JSON.stringify(o0):null,nw:JSON.stringify(S.srsNew||null)});
          if(!o0||!o0.q)srUseNew(n,'w');const o=srGrade(c,'w',gg);SST.n++;if(gg===1)SST.a++;
          rv=prac?'연습이라 복습 일정은 그대로예요':`${srWhen(o.d)} 다시 나와요`;}
        const head=ok?`✓ 맞았어요! <span class="hzf">${c}</span>`:shown?'✗ 정답을 봤어요 · 틀린 것으로 칠게요':g.kind==='order'?'✗ 모양은 맞는데 획순이 틀렸어요':'✗ 모양이 달라요';
        res.innerHTML=`<div class="nVerdict ${ok?'ok':'no'}">${head}</div>${g&&g.msgs.length?`<ul class="nWhy">${g.msgs.map(m=>`<li>${m}</li>`).join('')}</ul>`:''}<p class="nRv">🗓 ${rv}</p>${inkT?`<button class="nInkFix">${ok?'사실 틀리게 썼어요':'맞게 쓴 것 같아요'}</button>`:''}${ok?'':kvFigure(c)}
          <div class="row">${ok?'':'<button class="ghost nRetry">다시 써 보기</button>'}<button class="primary nNext">다음 ›</button></div>`;
        body.querySelector('.nTools').hidden=true;body.querySelector('.nPad').style.pointerEvents='none';   // 제출 뒤엔 못 씀
        if(ok)haptic('HEAVY');
        const fx=res.querySelector('.nInkFix');if(fx)fx.onclick=()=>{INK.mark(inkT);fx.textContent='채점 오류로 기록했어요 · 고마워요';fx.disabled=true;};
        res.querySelector('.nNext').onclick=()=>{i++;show();};   // 학습 단계 카드는 시간이 되면 다시 나옴
        const rt=res.querySelector('.nRetry');if(rt)rt.onclick=()=>{done=false;res.innerHTML='';body.querySelector('.nTools').hidden=false;body.querySelector('.nPad').style.pointerEvents='';pad.clear();};};
      const pad=mkPad(body.querySelector('.nPad'),SZ,st=>{sc.textContent=`${st.length}획 / ${need}획`;sc.classList.toggle('zero',!st.length);
        wst=st;sub.disabled=!st.length;});   // 다 쓰고 제출하기를 눌러야 채점
      body.querySelector('.nUndo').onclick=()=>pad.undo();body.querySelector('.nClr').onclick=()=>pad.clear();
      body.querySelector('.nShow').onclick=()=>finish(null,true);
      let judging=false;
      sub.onclick=async()=>{if(done||judging||!wst.length)return;judging=true;sub.disabled=true;
        const st=wst.slice(),j=await inkJudge(st,c,SZ,()=>judge(st));judging=false;
        if(!done&&body.contains(sub))finish(st,false,j);};
    };show();
  }
  // ✍️ 손글씨 기록: 써 보기에서 제출한 획을 폰에만 모아 둠(채점 기준을 실제 손글씨로 맞추려고) · 설정에서 파일로 내보내기
  window.INK={K:'hm-ink',MAX:600,
    all(){try{return JSON.parse(localStorage.getItem(this.K))||[];}catch(e){return[];}},
    put(a){try{localStorage.setItem(this.K,JSON.stringify(a));}catch(e){}},
    // 점 = [x, y, 첫 점부터 지난 ms](시각은 12-25부터) · by = 무엇으로 판정했나('ml' ML Kit / 'old' 획 비교) · ml = ML Kit 후보 앞 5개
    add(c,st,g,j){const t=Date.now(),a=this.all(),t0=st[0]&&st[0][0]&&st[0][0][2];
      const r={t,c,ok:g.kind==='ok'?1:0,k:g.kind,s:st.map(q=>{const st2=Math.max(1,Math.ceil(q.length/48));return q.filter((_,i)=>i%st2===0||i===q.length-1).map(p=>p.length>2&&t0?[+(+p[0]).toFixed(3),+(+p[1]).toFixed(3),Math.round(p[2]-t0)]:[+(+p[0]).toFixed(3),+(+p[1]).toFixed(3)]);})};
      if(j){r.by=j.by;if(j.ml)r.ml=j.ml.slice(0,5).join('');}
      a.push(r);
      while(a.length>this.MAX)a.shift();this.put(a);return t;},
    mark(t){const a=this.all(),r=a.find(x=>x.t===t);if(r){r.u=1;this.put(a);}},   // u=1: 사용자가 채점 결과에 동의 안 함
    async exp(){const a=this.all();if(!a.length)return toast('아직 써 본 기록이 없어요');
      const d=new Date(),nm=`hanja-ink-${d.getFullYear()}${String(d.getMonth()+1).padStart(2,'0')}${String(d.getDate()).padStart(2,'0')}.json`;
      const txt=JSON.stringify({app:'hanja-merge',v:1,at:d.toISOString(),n:a.length,items:a});
      try{const f=new File([txt],nm,{type:'application/json'});if(navigator.canShare&&navigator.canShare({files:[f]})){await navigator.share({files:[f],title:'한자 합성 손글씨 기록'});return;}}catch(e){if(e&&e.name==='AbortError')return;}
      try{const u=URL.createObjectURL(new Blob([txt],{type:'application/json'})),x=document.createElement('a');x.href=u;x.download=nm;document.body.appendChild(x);x.click();x.remove();setTimeout(()=>URL.revokeObjectURL(u),4000);toast(`${a.length}개 기록을 파일로 저장했어요`);}
      catch(e){try{await navigator.clipboard.writeText(txt);toast('기록을 복사했어요 · 메일에 붙여 넣어 주세요');}catch(e2){toast('내보내기에 실패했어요');}}}};
  // 손글씨 칸(단어장용 작은 칸): 좌표는 0~1로 모아 recognizeIn에 그대로 넘김
  function mkPad(cv,SZ,onChange){
    const dpr=window.devicePixelRatio||1;cv.style.width=cv.style.height=SZ+'px';cv.width=cv.height=Math.round(SZ*dpr);
    const ctx=cv.getContext('2d');ctx.scale(dpr,dpr);let strokes=[],cur=null;
    const draw=()=>{ctx.clearRect(0,0,SZ,SZ);
      ctx.save();ctx.strokeStyle='rgba(184,56,43,.28)';ctx.lineWidth=1.2;ctx.setLineDash([6,6]);ctx.beginPath();ctx.moveTo(SZ/2,8);ctx.lineTo(SZ/2,SZ-8);ctx.moveTo(8,SZ/2);ctx.lineTo(SZ-8,SZ/2);ctx.stroke();ctx.restore();
      ctx.strokeStyle=ctx.fillStyle='#2b1d12';ctx.lineWidth=SZ*0.045;ctx.lineCap='round';ctx.lineJoin='round';
      strokes.forEach(st=>{let len=0;for(let k=1;k<st.length;k++)len+=Math.hypot(st[k][0]-st[k-1][0],st[k][1]-st[k-1][1]);
        if(len*SZ<1.5){ctx.beginPath();ctx.arc(st[0][0]*SZ,st[0][1]*SZ,ctx.lineWidth/2,0,Math.PI*2);ctx.fill();return;}
        ctx.beginPath();st.forEach(([x,y],k)=>k?ctx.lineTo(x*SZ,y*SZ):ctx.moveTo(x*SZ,y*SZ));ctx.stroke();});};
    const pt=e=>{const r=cv.getBoundingClientRect();return[Math.min(1,Math.max(0,(e.clientX-r.left)/SZ)),Math.min(1,Math.max(0,(e.clientY-r.top)/SZ)),Date.now()];};   // 세 번째 = 시각(ms, ML Kit용)
    cv.style.touchAction='none';
    cv.onpointerdown=e=>{e.preventDefault();try{cv.setPointerCapture(e.pointerId);}catch(_){}cur=[pt(e)];strokes.push(cur);draw();};
    cv.onpointermove=e=>{if(!cur)return;cur.push(pt(e));draw();};
    cv.onpointerup=cv.onpointercancel=()=>{if(!cur)return;cur=null;onChange&&onChange(strokes);};
    draw();
    return{clear(){strokes=[];draw();onChange&&onChange(strokes);},undo(){strokes.pop();draw();onChange&&onChange(strokes);}};
  }
  return{openList,openNote,openSave,saveBtn,pickChars,newNote};
})();

// 도감에서 아직 못 만든 글자를 누르면: 뜻과 읽기를 먼저 보여 주고, 부품 하나는 공짜, 나머지는 힌트로
function openLocked(c){
  const x=D[c],open=cstage(c)<=S.stage,hc=(g,sm)=>`<div class="hc"><b>${g}</b><small>${sm}</small></div>`;
  const head=`<div class="dlg-h"><b>🔍 아직 못 만든 한자</b><button class="xbtn" aria-label="닫기">✕</button></div>
    <div class="lkM"><span class="lkQ">${x.base?c:'？'}</span><div><b>${x.hun} ${x.eum}</b>
      <small>${STROKES[c]?STROKES[c]+'획 · ':''}音 ${x.on||'—'} · 訓 ${kunShow(x.kun)}</small></div></div>`;
  let body='';
  if(x.base||!open)body=`<div class="say">${x.base?'기본 카드예요.<br>':''}${lockInfo(c)}</div>`;
  else if(canMake(c)){
    const mp=freePart(c),mine=S.hint&&S.hint.c===c;
    body=`<div class="eq">${hc(mp,ko(mp))}<span class="op">+</span><div class="hc q"><b>？</b><small></small></div><span class="op">=</span><div class="hc q"><b>？</b><small>${x.hun} ？</small></div></div>
      <div class="say">뜻이 <b>'${x.hun}'</b>인 글자예요.<br><span class="hzf">${mp}</span>${josa(mp,'이','가')} 들어가요. 나머지 하나는 뭘까요?</div>
      <div class="meta">✨ 지금 가진 카드로 만들 수 있어요${mine?'':` · ${hintMeta()}`}</div>
      <div class="col">${mine?'<button class="primary lkGo">💡 힌트 이어서 보기</button>'
        :S.hintN?`<button class="primary lkGo">💡 나머지 부품 알려 주기 (힌트 1개)</button>${S.hint?`<p class="lkWarn">지금 보던 힌트 글자는 이 글자로 바뀌어요</p>`:''}`
        :`<button class="primary" disabled>힌트를 다 썼어요</button>`}</div>`;
  }else{
    const miss=x.p.filter(p=>!S.owned.includes(p));
    const pc=p=>S.owned.includes(p)?hc(p,ko(p)):`<button class="hc q lkP" data-p="${p}"><b>？</b><small>${D[p].hun} ？</small></button>`;
    body=`<div class="eq">${pc(x.p[0])}<span class="op">+</span>${pc(x.p[1])}<span class="op">=</span><div class="hc q"><b>？</b><small>${x.hun} ？</small></div></div>
      <div class="say">먼저 ${[...new Set(miss)].map(p=>`뜻이 <b>'${D[p].hun}'</b>인 글자`).join('와 ')}를 만들어야 해요.</div>
      <div class="meta">？ 카드를 누르면 그 글자의 뜻을 볼 수 있어요</div>`;
  }
  const d=openDlg(`<div class="dlg hint lockv">${head}${body}</div>`);
  d.querySelector('.xbtn').onclick=closeDlg;
  d.querySelectorAll('.lkP').forEach(b=>b.onclick=()=>openLocked(b.dataset.p));
  const go=d.querySelector('.lkGo');
  if(go)go.onclick=()=>{if(!(S.hint&&S.hint.c===c)){S.hintN--;S.hint={c,lv:2};save();hintBadge();}openHint();};
}
function askClear(){
  if(!S.tiles.length){toast('보드가 이미 비어 있어요');return;}
  const d=openDlg(`<div class="dlg center"><b>보드를 비울까요?</b><p style="font-size:13px;color:var(--ink2)">도감에 모은 한자는 그대로 남아요.</p>
    <div class="row"><button class="ghost no">취소</button><button class="primary yes">비우기</button></div></div>`);
  d.querySelector('.no').onclick=closeDlg;
  d.querySelector('.yes').onclick=()=>{S.tiles=[];renderBoard();save();closeDlg();};
}
$('#clearBtn').onclick=askClear;
/* ── 빈 보드 길게 누르기 → 메뉴(정렬 · 비우기) ─────────────────────── */
function sortBoard(){
  if(S.tiles.length<2){toast('정렬할 한자가 없어요');return;}
  const pr=$('#nextPill').getBoundingClientRect(),br=board.getBoundingClientRect();
  const order=Object.keys(D),gx=10,gy=12,top=Math.max(TOP()+8,Math.round(pr.bottom-br.top)+12),bottom=bh()-BOTTOM();   // 해방 알림 아래부터
  const cols=Math.max(1,Math.floor((bw()-8+gx)/(TW+gx))),x0=Math.round((bw()-(cols*TW+(cols-1)*gx))/2);
  const rows=Math.ceil(S.tiles.length/cols),fitGy=rows>1?Math.min(gy,(bottom-top-rows*TH)/(rows-1)):gy;   // 많으면 줄 간격을 좁혀(겹쳐) 넣기
  const L=[...S.tiles].sort((a,b)=>cstage(a.c)-cstage(b.c)||order.indexOf(a.c)-order.indexOf(b.c)||a.id-b.id);
  L.forEach((t,i)=>{t.x=x0+(i%cols)*(TW+gx);t.y=top+Math.floor(i/cols)*(TH+Math.max(fitGy,-TH*0.55));clampT(t);
    const el=elOf(t);if(el){el.classList.add('glide');el.style.zIndex=++Z;pos(el,t);setTimeout(()=>el.classList.remove('glide'),360);}});
  save();setTimeout(pillCheck,380);haptic('LIGHT');
}
function closeBMenu(){const m=$('#bmenu');m&&m.remove();}
function openBMenu(x,y){
  closeBMenu();const app=$('#app'),R=app.getBoundingClientRect();
  const m=document.createElement('div');m.id='bmenu';
  m.innerHTML=`<button data-a="sort"><span class="ic">▦</span><span>정렬<small>도감 순서대로 줄 맞추기</small></span></button>
    <hr><button data-a="clear"><span class="ic">🧹</span><span>보드 비우기<small>도감에 모은 한자는 그대로</small></span></button>`;
  app.appendChild(m);
  const w=m.offsetWidth,h=m.offsetHeight;let lx=x-R.left,ly=y-R.top;
  if(lx+w>R.width-10){lx=Math.max(10,lx-w);m.style.transformOrigin='top right';}
  if(ly+h>R.height-10){ly=Math.max(10,ly-h);m.style.transformOrigin=m.style.transformOrigin.replace('top','bottom');}
  m.style.left=lx+'px';m.style.top=ly+'px';
  m.querySelector('[data-a=sort]').onclick=()=>{closeBMenu();sortBoard();};
  m.querySelector('[data-a=clear]').onclick=()=>{closeBMenu();askClear();};
}
{let lp=null,dot=null,sx=0,sy=0;
  const cancel=()=>{clearTimeout(lp);lp=null;dot&&dot.remove();dot=null;};
  board.addEventListener('pointerdown',e=>{
    if(e.target!==board||document.body.classList.contains('obOn'))return;   // 타일 위가 아니라 빈 곳만
    sx=e.clientX;sy=e.clientY;cancel();
    const r=board.getBoundingClientRect();dot=document.createElement('div');dot.className='pressDot';dot.style.left=(sx-r.left)+'px';dot.style.top=(sy-r.top)+'px';
    setTimeout(()=>{dot&&board.appendChild(dot);},120);   // 짧게 톡 누를 땐 표시 안 함
    lp=setTimeout(()=>{cancel();haptic('MEDIUM');openBMenu(sx,sy);},520);
  });
  board.addEventListener('pointermove',e=>{if(lp&&Math.hypot(e.clientX-sx,e.clientY-sy)>10)cancel();});
  ['pointerup','pointercancel','pointerleave'].forEach(t=>board.addEventListener(t,()=>{if(lp)cancel();}));
  board.addEventListener('contextmenu',e=>e.preventDefault());
  // 메뉴 밖을 누르면 닫기
  document.addEventListener('pointerdown',e=>{const m=$('#bmenu');if(m&&!m.contains(e.target))closeBMenu();},true);
}
window.addEventListener('resize',()=>{S.tiles.forEach(t=>{clampT(t);const e=elOf(t);e&&pos(e,t);});});

/* ======================================================================
   손글씨 인식 (내가 가진 한자 중에서 모양이 가장 비슷한 글자 찾기)
   - 글자와 손글씨를 각각 크기·위치를 맞춰 48×48로 정규화
   - 서로 얼마나 겹치는지(재현율·정밀도)의 조화평균으로 점수
   ====================================================================== */
const M=48,FIT=M*0.84;let DIL=1;
const glyphCache={};
function bboxOf(data,W){let x0=W,y0=W,x1=-1,y1=-1;for(let y=0;y<W;y++)for(let x=0;x<W;x++)if(data[(y*W+x)*4+3]>60){if(x<x0)x0=x;if(x>x1)x1=x;if(y<y0)y0=y;if(y>y1)y1=y;}return x1<0?null:{x0,y0,w:x1-x0+1,h:y1-y0+1};}
function toMask(ctx){const d=ctx.getImageData(0,0,M,M).data,m=new Uint8Array(M*M);for(let i=0;i<M*M;i++)m[i]=d[i*4+3]>70?1:0;return m;}
function dilate(m,r){
  const t=new Uint8Array(M*M),o=new Uint8Array(M*M);
  for(let y=0;y<M;y++)for(let x=0;x<M;x++){let v=0;for(let k=-r;k<=r&&!v;k++){const xx=x+k;if(xx>=0&&xx<M&&m[y*M+xx])v=1;}t[y*M+x]=v;}
  for(let y=0;y<M;y++)for(let x=0;x<M;x++){let v=0;for(let k=-r;k<=r&&!v;k++){const yy=y+k;if(yy>=0&&yy<M&&t[yy*M+x])v=1;}o[y*M+x]=v;}
  return o;
}
function glyphMask(c){
  if(glyphCache[c])return glyphCache[c];
  const W=96,cv=document.createElement('canvas');cv.width=cv.height=W;const x=cv.getContext('2d');
  x.font=`700 ${W*0.86}px ${HZF}`;x.textAlign='center';x.textBaseline='middle';x.fillStyle='#000';x.fillText(c,W/2,W/2);
  const bb=bboxOf(x.getImageData(0,0,W,W).data,W);if(!bb)return null;
  const o=document.createElement('canvas');o.width=o.height=M;const ox=o.getContext('2d');
  const s=FIT/Math.max(bb.w,bb.h);ox.drawImage(cv,bb.x0,bb.y0,bb.w,bb.h,(M-bb.w*s)/2,(M-bb.h*s)/2,bb.w*s,bb.h*s);
  const m=toMask(ox);return glyphCache[c]={m,d:dilate(m,DIL)};
}
function strokeMask(strokes){
  let x0=1,y0=1,x1=0,y1=0;strokes.flat().forEach(([x,y])=>{x0=Math.min(x0,x);y0=Math.min(y0,y);x1=Math.max(x1,x);y1=Math.max(y1,y);});
  const w=Math.max(x1-x0,.04),h=Math.max(y1-y0,.04),s=FIT/Math.max(w,h,.18),offx=(M-w*s)/2-x0*s,offy=(M-h*s)/2-y0*s;
  const o=document.createElement('canvas');o.width=o.height=M;const c=o.getContext('2d');
  c.strokeStyle='#000';c.lineWidth=M*0.085;c.lineCap='round';c.lineJoin='round';
  strokes.forEach(st=>{c.beginPath();st.forEach(([x,y],i)=>{const X=x*s+offx,Y=y*s+offy;i?c.lineTo(X,Y):c.moveTo(X,Y);});if(st.length===1){const[x,y]=st[0];c.lineTo(x*s+offx+.5,y*s+offy);}c.stroke();});
  const m=toMask(c);return{m,d:dilate(m,DIL)};
}
function recognizePixel(strokes){
  if(!strokes.length)return[];
  const u=strokeMask(strokes);
  return S.owned.map(c=>{const g=glyphMask(c);if(!g)return{c,s:0};
    let G=0,GU=0,U=0,UG=0;
    for(let i=0;i<M*M;i++){if(g.m[i]){G++;if(u.d[i])GU++;}if(u.m[i]){U++;if(g.d[i])UG++;}}
    const r=G?GU/G:0,p=U?UG/U:0,shape=r+p?2*r*p/(r+p):0;
    const n=STROKES[c]||5,diff=Math.max(0,Math.abs(n-strokes.length)-(strokes.length<n?1:0));
    return{c,s:shape*Math.exp(-0.22*diff)};
  }).sort((a,b)=>b.s-a.s).slice(0,20);
}


/* ======================================================================
   손글씨 인식 v2 · KanjiVG 획 데이터 비교
   획 데이터: KanjiVG (c) Ulrich Apel, CC BY-SA 3.0 — https://kanjivg.tagaini.net
   - 획마다 일정 간격 점 16개로 바꿔 정답 획과 1:1 비교 (모양+위치)
   - 방향이 반대면 감점, 획순이 달라도 짝을 찾아 비교(순서 감점)
   - 이어 쓴 획 / 끊어 쓴 획은 이웃 획을 합쳐서 비교
   - 칸 기준 위치 비교와 글자 크기 맞춤 비교 중 더 잘 맞는 쪽 사용
   ====================================================================== */
// KV(KanjiVG 획 데이터) → data/kv.js
for(const c in KV)STROKES[c]=KV[c].strokes.length;
const RN=16,REV_PEN=0.07,MERGE_PEN=0.05,SKIP=0.32,TAIL=0.14,ORDER_PEN=0.025,MAX_GAP=0.6,GAP_K=0.35;
let REM_W=0.012,BOX_PART_K=0.12,BOX_PART_S=0.05,CMP_T=0.06,CMP_X=0.03,BOX_SC_MAX=2.4;   // 남은 획 감점 · 덜 쓴 글자의 위치/크기 맞춤 감점
function resamplePts(pts,n=RN){
  if(pts.length<2)return Array.from({length:n},()=>pts[0]);
  const seg=[];let L=0;for(let k=0;k<pts.length-1;k++){const d=Math.hypot(pts[k+1][0]-pts[k][0],pts[k+1][1]-pts[k][1]);seg.push(d);L+=d;}
  if(L<1e-6)return Array.from({length:n},()=>pts[0]);
  const out=[];let acc=0,k=0;
  for(let j=0;j<n;j++){const tg=L*j/(n-1);while(k<seg.length-1&&acc+seg[k]<tg){acc+=seg[k];k++;}
    const t=seg[k]?Math.max(0,Math.min(1,(tg-acc)/seg[k])):0;out.push([pts[k][0]+(pts[k+1][0]-pts[k][0])*t,pts[k][1]+(pts[k+1][1]-pts[k][1])*t]);}
  return out;
}
function fitBox(strokes,minSize){
  let x0=1e9,y0=1e9,x1=-1e9,y1=-1e9;strokes.forEach(st=>st.forEach(([x,y])=>{x0=Math.min(x0,x);y0=Math.min(y0,y);x1=Math.max(x1,x);y1=Math.max(y1,y);}));
  const s=Math.max(x1-x0,y1-y0,minSize),cx=(x0+x1)/2,cy=(y0+y1)/2;
  return strokes.map(st=>st.map(([x,y])=>[(x-cx)/s,(y-cy)/s]));
}
const TPL={};   // 정답 획: abs = 칸 기준(0~1), fit = 글자 크기 맞춤
for(const c in KV){const abs=KV[c].strokes.map(st=>st.map(([x,y])=>[x/109,y/109]));TPL[c]={abs,fit:fitBox(abs,0.1)};}
const sdist=(a,b)=>{let s=0;for(let i=0;i<RN;i++)s+=Math.hypot(a[i][0]-b[i][0],a[i][1]-b[i][1]);return s/RN;};
const srev=a=>a.slice().reverse();
function scost(u,t){const f=sdist(u,t),r=sdist(u,srev(t))+REV_PEN;return f<=r?{c:f,rev:false}:{c:r,rev:true};}
const smerge=(a,b)=>resamplePts(a.concat(b));
// 획순대로 맞추기 (이어 쓴 획·끊어 쓴 획·빠진 획 허용, 아직 덜 쓴 뒷획은 가볍게)
function mergeOf(a,b){   // 앞 획 끝과 뒤 획 시작이 가까울 때만 '이어 쓴 획'으로 인정
  const gap=Math.hypot(b[0][0]-a[RN-1][0],b[0][1]-a[RN-1][1]);
  return gap>MAX_GAP?null:{m:smerge(a,b),pen:MERGE_PEN+gap*GAP_K};
}
// 획순대로 맞추기 (이어 쓴 획·끊어 쓴 획·빠진 획 허용, 아직 덜 쓴 뒷획은 남은 획으로 따로 셈)
function alignDP(U,T){
  const n=U.length,m=T.length,INF=1e9,dp=Array.from({length:n+1},()=>new Float64Array(m+1).fill(INF));
  const TM=[];for(let j=0;j+1<m;j++)TM[j]=mergeOf(T[j],T[j+1]);
  const UM=[];for(let i=0;i+1<n;i++)UM[i]=mergeOf(U[i],U[i+1]);
  dp[0][0]=0;
  for(let i=0;i<=n;i++)for(let j=0;j<=m;j++){const v=dp[i][j];if(v>=INF)continue;
    if(i<n&&j<m)dp[i+1][j+1]=Math.min(dp[i+1][j+1],v+scost(U[i],T[j]).c);
    if(i<n&&j+1<m&&TM[j])dp[i+1][j+2]=Math.min(dp[i+1][j+2],v+scost(U[i],TM[j].m).c+TM[j].pen);
    if(i+1<n&&j<m&&UM[i])dp[i+2][j+1]=Math.min(dp[i+2][j+1],v+scost(UM[i].m,T[j]).c+UM[i].pen);
    if(i<n)dp[i+1][j]=Math.min(dp[i+1][j],v+SKIP);
    if(j<m)dp[i][j+1]=Math.min(dp[i][j+1],v+SKIP);
  }
  let best=INF,bj=m;for(let j=0;j<=m;j++){const v=dp[n][j]+(m-j)*TAIL;if(v<best){best=v;bj=j;}}
  // 거의 다 쓴 글자: 전체 획 기준 평균(빠진 획도 감점) / 아직 쓰는 중: 쓴 획 기준 평균 + 남은 획은 아주 조금만
  return n>=Math.max(2,m-2)?best/Math.max(n,m):dp[n][bj]/Math.max(n,1)+(m-bj)*REM_W;
}
// 획 수가 같을 때: 순서 무시하고 가장 잘 맞는 짝 찾기 (헝가리안) → 획순 틀린 글씨도 인식
function hungarian(C){
  const n=C.length,u=new Float64Array(n+1),v=new Float64Array(n+1),p=new Int32Array(n+1),way=new Int32Array(n+1);
  for(let i=1;i<=n;i++){p[0]=i;let j0=0;const minv=new Float64Array(n+1).fill(1e9),used=new Uint8Array(n+1);
    do{used[j0]=1;const i0=p[j0];let d=1e9,j1=0;
      for(let j=1;j<=n;j++)if(!used[j]){const cur=C[i0-1][j-1]-u[i0]-v[j];if(cur<minv[j]){minv[j]=cur;way[j]=j0;}if(minv[j]<d){d=minv[j];j1=j;}}
      for(let j=0;j<=n;j++){if(used[j]){u[p[j]]+=d;v[j]-=d;}else minv[j]-=d;}j0=j1;}while(p[j0]!==0);
    do{const j1=way[j0];p[j0]=p[j1];j0=j1;}while(j0);}
  const a=new Array(n);for(let j=1;j<=n;j++)a[p[j]-1]=j-1;return a;   // a[유저획]=정답획
}
function alignFree(U,T){
  const n=U.length;const C=U.map(u=>T.map(t=>scost(u,t).c));const a=hungarian(C);
  let cost=0,inv=0;for(let i=0;i<n;i++){cost+=C[i][a[i]];for(let k=i+1;k<n;k++)if(a[k]<a[i])inv++;}
  return{cost:cost+inv*ORDER_PEN,assign:a,inv};
}
function sBox(SS){let x0=1e9,y0=1e9,x1=-1e9,y1=-1e9;SS.forEach(st=>st.forEach(([x,y])=>{if(x<x0)x0=x;if(x>x1)x1=x;if(y<y0)y0=y;if(y>y1)y1=y;}));
  return{cx:(x0+x1)/2,cy:(y0+y1)/2,s:Math.max(x1-x0,y1-y0,0.06)};}
function prepUser(strokes){const R=strokes.map(st=>resamplePts(st));return{abs:R,box:sBox(R),fit:fitBox(R,0.12)};}
function boxTo(P,T,k){   // 정답 앞 k획의 상자에 맞춰 옮기고 늘림 (늘림 0.6~1.6배) + 많이 옮길수록 아주 조금 감점
  const bt=T.pre[k-1],bu=P.box;
  const full=k>=T.abs.length,sc=Math.max(full?1/BOX_SC_MAX:0.6,Math.min(full?BOX_SC_MAX:1.6,bt.s/bu.s));   // 다 쓴 글자는 작게/크게 써도 맞춰 봄
  const U=P.abs.map(st=>st.map(([x,y])=>[(x-bu.cx)*sc+bt.cx,(y-bu.cy)*sc+bt.cy]));
  // 다 쓴 글자: 위치·크기 차이에 너그럽게 / 덜 쓴 글자: 앞 몇 획만으로 맞춘 거라 위치·크기 차이를 더 따짐
  const part=k<T.abs.length,kp=part?BOX_PART_K:0.04,ks=part?BOX_PART_S:0.02;
  return{U,pen:kp*Math.hypot(bt.cx-bu.cx,bt.cy-bu.cy)+ks*Math.abs(Math.log(sc))};
}
for(const c in TPL){const A=TPL[c].abs;TPL[c].pre=A.map((_,k)=>sBox(A.slice(0,k+1)));}
function matchChar(P,c){
  const T=TPL[c];if(!T)return 9;
  const n=P.abs.length,m=T.abs.length,B=boxTo(P,T,Math.min(n,m));
  let best=Math.min(alignDP(P.abs,T.abs),alignDP(B.U,T.abs)+B.pen);
  if(n<m&&n>=m-2){const F=boxTo(P,T,m);best=Math.min(best,alignDP(F.U,T.abs)+F.pen);}   // 획을 이어 써서 획 수가 적을 때: 글자 전체 상자에 맞춤
  if(n===m)best=Math.min(best,alignFree(P.abs,T.abs).cost/n,alignFree(B.U,T.abs).cost/n+B.pen);
  return best;
}
function recognizeIn(strokes,list,k=20){
  if(!strokes.length)return[];
  const P=prepUser(strokes),n=P.abs.length;
  const R=list.filter(c=>TPL[c]&&TPL[c].abs.length>=n-2).map(c=>({c,d:matchChar(P,c),m:TPL[c].abs.length}));
  // 쓴 획수 그대로 '다 쓴' 글자가 잘 맞으면, 아직 덜 쓴 글자(획이 더 남은 글자)보다 앞에 둔다
  // 예) 가로획 하나 → 一(완성)이 二·土(첫 획만 쓴 상태)보다 먼저
  const bc=Math.min(...R.filter(r=>r.m===n).map(r=>r.d),9);
  if(bc<=CMP_T)R.forEach(r=>{if(r.m>n)r.d+=CMP_X;});
  return R.sort((a,b)=>a.d-b.d).slice(0,k).map(r=>({c:r.c,d:r.d,s:Math.exp(-r.d/0.1)}));
}
const recognize=strokes=>recognizeIn(strokes,S.owned);

/* ======================================================================
   손글씨 인식 v3 · Google ML Kit Digital Ink (앱에서만, plugins/digital-ink)
   - 무슨 글자인가 = ML Kit 후보 순위 / 획수·획순·방향 피드백 = 위의 diagWrite·strokeFeedback (그대로)
   - 앱이 아니거나(웹), 모델을 아직 안 받았거나, 인식이 실패하면 null → 부르는 쪽이 기존 획 비교(recognizeIn)로 대신
   - 모델(일본어, 약 20MB)은 처음 한 번 내려받기 → 그 뒤 오프라인
   ====================================================================== */
const MLK=(()=>{
  const P=()=>NATIVE.DigitalInk,LANG='ja',subs=new Set();
  let state=P()?'check':'off';   // off(웹) · check · none(모델 없음) · dl(받는 중) · ready · fail
  const set=s=>{state=s;subs.forEach(f=>{try{f(s);}catch(e){}});};
  async function check(){if(!P())return set('off');try{const r=await P().status({lang:LANG});set(r&&r.downloaded?'ready':'none');}catch(e){set('fail');}}
  async function download(){if(!P())throw new Error('앱에서만 받을 수 있어요');if(state==='dl')return;set('dl');
    try{await P().download({lang:LANG});set('ready');}catch(e){set('none');throw e;}}
  // strokes: 0~1 좌표 [[x,y,t?],...] / size: 쓰기 칸 한 변(px) → 게임에 있는 한 글자 후보만 순서대로(최대 10개), 못 쓰면 null
  async function cands(strokes,size){
    if(state!=='ready'||!strokes||!strokes.length)return null;
    try{const r=await P().recognize({lang:LANG,width:size,height:size,
        strokes:strokes.map(st=>st.map(p=>p.length>2?[p[0]*size,p[1]*size,Math.round(p[2])]:[p[0]*size,p[1]*size]))});
      const out=[];(r&&r.candidates||[]).forEach(x=>{const t=String(x.text||'').trim();if([...t].length===1&&D[t]&&!out.includes(t))out.push(t);});
      return out;}
    catch(e){if(e&&e.code==='NO_MODEL')set('none');return null;}}
  return{check,download,cands,get state(){return state;},ready:()=>state==='ready',on:f=>subs.add(f),off:f=>subs.delete(f)};
})();
MLK.check();
async function mlkGet(){if(MLK.state==='dl')return false;toast('📥 손글씨 인식 모델을 받고 있어요…');
  try{await MLK.download();toast('✓ 다 받았어요 · 이제 쓴 글자를 더 정확하게 알아봐요');return true;}
  catch(e){toast('모델을 받지 못했어요 · 인터넷 연결을 확인하고 설정에서 다시 받아 주세요');return false;}}
// 쓰기 칸 위 안내 한 줄: 앱인데 모델을 아직 안 받았을 때만 · '나중에'를 누르면 앱을 다시 켤 때까지 안 보임
let mlkLater=false;
function mlkOffer(anchor){if(MLK.state!=='none'||mlkLater||!anchor)return;
  const w=document.createElement('div');w.className='mlkOffer';
  w.innerHTML='<span>🧠 더 정확한 손글씨 인식을 받을까요? <small>약 20MB · 한 번만</small></span><button class="go">받기</button><button class="later">나중에</button>';
  w.querySelector('.later').onclick=()=>{mlkLater=true;w.remove();};
  w.querySelector('.go').onclick=async()=>{w.querySelector('.go').disabled=true;w.querySelector('span').textContent='받는 중… 잠시만요';if(await mlkGet())w.remove();else w.querySelector('.go').disabled=false;};
  anchor.before(w);}
// ML Kit이 모를 수 있는 글자: 상용한자가 아닌 부품·부수(冃·丶·亻…)와 비상용 글자 258자 → ML Kit 후보에 없으면 기존 획 비교로 판정
const MLK_WEAK=new Set([...'艹儿冃丶宀攵頁⻌彳阝气广厂豕襾叚夂亥卩丨冂开厶尸聿廴僉鬲夬匕丿奚丂囗瓜隹壴咼匸勹乀冖帚丩艮菫其爰而辰彑弋疒癶滕卯虍亦鼠彔侖龍尞娄坴夌离粦莫毋豸勿宓菐咅辟并甫畐复夆奞弗夋乍彡爿冋巽埶尭疋攸叟尗巛桼卬厓翟襄屰或寅昷甬袁韋幺兪茲匚氐啇亅也冫凵冘乇敝劦蒦乎隺奐睘匃舛禸焚昌沐圭杏李焱吠亘从佰兀兌关吾坐妾孟帛庄朋歹沓羔肋胡朮吅哭喿澡哥禾殳曷咸廿弘隶冓盍亢桀圣竟苟戈廾卦扣亠喬乂尹躬几匀无屮洛酉栗弯曼肓罔苜戍皃戊尃卜溥髟釆潘屏逢孚卉賁巴它吊胥夭朔馭孰戠勺昜彖云敖于禺戉戌酋愈閏壬朿此咨戔冉戎敕仔隼之窄楚允尤荅彭扁赫縣夾昏芒董匈呑']);
// ML Kit 후보(ml)로 본 '정답 c를 맞게 썼나': 1위면 맞음 · 3위 안이면 획수가 맞고 앞 순위에 헷갈리는 짝(土↔士 등)이 없을 때만
function mlRankOk(ml,c,n){const i=ml.indexOf(c);if(i===0)return true;if(i<0||i>2||n!==(STROKES[c]||0))return false;
  return!ml.slice(0,i).some(x=>(LOOK[c]||[]).includes(x));}
// ML Kit이 모르는 글자(MLK_WEAK)를 기존 방식으로 판정할 때 막는 경우: ML Kit 1위가 훨씬 단순한 글자 (예: 冃를 가로획 하나+점으로 씀 → 一)
const mlSimpler=(ml,c)=>!!ml.length&&ml[0]!==c&&(STROKES[ml[0]]||0)<(STROKES[c]||0)-1;
// 정답 글자가 정해진 채점(단어장 써 보기·도면 따라 쓰기): {ok, by:'ml'|'old', ml(후보 또는 null)}
async function inkJudge(strokes,c,size,oldOk){
  const ml=await MLK.cands(strokes,size);
  if(ml){if(mlRankOk(ml,c,strokes.length))return{ok:true,by:'ml',ml};
    if(!MLK_WEAK.has(c)||mlSimpler(ml,c))return{ok:false,by:'ml',ml};}
  return{ok:!!oldOk(),by:'old',ml};
}
// 아직 없는 한자: 왜 못 쓰는지 안내
function lockInfo(c){
  const st=cstage(c);
  if(st>S.stage){const n=STAGES[st].n,k=n.charCodeAt(n.length-1)-0xAC00,jo=k>=0&&k<11172&&k%28?'을':'를';
    return`${st}단계 '${n}'${jo} 해방해야 해요 (합성 ${Math.max(0,STAGES[st].need-compCount())}자 더)`;}
  return'아직 만들지 않았어요 · 부품을 합성해서 얻어 보세요';
}
const lockShort=c=>cstage(c)>S.stage?`🔒 ${cstage(c)}단계`:'🔒 합성';
// 추천을 믿을 만한가: 충분히 썼거나, 1등이 2등보다 확실히 나을 때
function confident(res,n){if(!res.length)return false;const top=res[0];if(top.d>0.15)return false;   // 모양이 너무 안 맞으면 추천 안 함
  return n>=Math.min(3,STROKES[top.c]||3)||(res[1]?res[1].d-top.d>0.035:true);}
// 써 보기 채점: 모양이 틀렸는지(어느 획이), 모양은 맞는데 획순·방향이 틀렸는지 알려줌
const DG_AVG=0.085,DG_MAX=0.16,DG_BAD=0.13,DG_REV=0.05;
// 두 부품 글자를 부품 자리만 바꿔 썼는지: 쓴 획을 부품 획수대로 나눠 각 덩어리가 어느 부품 모양인지 보고, 그 부품이 정해진 쪽(POS)에 있는지 확인
function partSwap(strokes,c){
  const cp=COMP.find(x=>x.c===c),ps=POS[c];if(!cp||!ps||cp.p.length!==2)return'';
  const [a,b]=cp.p;if(a===b||!TPL[a]||!TPL[b])return'';
  const na=TPL[a].abs.length,nb=TPL[b].abs.length;if(na+nb!==strokes.length)return'';
  const ax=ps[0]==='L'&&ps[1]==='R'?0:ps[0]==='T'&&ps[1]==='B'?1:-1;if(ax<0)return'';
  const d=(st,ch)=>matchChar(prepUser(st),ch),cen=st=>{const q=sBox(st.map(x=>resamplePts(x)));return ax?q.cy:q.cx;};
  let best=null;
  for(const k of new Set([na,nb])){const s1=strokes.slice(0,k),s2=strokes.slice(k);
    const opts=[];if(k===na){const x=d(s1,a),y=d(s2,b);opts.push({A:s1,B:s2,c:x+y,m:Math.max(x,y)});}if(k===nb){const x=d(s1,b),y=d(s2,a);opts.push({A:s2,B:s1,c:x+y,m:Math.max(x,y)});}
    opts.forEach(o=>{if(!best||o.c<best.c){best&&(best.alt=Math.min(best.alt??9,best.c));o.alt=best?Math.min(best.alt??9,best.c):9;best=o;}else best.alt=Math.min(best.alt??9,o.c);});}
  if(!best||best.m>0.1||best.alt-best.c<0.03)return'';   // 두 덩어리가 각각 부품 모양과 잘 맞고, 어느 쪽인지 분명할 때만
  if(cen(best.B)-cen(best.A)>-0.08)return'';   // a 모양이 b 모양보다 앞(왼쪽/위)에 있으면 정상
  const w=ax?['위','아래']:['왼쪽','오른쪽'];
  return`부품 자리가 바뀌었어요 · <span class="hzf">${a}</span> ${w[0]}, <span class="hzf">${b}</span> ${w[1]}`;
}
// ml: ML Kit 후보(있으면). ML Kit이 판정했으면(mlNo=ML Kit이 '아님') 모양은 기존 기준값과 상관없이 틀림으로
function diagWrite(strokes,c,recOk,ml,mlNo){
  const T=TPL[c];if(!T)return{kind:recOk?'ok':'shape',msgs:[]};
  const P=prepUser(strokes),n=P.abs.length,m=T.abs.length;
  if(n!==m)return{kind:'shape',msgs:[n<m?`획이 ${m-n}개 모자라요`:`획이 ${n-m}개 많아요`]};
  const sw=partSwap(strokes,c);if(sw)return{kind:'shape',msgs:[sw]};   // 부품 자리만 바꿔 쓴 경우(明 → 月日)
  const A=alignFree(P.fit,T.fit),B=alignFree(P.abs,T.abs),useA=A.cost<=B.cost,R=useA?A:B,U=useA?P.fit:P.abs,TT=useA?T.fit:T.abs;
  const per=R.assign.map((j,i)=>{const f=sdist(U[i],TT[j]),r=sdist(U[i],srev(TT[j]));return{i,j,d:Math.min(f,r),rev:f-r>DG_REV};});
  const avg=per.reduce((s,q)=>s+q.d,0)/n,mx=Math.max(...per.map(q=>q.d));
  if(!recOk&&(mlNo||avg>DG_AVG||mx>DG_MAX)){
    const bad=per.filter(q=>q.d>DG_BAD).sort((a,b)=>b.d-a.d).slice(0,3).map(q=>q.j+1).sort((a,b)=>a-b);
    const msgs=[];if(bad.length)msgs.push(`${bad.join('·')}번 획의 모양이나 위치가 달라요`);
    if(ml&&ml.length){if(ml[0]!==c)msgs.push(`<span class="hzf">${ml[0]}</span>처럼 보여요`);}
    else{const top=recognizeIn(strokes,[...new Set([...S.owned,c])],1)[0];if(top&&top.c!==c&&top.d<0.1)msgs.push(`<span class="hzf">${top.c}</span>처럼 보여요`);}
    if(!msgs.length)msgs.push('전체 모양이 정답과 달라요');
    return{kind:'shape',msgs};}
  const msgs=[],k=R.assign.findIndex((j,i)=>j!==i);
  if(k>=0)msgs.push(`${k+1}번 획 차례에 ${R.assign[k]+1}번 획을 먼저 썼어요`);
  const rv=per.filter(q=>q.rev).map(q=>q.j+1).sort((a,b)=>a-b);if(rv.length)msgs.push(`${rv.slice(0,3).join('·')}번 획을 반대 방향으로 그었어요`);
  return{kind:msgs.length?'order':'ok',msgs};
}
// 1등 후보에 대한 획 피드백 (획수가 같을 때만)
function strokeFeedback(strokes,c){
  const T=TPL[c];if(!T||T.abs.length!==strokes.length)return'';
  const P=prepUser(strokes);const A=alignFree(P.fit,T.fit),B=alignFree(P.abs,T.abs);const R=A.cost<=B.cost?A:B,U=A.cost<=B.cost?P.fit:P.abs,TT=A.cost<=B.cost?T.fit:T.abs;
  const rev=[];R.assign.forEach((j,i)=>{if(scost(U[i],TT[j]).rev)rev.push(j+1);});
  const msgs=[];if(R.inv)msgs.push('획순이 조금 달라요');if(rev.length)msgs.push(`${rev.slice(0,3).join('·')}번째 획 방향이 반대예요`);
  return msgs.join(' · ');
}

/* ======================================================================
   한자 쓰기 다이얼로그 (+ 플로팅 버튼)
   ====================================================================== */
$('#fab').onclick=openWriter;
function openWriter(){
  const d=openDlg(`<div class="dlg">
    <div class="dlg-h"><b>한자 쓰기</b><button class="xbtn" aria-label="닫기">✕</button></div>
    <div class="padwrap"><canvas id="pad"></canvas><div class="scount zero" id="scount">0획</div></div>
    <div class="guideLbl" id="guideLbl"></div>
    <div class="wStatus" id="wStatus"></div>
    <div class="tools"><button id="undoBtn">↶ 되돌리기</button><button id="clrBtn">지우기</button></div>
    <div class="bpHead"><b>📐 내 도면</b><span id="bpHint"></span><div class="bpSort" id="bpSort"><button data-k="rad">부수별</button><button data-k="str">획수</button><button data-k="new">최근</button></div><button class="bpQBtn" id="bpQBtn" aria-label="도면 찾기">🔍</button></div>
    <div class="bpQ bookS" id="bpQ" hidden><span class="qi">🔍</span><input id="bpQIn" type="search" placeholder="한자 · 뜻 · 음 · ひらがな로 찾기" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="search"><button class="qx" aria-label="지우기">✕</button></div>
    <div class="bpgrid" id="bpGrid"></div>
  </div>`);
  mlkOffer(d.querySelector('.padwrap'));
  const cv=d.querySelector('#pad'),SZ=Math.min(window.innerWidth-60,280),dpr=window.devicePixelRatio||1;
  cv.style.width=cv.style.height=SZ+'px';cv.width=cv.height=Math.round(SZ*dpr);
  d.querySelector('.padwrap').style.setProperty('--pad',SZ+'px');
  const ctx=cv.getContext('2d');ctx.scale(dpr,dpr);
  let strokes=[],guide=null,recT,lastRes=[],allRes=[],lockSet=new Set(),lockTop=null,okChar=null,mlRes=null,updGen=0;   // mlRes = ML Kit 후보(앱에서만)
  // 추천을 믿을 만한가: ML Kit이면 1위가 가진 한자일 때, 아니면 기존 기준(confident)
  const isConf=()=>mlRes?!!mlRes.length&&S.owned.includes(mlRes[0]):confident(lastRes,strokes.length);
  const OK_D=0.085,OK_GAP=0.012;   // '잘 쓴 글씨' 기준: 점수 0.085 이하 + 2등과 차이
  const sc=d.querySelector('#scount'),grid=d.querySelector('#bpGrid'),status=d.querySelector('#wStatus');
  function countStrokes(){const n=strokes.length;sc.textContent=`${n}획`+(guide&&STROKES[guide]?` / ${STROKES[guide]}획`:'');sc.classList.toggle('zero',!n);
    sc.classList.add('bump');setTimeout(()=>sc.classList.remove('bump'),150);}
  function draw(){
    ctx.clearRect(0,0,SZ,SZ);
    ctx.save();ctx.strokeStyle='rgba(184,56,43,.28)';ctx.lineWidth=1.2;ctx.setLineDash([6,6]);
    ctx.beginPath();ctx.moveTo(SZ/2,8);ctx.lineTo(SZ/2,SZ-8);ctx.moveTo(8,SZ/2);ctx.lineTo(SZ-8,SZ/2);ctx.stroke();ctx.restore();   // 十 칸
    if(guide){ctx.font=`700 ${SZ*0.8}px ${HZF}`;ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillStyle='rgba(31,79,122,.15)';ctx.fillText(guide,SZ/2,SZ/2);}
    ctx.strokeStyle='#2b1d12';ctx.lineWidth=SZ*0.045;ctx.lineCap='round';ctx.lineJoin='round';
    ctx.fillStyle='#2b1d12';
    strokes.forEach(st=>{
      // 제자리에서 톡 찍은 획: 길이가 0인 선은 기기에 따라 안 그려지므로 점(원)으로 직접 칠함
      let len=0;for(let i=1;i<st.length;i++)len+=Math.hypot(st[i][0]-st[i-1][0],st[i][1]-st[i-1][1]);
      if(len*SZ<1.5){ctx.beginPath();ctx.arc(st[0][0]*SZ,st[0][1]*SZ,ctx.lineWidth/2,0,Math.PI*2);ctx.fill();return;}
      ctx.beginPath();st.forEach(([x,y],i)=>i?ctx.lineTo(x*SZ,y*SZ):ctx.moveTo(x*SZ,y*SZ));ctx.stroke();});
  }
  // 도면 목록: 아무것도 안 썼으면 단계 순서, 쓰면 비슷한 순서로 다시 정렬
  const baseOrder=()=>{const o=[...S.owned];return o.sort((a,b)=>cstage(a)-cstage(b)||(D[b].base?1:0)-(D[a].base?1:0));};
  // 칸이 비었을 때 도면 묶음: 부수별(사전식 부수) · 획수 · 단계 · 최근 얻은 순
  function groups(){
    const k=S.bpSort||'rad',own=[...S.owned],idx=c=>own.indexOf(c),byStage=(a,b)=>cstage(a)-cstage(b)||idx(a)-idx(b);
    if(k==='new')return[{items:own.reverse()}];
    const G=new Map(),put=(key,c)=>{if(!G.has(key))G.set(key,[]);G.get(key).push(c);};
    if(k==='rad'){
      own.forEach(c=>put(radOf(c),c));
      return[...G].sort((a,b)=>cstage(a[0])-cstage(b[0])||Object.keys(D).indexOf(a[0])-Object.keys(D).indexOf(b[0])).map(([r,L])=>({key:'r'+r,
        head:`<span class="h">${r}</span>${(v=>v?`<span class="v">${v}</span>`:'')(L.map(c=>D[c].v).find(v=>v&&v[0]===r)?.[1])} ${ko(r)}`,   // 그룹 안에서 실제로 쓰인 변형(亻·氵…)만
        items:L.sort((a,b)=>(a===r?-1:b===r?1:0)||byStage(a,b))}));}
    if(k==='str'){own.forEach(c=>put(STROKES[c]||0,c));return[...G].sort((a,b)=>a[0]-b[0]).map(([n,L])=>({key:'s'+n,head:`<b>${n}획</b>`,items:L.sort(byStage)}));}
    return[{items:own}];
  }
  function order(){
    if(guide)return[guide,...baseOrder().filter(c=>c!==guide)];
    if(!strokes.length)return baseOrder();
    // 쓴 모양과 비슷한 순서: 가진 한자 + 비슷한 상위권 중 아직 없는 한자(빨간색)
    const own=c=>S.owned.includes(c),n=strokes.length;
    const top=mlRes?[...mlRes.filter(own),...allRes.map(r=>r.c).filter(c=>own(c)&&!mlRes.includes(c))]   // ML Kit 후보 먼저, 나머지는 기존 획 비교 순서
      :allRes.filter(r=>own(r.c)||lockSet.has(r.c)).map(r=>r.c);
    const rest=baseOrder().filter(c=>!top.includes(c)).sort((a,b)=>Math.abs((STROKES[a]||0)-n)-Math.abs((STROKES[b]||0)-n));
    return[...top,...rest];
  }
  const sortBar=d.querySelector('#bpSort');
  // 화면이 낮은 폰에서 창이 넘치지 않게: 남는 높이만큼만 도면 목록을 보여 줌
  const fitGrid=()=>{if(!d.isConnected)return;grid.style.maxHeight='';
    if(d.classList.contains('searching')){   // 검색 중: 키보드 위로 보이는 높이까지만
      const vv=window.visualViewport,bottom=vv?vv.offsetTop+vv.height:innerHeight;
      grid.style.maxHeight=Math.max(90,Math.min(320,bottom-grid.getBoundingClientRect().top-16))+'px';return;}
    const over=d.scrollHeight-d.clientHeight;
    if(over>0)grid.style.maxHeight=Math.max(100,grid.clientHeight-over-2)+'px';};
  setTimeout(fitGrid,30);addEventListener('resize',fitGrid);
  window.visualViewport&&visualViewport.addEventListener('resize',()=>setTimeout(fitGrid,30));
  sortBar.querySelectorAll('button').forEach(b=>b.onclick=()=>{S.bpSort=b.dataset.k;save();renderGrid();grid.scrollTop=0;});
  // 도면 찾기: 도감 검색과 같은 방식(한자·뜻·음·초성·히라가나), 가진 도면 안에서만
  let bpQ='';const qBox=d.querySelector('#bpQ'),qIn=d.querySelector('#bpQIn');
  const searching=on=>{d.classList.toggle('searching',on);d.scrollTop=0;fitGrid();setTimeout(fitGrid,350);};   // 키보드가 다 올라온 뒤 한 번 더
  d.querySelector('#bpQBtn').onclick=()=>{const show=qBox.hidden,qb=d.querySelector('#bpQBtn');qBox.hidden=!show;qb.classList.toggle('on',show);
    qb.textContent=show?'✕ 검색 끄기':'🔍';qb.setAttribute('aria-label',show?'검색 끄기':'도면 찾기');   // 켜져 있을 땐 끄기 버튼으로
    if(show){searching(true);qIn.focus();}else{qIn.value='';bpQ='';qBox.classList.remove('has');qIn.blur();searching(false);renderGrid();}};
  qIn.onfocus=()=>searching(true);
  qIn.oninput=()=>{bpQ=qIn.value;qBox.classList.toggle('has',!!bpQ.trim());renderGrid();};
  qIn.onkeydown=e=>{if(e.key==='Enter')qIn.blur();if(e.key==='Escape'&&qIn.value){e.stopPropagation();qIn.value='';qIn.oninput();}};
  qBox.querySelector('.qx').onclick=()=>{qIn.value='';qIn.oninput();qIn.focus();};
  function renderGrid(){
    const sr=bpQ.trim()?bookSearch(bpQ):null,ord=Object.keys(D);
    const list=sr?[...sr.hits.keys()].filter(c=>S.owned.includes(c)).sort((a,b)=>sr.hits.get(a)-sr.hits.get(b)||cstage(a)-cstage(b)||ord.indexOf(a)-ord.indexOf(b)):order();
    const rec=!sr&&!guide&&strokes.length&&!lockTop&&isConf()?list[0]:null;
    const cardH=c=>{const lk=lockSet.has(c);
      return`<button class="bpc ${lk?'lock':''} ${c===guide?'sel':''} ${c===rec?'rec':''} ${c===okChar?'ok':''}" data-c="${c}"><span class="n">${STROKES[c]||''}</span><span class="g">${c}</span><span class="k">${lk?lockShort(c):ko(c)}</span></button>`;};
    const flat=sr||guide||strokes.length,fold=S.bpFold||(S.bpFold={});
    if(!['rad','str','new'].includes(S.bpSort))S.bpSort='rad';
    d.querySelector('.bpHead').classList.toggle('writing',!!flat);sortBar.querySelectorAll('button').forEach(b=>b.classList.toggle('on',b.dataset.k===S.bpSort));
    // 묶음마다 상자를 따로 → 머리글은 자기 묶음 안에서만 위에 붙고, 묶음이 끝나면 같이 밀려 올라감
    const G=flat?null:groups(),grouped=G&&G.some(g=>g.head!=null);grid.classList.toggle('grouped',!!grouped);
    const noneMsg=()=>{const miss=[...sr.hits.keys()].filter(c=>!S.owned.includes(c)).length,qq=bpQ.trim().replace(/[&<>"']/g,'');
      return`<div class="bpNone">'${qq}'에 맞는 도면이 없어요${miss?`<br>아직 못 만든 한자 ${miss}자 · 도감에서 뜻을 볼 수 있어요`:''}</div>`;};
    grid.innerHTML=sr&&!list.length?noneMsg():!grouped?(flat?list:G[0].items).map(cardH).join(''):G.map(g=>`<div class="bpGroup"><div class="bpSec ${fold[g.key]?'fold':''}" data-k="${g.key}"><span class="car">▼</span>${g.head}<i>${g.items.length}</i></div>${fold[g.key]?'':`<div class="bpCards">${g.items.map(cardH).join('')}</div>`}</div>`).join('');
    grid.querySelectorAll('.bpSec').forEach(h=>h.onclick=()=>{const k=h.dataset.k;fold[k]=!fold[k];if(!fold[k])delete fold[k];save();const y=grid.scrollTop;renderGrid();grid.scrollTop=y;});
    grid.scrollTop=0;
    d.querySelector('#bpHint').textContent=sr?`찾은 도면 ${list.length}개`:okChar?'초록 도면을 누르면 바로 추가돼요':guide?'같은 도면을 다시 누르면 꺼져요':strokes.length?'쓴 모양과 비슷한 순서 · 꾹 누르면 획순':(S.bpSort||'rad')==='rad'?'부수를 누르면 접혀요 · 꾹 누르면 획순':`${list.length}개 · 탭하면 밑그림 · 꾹 누르면 획순`;
    let scrollAtDown=0;grid.onpointerdown=()=>{scrollAtDown=grid.scrollTop;};
    grid.querySelectorAll('.bpc').forEach(b=>{
      let lp=null,longed=false,sy=0;
      const locked=b.classList.contains('lock');
      b.addEventListener('pointerdown',e=>{longed=false;sy=e.clientY;clearTimeout(lp);if(locked)return;lp=setTimeout(()=>{longed=true;haptic('MEDIUM');showOrder(b.dataset.c);},450);});
      b.addEventListener('pointermove',e=>{if(Math.abs(e.clientY-sy)>8)clearTimeout(lp);});
      ['pointerup','pointercancel','pointerleave'].forEach(t=>b.addEventListener(t,()=>clearTimeout(lp)));
      b.addEventListener('contextmenu',e=>e.preventDefault());
      b.onclick=()=>{if(longed){longed=false;return;}if(Math.abs(grid.scrollTop-scrollAtDown)>6)return;
        const c=b.dataset.c;
        if(locked){haptic('LIGHT');toast(`🔒 <span class="hzf">${c}</span> ${ko(c)} · ${lockInfo(c)}`);return;}
        if(c===okChar){pick(c);return;}            // 잘 쓴 글씨: 지우지 않고 바로 추가
        if(d.classList.contains('searching')){qIn.blur();searching(false);}   // 검색 중에 고르면 쓰기 칸을 다시 펼침
        if(guide===c){setGuide(null);return;}freshStart(false);setGuide(c);};
    });
  }
  // 획수가 같고 모양도 맞으면 그 도면을 '잘 쓴 글씨'로 판정
  // ML Kit이 있으면(mlRes): 무슨 글자인지는 ML Kit 후보로 · ML Kit이 모르는 부품 글자(MLK_WEAK)는 기존 획 비교로
  function judge(){
    if(!strokes.length)return null;
    const n=strokes.length;
    if(mlRes){
      if(guide){if(n!==(STROKES[guide]||0))return null;if(mlRankOk(mlRes,guide,n))return guide;
        return MLK_WEAK.has(guide)&&!mlSimpler(mlRes,guide)&&judgeOld()===guide?guide:null;}
      const t=mlRes[0];
      if(t&&S.owned.includes(t)&&n===(STROKES[t]||0))return t;
      const o=judgeOld();   // ML Kit 후보에 없는 부품 글자(冃·丶 등)를 쓴 경우만 기존 방식으로
      return o&&MLK_WEAK.has(o)&&!mlRes.includes(o)&&!mlSimpler(mlRes,o)?o:null;
    }
    return judgeOld();
  }
  function judgeOld(){
    if(!strokes.length)return null;
    if(guide){const r=recognize(strokes)[0];return strokes.length===(STROKES[guide]||0)&&r&&r.c===guide&&r.d<=OK_D+0.02?guide:null;}
    const t=lastRes[0];if(!t)return null;
    if(lockTop)return null;   // 아직 없는 한자를 쓴 것 같으면 초록 표시 안 함
    if(strokes.length!==(STROKES[t.c]||0)||t.d>OK_D)return null;
    if(lastRes[1]&&lastRes[1].d-t.d<OK_GAP)return null;
    return t.c;
  }
  // 아직 없는 한자로 '확실히' 인식될 때만 안내 (도면 목록에는 넣지 않음) · 획수가 ±1인 안 가진 글자만, 조금씩 나눠 계산해서 쓰는 손을 막지 않음
  let lockGen=0;
  function lockScan(){const my=++lockGen,n=strokes.length,st=strokes.slice(),own=new Set(S.owned);
    const L=Object.keys(TPL).filter(c=>!own.has(c)&&Math.abs((STROKES[c]||0)-n)<=1),R=[];let i=0;
    const step=()=>{if(my!==lockGen)return;if(live.size)return setTimeout(step,150);   // 쓰는 중이면 기다림
      const t0=performance.now();while(i<L.length&&performance.now()-t0<10){R.push(...recognizeIn(st,L.slice(i,i+24),24));i+=24;}
      if(i<L.length)return setTimeout(step,0);
      const all=R.concat(allRes).sort((a,b)=>a.d-b.d),t=all[0];
      if(!(t&&!own.has(t.c)&&t.d<=OK_D&&Math.abs((STROKES[t.c]||0)-n)<=1&&(!all[1]||all[1].d-t.d>=0.02)))return;
      lockTop=t.c;okChar=null;renderGrid();
      status.innerHTML=`<span class="ph lockMsg">🔒 <b class="hzf">${t.c}</b> ${ko(t.c)}</span><div class="fb">${lockInfo(t.c)}</div>`;};
    setTimeout(step,300);}
  async function update(){
    const my=++updGen;
    // ML Kit(앱에서만): 쓴 획 전체를 넘겨 후보를 받음. 그동안 또 썼으면(my≠updGen) 이 결과는 버림
    const ml=strokes.length?await MLK.cands(strokes,SZ):null;
    if(my!==updGen||!d.isConnected)return;
    mlRes=ml;
    okChar=null;lockSet=new Set();lockTop=null;
    if(!guide&&strokes.length){
      allRes=recognizeIn(strokes,S.owned,30);   // 획마다는 가진 한자만 비교(빠름) · 2,394자 전체 비교가 버벅임의 원인이었음
      lastRes=allRes;
      if(lastRes.length<5)lastRes=recognize(strokes);
      if(!mlRes)lockScan();   // 아직 없는 한자인지는 손을 멈춘 뒤에 나눠서 천천히 확인 (ML Kit이면 아래에서 바로)
      else lockGen++;
    }else{allRes=[];lockGen++;}
    okChar=judge();
    // ML Kit 1위가 아직 없는 한자(획수 ±1)면 🔒 안내
    if(mlRes&&!guide&&!okChar&&mlRes[0]&&!S.owned.includes(mlRes[0])&&TPL[mlRes[0]]&&Math.abs((STROKES[mlRes[0]]||0)-strokes.length)<=1)lockTop=mlRes[0];
    renderGrid();
    if(!guide&&lockTop){
      const c=lockTop;
      status.innerHTML=`<span class="ph lockMsg">🔒 <b class="hzf">${c}</b> ${ko(c)}</span><div class="fb">${lockInfo(c)}</div>`;
      return;
    }
    if(okChar){
      const fb=strokeFeedback(strokes,okChar);
      status.innerHTML=`<span class="ph okMsg">✓ 잘 썼어요! <b class="hzf">${okChar}</b> ${ko(okChar)} · 초록 도면을 누르면 바로 추가돼요</span>`+(fb?`<div class="fb">${fb}</div>`:'');
      haptic('LIGHT');return;
    }
    if(guide){
      const n=STROKES[guide]||0;
      if(strokes.length>=n&&strokes.length){const fb=strokeFeedback(strokes,guide),look=mlRes&&mlRes[0]&&mlRes[0]!==guide?mlRes[0]:'';
        status.innerHTML=`<span class="ph">모양이 조금 달라요 · 지우고 다시 써 보세요</span>`+(look?`<div class="fb"><span class="hzf">${look}</span>처럼 보여요</div>`:'')+(fb?`<div class="fb">${fb}</div>`:'');}
      else status.innerHTML=`<span class="ph">밑그림을 따라 써 보세요 · ${strokes.length}/${n}획</span>`;
      return;
    }
    if(!strokes.length){status.innerHTML='<span class="ph">한자를 쓰거나, 아래 도면을 골라 밑그림을 까세요</span>';return;}
    if(mlRes){   // ML Kit: 1위가 가진 한자면 '혹시?', 아니면 후보 중 가진 한자를 보여 줌
      const own=mlRes.filter(c=>S.owned.includes(c));
      if(!own.length){status.innerHTML='<span class="ph">아직 비슷한 도면이 없어요 · 계속 쓰거나 도면을 골라 보세요</span>';return;}
      if(own[0]!==mlRes[0]){status.innerHTML=`<span class="ph">계속 써 보세요 · 지금은 <b class="hzf" style="color:var(--ink)">${own.slice(0,4).join(' ')}</b> 중 하나 같아요</span>`;return;}
      const fb=strokeFeedback(strokes,own[0]);
      status.innerHTML=`<span class="ph">혹시 <b class="hzf" style="font-size:17px;color:var(--ink)">${own[0]}</b> ${ko(own[0])}? 도면을 탭해 따라 써 보세요</span>`+(fb?`<div class="fb">${own[0]}: ${fb}</div>`:'');
      return;}
    const top=lastRes[0]&&lastRes[0].c;if(!top){status.innerHTML='<span class="ph">비슷한 도면이 없어요 · 계속 써 보세요</span>';return;}
    if(!confident(lastRes,strokes.length)){
      status.innerHTML=lastRes[0].d>0.15?'<span class="ph">아직 비슷한 도면이 없어요 · 계속 쓰거나 도면을 골라 보세요</span>'
        :`<span class="ph">계속 써 보세요 · 지금은 <b class="hzf" style="color:var(--ink)">${lastRes.slice(0,4).map(r=>r.c).join(' ')}</b> 중 하나 같아요</span>`;return;}
    const fb=strokeFeedback(strokes,top);
    status.innerHTML=`<span class="ph">혹시 <b class="hzf" style="font-size:17px;color:var(--ink)">${top}</b> ${ko(top)}? 도면을 탭해 따라 써 보세요</span>`+(fb?`<div class="fb">${top}: ${fb}</div>`:'');
  }
  function pick(c){closeDlg();addTile(c);haptic('MEDIUM');toast(`<span class="hzf">${c}</span> ${ko(c)} · ${furi(c)} 을(를) 꺼냈어요`);}
  // 손가락마다 따로 획을 기록 (두 손가락이 닿아도 선이 서로 이어지지 않게)
  const clamp01=v=>Math.max(0,Math.min(1,v));
  const pt=e=>{const r=cv.getBoundingClientRect();return[clamp01((e.clientX-r.left)/r.width),clamp01((e.clientY-r.top)/r.height),Date.now()];};   // 세 번째 = 시각(ms, ML Kit용)
  const live=new Map();
  const EDGE=0.06;   // 칸 가장자리에서 시작한 터치는 폰을 쥔 손가락으로 보고 무시
  cv.addEventListener('pointerdown',e=>{
    e.preventDefault();const p=pt(e);
    if(p[0]<EDGE||p[0]>1-EDGE||p[1]<EDGE||p[1]>1-EDGE)return;
    if(live.size>=1)return;
    cv.setPointerCapture(e.pointerId);const st=[p];live.set(e.pointerId,st);strokes.push(st);draw();countStrokes();});
  cv.addEventListener('pointermove',e=>{const st=live.get(e.pointerId);if(!st)return;st.push(pt(e));draw();});
  const end=e=>{if(!live.has(e.pointerId))return;live.delete(e.pointerId);clearTimeout(recT);recT=setTimeout(update,120);};
  cv.addEventListener('pointerup',end);cv.addEventListener('pointercancel',end);
  d.querySelector('.xbtn').onclick=closeDlg;
  d.querySelector('#undoBtn').onclick=()=>{strokes.pop();draw();update();countStrokes();};
  d.querySelector('#clrBtn').onclick=()=>{strokes=[];live.clear();draw();update();countStrokes();};
  // 후보(도면)를 꾹 누르면: 획순 애니메이션
  function showOrder(c){
    const K=KV[c];if(!K)return;
    d.querySelector('.orderPop')?.remove();
    const pop=document.createElement('div');pop.className='orderPop';
    const ghost=K.strokes.map(st=>`<polyline points="${st.map(q=>q.join(',')).join(' ')}" class="og"/>`).join('');
    const lines=K.strokes.map(st=>`<polyline points="${st.map(q=>q.join(',')).join(' ')}" class="ol"/>`).join('');
    const nums=K.strokes.map((st,k)=>`<text x="${st[0][0]}" y="${st[0][1]}" class="on">${k+1}</text>`).join('');
    pop.innerHTML=`<div class="opH"><span><b class="hzf">${c}</b> ${ko(c)} · <b>${K.strokes.length}획</b></span><button class="xbtn" aria-label="닫기">✕</button></div>
      <svg viewBox="0 0 109 109"><line x1="54.5" y1="4" x2="54.5" y2="105" class="ox"/><line x1="4" y1="54.5" x2="105" y2="54.5" class="ox"/>${ghost}${lines}${nums}</svg>
      <div class="opNow" id="opNow"></div>
      <div class="opBtns"><button class="replay">↻ 다시 보기</button><button class="useBp">📐 이 도면으로 쓰기</button></div>`;
    d.querySelector('.padwrap').appendChild(pop);
    const play=()=>{
      const ls=[...pop.querySelectorAll('.ol')],ns=[...pop.querySelectorAll('.on')],now=pop.querySelector('#opNow');
      const STEP=Math.max(320,Math.min(600,5200/ls.length));
      ls.forEach((l,k)=>{const L=l.getTotalLength();l.style.strokeDasharray=L;l.style.strokeDashoffset=L;l.getAnimations().forEach(a=>a.cancel());
        l.animate([{strokeDashoffset:L},{strokeDashoffset:0}],{duration:STEP*0.8,delay:300+k*STEP,fill:'forwards',easing:'ease-in-out'});});
      ns.forEach((n,k)=>{n.getAnimations().forEach(a=>a.cancel());n.animate([{opacity:0},{opacity:1}],{duration:150,delay:300+k*STEP,fill:'forwards'});});
      now.textContent='';(pop._ts||[]).forEach(clearTimeout);
      pop._ts=ls.map((_,k)=>setTimeout(()=>{now.textContent=`${k+1}획째`;},300+k*STEP));
      pop._ts.push(setTimeout(()=>{now.textContent='완성!';},300+ls.length*STEP));
    };
    pop.querySelector('.xbtn').onclick=()=>pop.remove();
    pop.querySelector('.replay').onclick=play;
    pop.querySelector('.useBp').onclick=()=>{pop.remove();freshStart(false);setGuide(c);};
    play();
  }
  // 도면을 새로 깔 때: 칸에 써 둔 획을 지우고 처음부터
  function freshStart(){strokes.length=0;live.clear();draw();countStrokes();}
  function setGuide(c){
    guide=c;
    const g=d.querySelector('#guideLbl');
    g.innerHTML=c?`도면: <b class="hzf">${c}</b> ${ko(c)} · 따라 써 보세요<button id="gOut">바로 꺼내기</button><button id="gOff">끄기</button>`:'';
    if(c){g.querySelector('#gOut').onclick=()=>pick(c);g.querySelector('#gOff').onclick=()=>setGuide(null);}
    draw();countStrokes();renderGrid();update();
  }
  draw();renderGrid();update();
  if(document.fonts)document.fonts.load(`700 80px "Noto Serif JP"`,S.owned.join('')).then(draw).catch(()=>{});
}

/* ======================================================================
   도감
   ====================================================================== */
$('#bookBtn').onclick=()=>openBook();
function card(c){
  const x=D[c],own=S.owned.includes(c),open=cstage(c)<=S.stage;
  if(!own&&x.base)return`<button class="card locked" data-lock="${c}"><span class="q" style="opacity:.35">${c}</span><span class="k">🔒</span></button>`;
  if(!own){const can=open&&canMake(c);
    return`<button class="card locked ${can?'can':''}" data-lock="${c}"><span class="q">？</span><span class="k">${open?`${freePart(c)} + ?`:'🔒'}</span></button>`;}
  return`<button class="card ${x.base?'':'comp'}" data-c="${c}"><ruby>${c}<rt>${furi(c)}</rt></ruby><span class="k">${ko(c)}</span></button>`;
}
// ── 도감 검색: 한자 / 한국어 훈음(초성도 가능) / 히라가나·가타카나 읽기
const toHira=t=>t.replace(/[\u30a1-\u30f6]/g,ch=>String.fromCharCode(ch.charCodeAt(0)-0x60));
const CHO='ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ';
const choOf=t=>[...t].map(ch=>{const k=ch.charCodeAt(0)-0xAC00;return k>=0&&k<11172?CHO[Math.floor(k/588)]:ch;}).join('');
let BIDX=null;
function bookIdx(){
  if(BIDX)return BIDX;
  BIDX={};
  for(const c in D){const x=D[c],ko=(x.hun+x.eum).replace(/\s/g,'');
    const rd=[...(x.on||'').split('・'),...(x.kun||'').split('・')].filter(Boolean).map(toHira);
    BIDX[c]={hun:x.hun.replace(/\s/g,''),eum:x.eum,ko,cho:choOf(ko),
      full:rd.map(r=>r.replace(/\./g,'')),stem:rd.map(r=>r.split('.')[0])};}
  return BIDX;
}
function bookSearch(raw){
  const q=raw.replace(/\s/g,'').replace(/辶|辵/g,'⻌').replace(/[⻖⻏]/g,'阝').replace(/艸/g,'艹').replace(/攴/g,'攵');   // 부수 다른 모양으로 쳐도 찾게if(!q)return null;
  const I=bookIdx(),hits=new Map(),put=(c,sc)=>{if(!hits.has(c)||hits.get(c)>sc)hits.set(c,sc);};
  const hz=[...q].filter(ch=>D[ch]);
  if(hz.length){                                   // 한자로 찾기: 그 글자 + 그 글자가 들어가는 합성 한자
    hz.forEach(h=>{put(h,0);COMP.forEach(x=>{if(x.p.includes(h))put(x.c,5);});});
    return{hits,mode:'hz',hz};}
  if(/^[ㄱ-ㅎ]+$/.test(q)){                        // 초성: ㄴㅁ → 나무
    for(const c in I){const k=I[c];if(k.cho===q)put(c,0);else if(k.cho.startsWith(q))put(c,2);else if(k.cho.includes(q))put(c,3);}
    return{hits,mode:'ko'};}
  if(/[가-힣]/.test(q)){                           // 한국어 훈음: 나무목 / 나무 / 목
    for(const c in I){const k=I[c];
      if(k.ko===q)put(c,0);else if(k.hun===q||k.eum===q)put(c,1);
      else if(k.hun.startsWith(q)||k.ko.startsWith(q))put(c,2);else if(k.ko.includes(q))put(c,3);}
    return{hits,mode:'ko'};}
  const kq=toHira(q);
  if(/^[\u3040-\u309fー]+$/.test(kq)){             // 히라가나(가타카나도 받아서 바꿈): き / もく / やすむ
    for(const c in I){const k=I[c];
      if(k.full.includes(kq)||k.stem.includes(kq))put(c,0);
      else if(kq.length>1&&k.full.some(r=>r.startsWith(kq)))put(c,2);}   // 한 글자(き)는 딱 맞는 읽기만
    return{hits,mode:'kana'};}
  return{hits,mode:'none'};
}
function renderBookRes(raw){
  const r=bookSearch(raw),box=$('#bookRes'),all=$('#bookAll');
  if(!r){box.hidden=true;all.hidden=false;$('#bookSort').style.display='';return;}
  all.hidden=true;box.hidden=false;$('#bookSort').style.display='none';
  const order=Object.keys(D),rank=c=>[r.hits.get(c),S.owned.includes(c)?0:1,cstage(c),order.indexOf(c)];
  const sorted=[...r.hits.keys()].sort((a,b)=>{const A=rank(a),B=rank(b);for(let i=0;i<4;i++)if(A[i]!==B[i])return A[i]-B[i];return 0;});
  const escQ=t=>t.replace(/[&<>"']/g,m=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
  if(!sorted.length){box.innerHTML=`<div class="resNone">'${escQ(raw.trim())}'에 맞는 글자가 없어요.<br>한자(木), 뜻(나무), 음(목), 초성(ㄴㅁ), 히라가나(き)로 찾아보세요.</div>`;return;}
  const main=sorted.filter(c=>r.hits.get(c)<5),sub=sorted.filter(c=>r.hits.get(c)>=5),miss=sorted.filter(c=>!S.owned.includes(c)).length;
  box.innerHTML=`<div class="resH"><b>${sorted.length}자</b> 찾았어요${miss?` · 아직 못 얻은 글자 ${miss}자`:''}</div>
    ${main.length?`<div class="grid">${main.map(card).join('')}</div>`:''}
    ${sub.length?`<div class="resSub">${r.hz.join('·')}${r.hz.length>1?' 중 하나가':(()=>{const k=D[r.hz[0]].eum.charCodeAt(0)-0xAC00;return k>=0&&k%28?'이':'가';})()} 들어가는 합성 한자</div><div class="grid">${sub.map(card).join('')}</div>`:''}`;
  box.querySelectorAll('.card[data-c]').forEach(x=>x.onclick=()=>openDetail(x.dataset.c));
}
// 도감 부수별: 사전식 부수(radOf)로 묶고, 묶음마다 모은 수/전체 수
// ── 도감 미리 계산(캐시) · 보이는 묶음만 그리기 ──────────────────
// 글자가 어느 부수·어느 단계 묶음에 드는지와 순서는 게임 중에 안 바뀜 → 한 번만 계산해서 기억.
// 앱을 연 뒤 브라우저가 한가할 때 미리 계산해 두므로 도감을 처음 열 때도 기다리지 않음.
let _RADG=null,_STGC=null;
// 도감에 없는 부수 글자(网·乙 등)의 이름 / 숫자 글자 순서
// RADKO(도감에 없는 부수 글자 이름) → data/radko.js
const NUMS='一二三四五六七八九十百千万';
const numK=c=>{const k=NUMS.indexOf(c);return k<0?99:k;};
// 숫자 글자는 처음 나온 자리에 모아서 一二三…万 순서로
const numSort=a=>{const n=a.filter(c=>numK(c)<99).sort((x,y)=>numK(x)-numK(y));if(!n.length)return a;const at=a.findIndex(c=>numK(c)<99),rest=a.filter(c=>numK(c)===99);return[...rest.slice(0,at),...n,...rest.slice(at)];};
function radGroups(){
  if(_RADG)return _RADG;
  const order=Object.keys(D),idx=new Map(order.map((c,i)=>[c,i])),G=new Map();
  const rOf=c=>{try{return radOf(c)||c;}catch(e){return RAD[c]||c;}};
  const st=c=>{try{return D[c]?cstage(c):99;}catch(e){return 99;}};
  order.forEach(c=>{const r=rOf(c);if(!G.has(r))G.set(r,[]);G.get(r).push(c);});
  const gs=[...G].map(([r,L])=>{L.sort((a,b)=>(a===r?-1:b===r?1:0)||numK(a)-numK(b)||st(a)-st(b)||idx.get(a)-idx.get(b));
    return{r,L,s:Math.min(...L.map(st)),i:Math.min(...L.map(c=>idx.get(c))),v:L.map(c=>D[c].v).find(v=>v&&v[0]===r)};});
  gs.sort((a,b)=>a.s-b.s||a.i-b.i);
  const at=gs.findIndex(g=>numK(g.r)<99);   // 숫자 부수 묶음(一·二·四…万)도 한데 모아 숫자 순서로
  if(at>=0){const n=gs.filter(g=>numK(g.r)<99).sort((a,b)=>numK(a.r)-numK(b.r)),rest=gs.filter(g=>numK(g.r)===99);return _RADG=[...rest.slice(0,at),...n,...rest.slice(at)];}
  return _RADG=gs;
}
function stgComps(i){
  if(!_STGC){_STGC=STAGES.map(()=>[]);COMP.forEach(x=>{let s;try{s=cstage(x.c);}catch(e){return;}(_STGC[s]||(_STGC[s]=[])).push(x);});}
  return _STGC[i]||[];
}
// 카드 칸은 비워 두고 자리만 잡아 둠 → 화면 가까이 오거나 펼칠 때 채움
const lz=cs=>`<div class="grid lzGrid" data-cs="${cs.join('')}" style="min-height:${Math.ceil(cs.length/4)*86}px"></div>`;
// 도감 오른쪽 스크롤 막대: 끌어서 빨리 이동, 움직이는 동안 지금 보는 묶음(부수·단계) 이름 말풍선
function bookScroller(b){
  const sc=b.querySelector('.bookIn');if(!sc)return;
  b.querySelectorAll('.bkBar').forEach(x=>x.remove());
  const w=document.createElement('div');w.className='bkBar';w.innerHTML='<div class="bkThumb"></div><div class="bkTip"></div>';b.appendChild(w);
  const th=w.querySelector('.bkThumb'),tip=w.querySelector('.bkTip');let hideT=0,drag=false;
  const topH=()=>{const t=b.querySelector('.bookTop');return t?t.getBoundingClientRect().bottom:sc.getBoundingClientRect().top;};
  const label=()=>{const y=topH()+6;for(const s of sc.querySelectorAll('#bookSecs>section')){if(s.offsetParent&&s.getBoundingClientRect().bottom>y){const h=s.querySelector('.stgH b');if(!h)return'';const c=h.cloneNode(true);c.querySelectorAll('.car').forEach(x=>x.remove());c.querySelectorAll('.rh,.rv').forEach(x=>x.textContent+=' ');return c.textContent.replace(/\s+/g,' ').trim();}}return'';};
  const place=()=>{const r=sc.getBoundingClientRect(),t=topH();w.style.top=(t+8)+'px';w.style.height=Math.max(80,r.bottom-t-20)+'px';w.style.left=(r.right-22)+'px';};
  const upd=show=>{if(!b.classList.contains('on')||!sc.isConnected)return;const max=sc.scrollHeight-sc.clientHeight,res=b.querySelector('#bookRes');
    w.hidden=max<=200||(res&&!res.hidden);if(w.hidden)return;place();
    const y=(sc.scrollTop/max)*(w.clientHeight-th.offsetHeight);th.style.transform=tip.style.transform=`translateY(${y}px)`;
    if(show){const l=label();tip.textContent=l;tip.hidden=!l;w.classList.add('on');clearTimeout(hideT);if(!drag)hideT=setTimeout(()=>w.classList.remove('on'),1000);}};
  sc.addEventListener('scroll',()=>upd(true),{passive:true});addEventListener('resize',()=>upd(false));
  const go=e=>{const r=w.getBoundingClientRect(),k=Math.min(1,Math.max(0,(e.clientY-r.top-th.offsetHeight/2)/(r.height-th.offsetHeight)));sc.scrollTop=k*(sc.scrollHeight-sc.clientHeight);};
  th.addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();drag=true;try{th.setPointerCapture(e.pointerId);}catch(_){}w.classList.add('drag','on');});
  th.addEventListener('pointermove',e=>{if(drag)go(e);});
  const end=()=>{if(!drag)return;drag=false;w.classList.remove('drag');clearTimeout(hideT);hideT=setTimeout(()=>w.classList.remove('on'),900);};
  th.addEventListener('pointerup',end);th.addEventListener('pointercancel',end);
  w.addEventListener('pointerdown',e=>{if(e.target===w){e.stopPropagation();go(e);}});
  setTimeout(()=>upd(false),60);
}
let _lzIO=null;
function lzFill(root){
  const fill=g=>{if(g.classList.contains('done'))return;g.innerHTML=[...g.dataset.cs].map(card).join('');g.classList.add('done');g.style.minHeight='';};
  if(!('IntersectionObserver' in window)){root.querySelectorAll('.lzGrid').forEach(fill);return;}
  if(_lzIO)_lzIO.disconnect();
  _lzIO=new IntersectionObserver(es=>es.forEach(e=>{if(e.isIntersecting){fill(e.target);_lzIO.unobserve(e.target);}}),{root:root.querySelector('.bookIn'),rootMargin:'700px 0px'});
  root.querySelectorAll('.lzGrid:not(.done)').forEach(g=>_lzIO.observe(g));
}
function bookRadSecs(){
  const own=new Set(S.owned),fold=S.bookFold||{};
  return radGroups().map(({r,L,v})=>{
    const got=L.filter(c=>own.has(c)).length,nm=D[r]?ko(r):(RADKO[r]||'');
    return`<section class="radSec ${fold[r]?'fold':''}" data-r="${r}"><div class="stgH"><b><span class="car">▼</span><span class="rh">${r}</span>${v?`<span class="rv">${v[1]}</span>`:''}${nm}</b><span>${got}/${L.length}</span></div>
      ${lz(L)}</section>`;}).join('');
}
(window.requestIdleCallback||(f=>setTimeout(f,1200)))(()=>{try{stgComps(0);radGroups();}catch(e){}},{timeout:4000});
function openBook(focus){
  const b=$('#book'),cc=compCount();
  b.onclick=e=>{const k=e.target.closest('[data-lock]');if(k){openLocked(k.dataset.lock);return;}
    const o=e.target.closest('.lzGrid .card[data-c]');if(o)openDetail(o.dataset.c);};   // 나중에 채운 카드도 눌리게
  const mkSecs=()=>STAGES.map((st,i)=>{
    const comps=stgComps(i),got=comps.filter(x=>S.owned.includes(x.c)).length,open=i<=S.stage;
    return`<section class="stg ${open?'':'shut'} ${(S.bookFoldStg||{})[i]?'fold':''}" id="stg${i}" data-i="${i}">
      <div class="stgH"><b><span class="car">▼</span>${i?i+'단계 · ':''}${st.n}</b><span>${open?`합성 ${got}/${comps.length}`:`🔒 합성 ${st.need}자에 해방 (지금 ${cc}자)`}</span></div>
      <div class="sub">부수</div>${lz(numSort(st.r))}
      <div class="sub">합성 한자</div>${lz(comps.map(x=>x.c))}</section>`;}).join('');
  b.innerHTML=`<div class="bookIn">
    <div class="bookTop"><div class="bookH"><b>図 한자 도감</b><button class="xbtn" aria-label="닫기">✕</button></div>
      <div class="bookS"><span class="qi">🔍</span><input id="bookQ" type="search" placeholder="한자 · 뜻 · 음 · ひらがな로 찾기" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="search"><button class="qx" aria-label="검색어 지우기">✕</button></div>
      <div class="bpSort bookSort" id="bookSort"><button data-k="stg">단계별</button><button data-k="rad">부수별</button></div></div>
    <div id="bookRes" hidden></div>
    <div id="bookAll">
    <p style="font-size:12px;color:var(--ink2);margin:0">글자 위는 일본어 후리가나, 아래는 한국어 훈음이에요. 탭하면 해설이 나와요.<br>합성 한자를 모을수록 새 부수가 해방돼요. 지금 합성 <b>${cc}/${COMP.length}</b> · 부수 <b>${BASE.filter(x=>S.owned.includes(x.c)).length}/${BASE.length}</b></p>
    <div id="bookSecs">${S.bookSort==='rad'?bookRadSecs():mkSecs()}</div>
    <p class="credit">획 데이터: <a href="https://kanjivg.tagaini.net" target="_blank" rel="noopener">KanjiVG</a> © Ulrich Apel, CC BY-SA 3.0</p>
    <p class="center" style="margin-top:22px"><button id="resetBtn" style="border:0;background:none;color:var(--ink2);font-size:12px;text-decoration:underline">처음부터 다시 하기</button></p>
    </div>
  </div>`;
  b.classList.add('on');$('#toast').classList.remove('on');   // 보드 안내 말풍선이 검색창을 가리지 않게
  b.querySelector('.xbtn').onclick=()=>b.classList.remove('on');
  bookScroller(b);
  const bindSecs=()=>{lzFill(b);b.querySelectorAll('#bookSecs .card[data-c]').forEach(x=>x.onclick=()=>openDetail(x.dataset.c));
    b.querySelectorAll('.stg>.stgH').forEach(h=>h.onclick=()=>{const sec=h.parentNode,i=sec.dataset.i,f=S.bookFoldStg||(S.bookFoldStg={});
      if(f[i])delete f[i];else f[i]=true;sec.classList.toggle('fold',!!f[i]);save();});
    b.querySelectorAll('.radSec .stgH').forEach(h=>h.onclick=()=>{const sec=h.parentNode,r=sec.dataset.r,f=S.bookFold||(S.bookFold={});
      if(f[r])delete f[r];else f[r]=true;sec.classList.toggle('fold',!!f[r]);save();});
    b.querySelectorAll('#bookSort button').forEach(x=>x.classList.toggle('on',x.dataset.k===(S.bookSort||'stg')));};
  b.querySelectorAll('#bookSort button').forEach(x=>x.onclick=()=>{if((S.bookSort||'stg')===x.dataset.k)return;S.bookSort=x.dataset.k;save();
    b.querySelector('#bookSecs').innerHTML=S.bookSort==='rad'?bookRadSecs():mkSecs();bindSecs();b.querySelector('.bookIn').scrollTop=0;});
  b.querySelectorAll('.card[data-c]').forEach(x=>x.onclick=()=>openDetail(x.dataset.c));bindSecs();
  const q=b.querySelector('#bookQ'),qs=b.querySelector('.bookS');
  q.oninput=()=>{qs.classList.toggle('has',!!q.value);renderBookRes(q.value);b.querySelector('.bookIn').scrollTop=0;};
  q.onkeydown=e=>{if(e.key==='Enter')q.blur();if(e.key==='Escape'&&q.value){e.stopPropagation();q.value='';q.oninput();}};
  b.querySelector('.qx').onclick=()=>{q.value='';q.oninput();q.focus();};
  if(focus!=null&&S.bookSort==='rad'){S.bookSort='stg';b.querySelector('#bookSecs').innerHTML=mkSecs();bindSecs();}
  if(focus!=null&&S.bookFoldStg&&S.bookFoldStg[focus]){delete S.bookFoldStg[focus];save();const el=b.querySelector('#stg'+focus);el&&el.classList.remove('fold');}
  if(focus!=null){const el=b.querySelector('#stg'+focus);el&&setTimeout(()=>el.scrollIntoView({block:'start'}),60);}
  b.querySelector('#resetBtn').onclick=()=>{
    const d=openDlg(`<div class="dlg center"><b>처음부터 다시 할까요?</b><p style="font-size:13px;color:var(--ink2)">만든 합성 한자와 보드가 모두 사라져요.</p>
      <div class="row"><button class="ghost no">취소</button><button class="primary yes">초기화</button></div></div>`);
    d.querySelector('.no').onclick=closeDlg;
    d.querySelector('.yes').onclick=()=>{S=fresh();save();closeDlg();b.classList.remove('on');renderBoard();seedBoard();updateCount();};
  };
}
function showUnlock(stages){
  const i=stages[stages.length-1],st=STAGES[i];
  const rads=stages.flatMap(k=>STAGES[k].r);
  const opened=COMP.filter(x=>stages.includes(cstage(x.c))).length;
  const d=openDlg(`<div class="dlg center unlock">
    <div class="ulk">🔓</div>
    <div class="badge">${stages.map(k=>k+'단계').join(' · ')} 해방!</div>
    <h3 style="margin:10px 0 2px;font-size:20px">${stages.map(k=>STAGES[k].n).join(' · ')}</h3>
    <p style="font-size:13px;color:var(--ink2);margin:0 0 12px">새 부수 ${rads.length}개의 도면을 얻었어요</p>
    <div class="ugrid">${rads.map((c,k)=>`<div class="bpc" style="animation-delay:${k*70}ms"><span class="g">${c}</span><span class="k">${ko(c)}</span></div>`).join('')}</div>
    <p style="font-size:13.5px;margin:14px 0">새 부수로 만들 수 있는 합성 한자가 <b style="color:var(--seal)">${opened}자</b> 늘었어요!</p>
    <div class="row"><button class="ghost book">도감에서 보기</button><button class="primary ok">좋아요</button></div></div>`);
  haptic('HEAVY');
  d.querySelector('.ok').onclick=closeDlg;
  d.querySelector('.book').onclick=()=>{closeDlg();openBook(i);};
}
const PCOL=['#2f6f8f','#c0602b'];
const VARMAP={'亻':'人','氵':'水','忄':'心','牜':'牛','礻':'示','衤':'衣','刂':'刀','⺮':'竹','𦍌':'羊','扌':'手','灬':'火','犭':'犬','⺨':'犬','⺼':'肉','訁':'言','釒':'金','飠':'食','糹':'糸','罒':'目','𤣩':'王','⺌':'小','⻖':'阝','⻏':'阝','辶':'⻌','⻍':'⻌','艸':'艹','攴':'攵'};
function kvFigure(c){
  const K=KV[c];if(!K)return'';const x=D[c];
  const col=new Array(K.strokes.length).fill('#2b1d12');let legend='';
  if(!x.base&&K.parts.length===2){
    const used=[false,false];
    K.parts.forEach(pt=>{
      // 획 데이터의 부품을 레시피 재료와 짝짓기: 같은 글자 → 변형(亻=人 등) → 이 글자의 변형 정보(v) 순서로
      let el=VARMAP[pt.el]||pt.el;if(x.v&&x.v[1]===pt.el)el=x.v[0];if(pt.el==='月'&&x.p.includes('肉')&&!x.p.includes('月'))el='肉';
      let idx=x.p.findIndex((q,i)=>q===el&&!used[i]);const match=idx>=0;if(!match)idx=used[0]?1:0;used[idx]=true;
      const role=x.s?(x.p[idx]===x.s?'snd':'mean'):null;const color=role==='snd'?'#b8382b':role==='mean'?'#2f6f8f':PCOL[idx];
      pt.s.forEach(k=>col[k]=color);
      // 레시피 재료와 모양이 다른 부품(保의 呆, 章의 早 등)은 그 부품 자체 이름만 보여 줌
      const name=pt.el==='⻖'?'언덕 부 (왼쪽에 붙은 阝)':pt.el==='⻏'?'고을 읍 (오른쪽에 붙은 阝)'   // 阝는 붙는 쪽에 따라 뜻이 달라요
        :match?`${ko(x.p[idx])}${pt.el!==x.p[idx]?` (${x.p[idx]}의 변형)`:''}`:(D[el]?ko(el):D[pt.el]?ko(pt.el):'');
      legend+=`<div><i style="background:${color}"></i><b style="font-family:var(--hz);font-size:15px">${pt.el}</b> ${name} · ${pt.s.length}획</div>`;});
  }
  const lines=K.strokes.map((st,k)=>`<polyline points="${st.map(q=>q.join(',')).join(' ')}" fill="none" stroke="${col[k]}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>`).join('');
  const nums=K.strokes.map((st,k)=>`<text x="${st[0][0]}" y="${st[0][1]}" font-size="8" font-weight="800" text-anchor="middle" dominant-baseline="central" fill="${col[k]}" stroke="#fffdf7" stroke-width="2.5" paint-order="stroke">${k+1}</text>`).join('');
  return`<div class="kvfig"><svg viewBox="0 0 109 109">${lines}${nums}</svg><div class="lg"><b style="color:var(--ink)">획순 · 총 ${K.strokes.length}획</b>${legend||'<div>숫자 = 쓰는 순서</div>'}</div></div>`;
}
function openDetail(c,fromBoard,isNew,onClose){
  const x=D[c],T=TYPE[x.base?(x.tt||'상형'):x.t];
  const uses=COMP.filter(y=>y.p.includes(c));
  let formula='';
  if(!x.base){
    const parts=x.p.map((p,i)=>{const isS=x.s===p,isM=!!x.s&&!isS;
      return`<div class="fpart ${isS?'snd':isM?'mean':''}" ${x.s?'':`style="border-color:${PCOL[i]}"`}><div class="g">${p}</div><div class="n">${ko(p)}</div>${isS?`<div class="role">소리 · ${D[p].eum}→${x.eum}</div>`:isM?'<div class="role">뜻</div>':''}</div>`;});
    formula=`<div class="formula">${parts[0]}<span class="fop">+</span>${parts[1]}</div>
      ${x.v?`<p class="variant"><span class="hzf">${x.v[0]}</span> → <span class="hzf">${x.v[1]}</span> 모양이 바뀌어 들어갔어요</p>`:''}`;
  }
  const d=openDlg(`<div class="dlg">
    <div class="dlg-h">${isNew?'<span class="badge">새 한자 발견!</span>':'<span></span>'}<span class="dhR">${S.owned.includes(c)?NOTE.saveBtn(c):''}<button class="xbtn" aria-label="닫기">✕</button></span></div>
    <div class="center"><span class="typeb" style="background:${T.col}">${T.l}</span></div>
    <div class="big"><ruby>${c}<rt>${furi(c)}</rt></ruby></div>
    <table class="rd">
      <tr><th>한국어</th><td class="ko">${x.hun} ${x.eum}</td></tr>
      <tr><th>音読み 음독</th><td>${x.on}</td></tr>
      <tr><th>訓読み 훈독</th><td>${kunShow(x.kun)}</td></tr>
    </table>
    ${EXW[c]?`<div class="exw"><b>이 글자가 들어간 단어</b>${EXW[c].map(w=>`<div><span class="hzf">${w[0]}</span><small>${w[1]}</small><span>${w[2]}</span></div>`).join('')}</div>`:''}
    ${formula}
    ${kvFigure(c)}
    ${AI.on()?'<div class="wtabs"><button class="on" data-w="base">📖 기본 해설</button><button data-w="ai">🤖 AI 해설</button></div>':''}
    <div class="why" data-pane="base"><b>${x.tt==='통글자'?'어떤 글자일까?':x.tt==='부품'?'어디에 쓰는 부품일까?':x.base?'어떤 모양을 본떴을까?':'왜 이 부수들이 들어갔을까?'}</b><p>${x.why}</p>
      ${x.base&&x.var?`<p style="margin-top:8px;font-size:13px;color:var(--ink2)">부수로 쓰일 때: ${x.var}</p>`:''}</div>
    ${AI.on()?'<div class="wiki" data-pane="ai" hidden></div>':''}
    ${uses.length?`<div class="uses"><b>이 글자가 들어가는 합성 한자</b><br>${uses.map(y=>S.owned.includes(y.c)
      ?`<span class="hzf">${y.c}</span> ${y.hun} ${y.eum}`:`<span class="hzf">？</span> = <span class="hzf">${c}</span> + ?`).join(' · ')}</div>`:''}
    <div class="row">${fromBoard||isNew?'<button class="primary ok">확인</button>':'<button class="ghost ok">닫기</button><button class="primary out">보드에 꺼내기</button>'}</div>
  </div>`);
  const nSave=d.querySelector('.saveBtn');
  if(nSave)nSave.onclick=()=>NOTE.openSave(c,()=>{const t=document.createElement('div');t.innerHTML=NOTE.saveBtn(c);   // 저장 위치 바텀시트, 담긴 수를 아이콘에 바로 반영
      nSave.innerHTML=t.firstChild.innerHTML;nSave.classList.toggle('on',t.firstChild.classList.contains('on'));});
  afterClose=onClose||null;
  d.querySelector('.xbtn').onclick=closeDlg;d.querySelector('.ok').onclick=closeDlg;
  const out=d.querySelector('.out');if(out)out.onclick=()=>{closeDlg();$('#book').classList.remove('on');addTile(c);};
  let aiLoaded=false;
  d.querySelectorAll('.wtabs button').forEach(b=>b.onclick=()=>{
    d.querySelectorAll('.wtabs button').forEach(x=>x.classList.toggle('on',x===b));
    d.querySelectorAll('[data-pane]').forEach(p=>p.hidden=p.dataset.pane!==b.dataset.w);
    if(b.dataset.w==='ai'&&!aiLoaded){aiLoaded=true;AI.mount(d.querySelector('.wiki'),c);}
  });
}

/* ======================================================================
   AI 해설 (Gemini) — 설정에서 API 키를 인증해야 켤 수 있어요
   · 키는 이 기기(localStorage)에만 저장되고 Google API로만 전송돼요
     (앱으로 빌드할 땐 보안 저장소 플러그인으로 옮기는 걸 권장)
   · 해설은 Google 검색 연동(google_search)으로 근거를 찾고, 출처·검색 제안을 함께 보여줘요
   · 만든 해설은 기기에 저장해서 다시 부르지 않아요
   · 저장 형식은 나중에 서버(함께 쓰는 해설)로 옮기기 쉽게 { type, why, theories, parts, sound, sources, model, at } 로 맞춤
   ====================================================================== */
const AI=(()=>{
  const CK='hanja-merge-settings',AK='hanja-merge-ai';
  let CFG={aiOn:false,key:'',model:'',models:[],verifiedAt:0};
  try{Object.assign(CFG,JSON.parse(localStorage.getItem(CK))||{});}catch(e){}
  let CACHE={};try{CACHE=JSON.parse(localStorage.getItem(AK))||{};}catch(e){}
  const saveCfg=()=>{try{localStorage.setItem(CK,JSON.stringify(CFG));}catch(e){}};
  const saveCache=()=>{try{localStorage.setItem(AK,JSON.stringify(CACHE));}catch(e){}};
  const esc=t=>String(t??'').replace(/[&<>"]/g,m=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[m]));
  const verified=()=>!!(CFG.key&&CFG.verifiedAt&&CFG.model);
  const on=()=>CFG.aiOn&&verified();
  const API='https://generativelanguage.googleapis.com/v1beta/';

  async function call(path,body,key){
    let res;
    try{res=await fetch(API+path,{method:body?'POST':'GET',headers:{'x-goog-api-key':key||CFG.key,...(body?{'Content-Type':'application/json'}:{})},body:body?JSON.stringify(body):undefined});}
    catch(e){throw{kind:'network'};}
    const j=await res.json().catch(()=>({}));
    if(!res.ok)throw{kind:'http',status:res.status,msg:(j.error&&j.error.message)||res.statusText};
    return j;
  }
  function errText(e){
    if(!e)return'알 수 없는 오류가 났어요.';
    if(e.kind==='network')return'Gemini 서버에 연결하지 못했어요. 인터넷 연결을 확인해 주세요. (Claude 미리보기 화면은 보안 정책상 외부 서버에 연결할 수 없어서, 앱이나 로컬 브라우저에서 시도해야 해요.)';
    if(e.status===400&&/api key/i.test(e.msg||''))return'API 키가 올바르지 않아요. 다시 확인해 주세요.';
    if(e.status===400)return'요청이 거절됐어요: '+(e.msg||'');
    if(e.status===401||e.status===403)return'이 키로는 Gemini API를 쓸 수 없어요. 키 권한이나 사용 지역을 확인해 주세요.';
    if(e.status===429)return'사용량 한도에 걸렸어요. 잠시 뒤에 다시 시도해 주세요.';
    if(e.status>=500)return'Gemini 서버가 잠시 응답하지 않아요. 잠시 뒤에 다시 시도해 주세요.';
    return e.msg||'오류가 났어요.';
  }
  // 키 인증: 모델 목록을 받아 오면 성공. 가장 최신 Flash 모델을 기본으로.
  function pickModel(names){
    const flash=names.map(n=>{const m=n.match(/^gemini-(\d+(?:\.\d+)?)-flash$/);return m?{n,v:+m[1]}:null;}).filter(Boolean).sort((a,b)=>b.v-a.v);
    if(flash.length)return flash[0].n;
    return names.find(n=>n==='gemini-flash-latest')||names.find(n=>/flash/.test(n))||names[0]||'';
  }
  async function verify(key){
    const j=await call('models?pageSize=1000',null,key);
    const names=(j.models||[]).filter(m=>(m.supportedGenerationMethods||[]).includes('generateContent')).map(m=>m.name.replace(/^models\//,''))
      .filter(n=>/^gemini/.test(n)&&!/(image|tts|audio|live|embedding|robotics|transcribe|translate)/.test(n));
    if(!names.length)throw{kind:'http',status:403,msg:'사용 가능한 Gemini 모델이 없어요'};
    CFG.key=key;CFG.models=names;CFG.model=names.includes(CFG.model)?CFG.model:pickModel(names);CFG.verifiedAt=Date.now();saveCfg();
  }

  async function generate(c){
    const x=D[c];
    const prompt=`당신은 한자 어원 해설가입니다. 한국인 학습자를 위한 한자 게임의 도감 해설을 씁니다. Google 검색으로 자전·설문해자·어원 자료를 찾아 근거를 확인한 뒤 답하세요.
글자: ${c} (일본 신자체 기준)
한국어 훈음: ${x.hun} ${x.eum} / 일본어 음독: ${x.on} / 훈독: ${x.kun||'없음'}
게임 데이터의 짜임: ${x.base?'기본 부수(상형·지사 계열)':x.p.join(' + ')}

아래 형식의 JSON 하나만 \`\`\`json 코드 블록으로 답하세요.
{"type":"상형|지사|회의|형성|회의·형성 중 하나","parts":[구성 부품, 기본 부수면 []],"meaning_part":"뜻을 맡은 부품 또는 null","sound_part":"소리를 맡은 부품 또는 null","why":"왜 이런 모양·부품 조합인지 한국어 2~4문장","theories":[{"name":"설 이름(예: 설문해자, 갑골문 연구, 민간 풀이)","text":"한 문장"}],"confidence":"high|medium|low"}
규칙: 확인되지 않은 내용은 지어내지 말고 "설이 갈려요"라고 쓰세요. 학설이 여럿이면 theories에 나누세요. 민간 풀이는 민간 풀이라고 밝히세요. 변형 부수(氵 亻 忄 등)는 원래 글자(水 人 心)로 적으세요.`;
    const body={contents:[{role:'user',parts:[{text:prompt}]}],tools:[{google_search:{}}]};
    let j,searched=true;
    try{j=await call(`models/${encodeURIComponent(CFG.model)}:generateContent`,body);}
    catch(e){if(e.kind==='http'&&e.status===400&&/search|tool/i.test(e.msg||'')){searched=false;delete body.tools;j=await call(`models/${encodeURIComponent(CFG.model)}:generateContent`,body);}else throw e;}
    const cand=(j.candidates||[])[0]||{};
    const text=((cand.content||{}).parts||[]).map(p=>p.text||'').join('');
    const m=text.match(/\{[\s\S]*\}/);if(!m)throw{kind:'parse'};
    let v;try{v=JSON.parse(m[0]);}catch(e){throw{kind:'parse'};}
    const gm=cand.groundingMetadata||{};
    const seen=new Set(),sources=(gm.groundingChunks||[]).map(ch=>ch.web).filter(w=>w&&w.uri&&!seen.has(w.uri)&&seen.add(w.uri)).slice(0,6).map(w=>({uri:w.uri,title:w.title||w.uri}));
    const types=['상형','지사','회의','형성','회의·형성'];
    const norm=ps=>(ps||[]).map(p=>VARMAP[p]||p).sort().join('+');
    const partsOk=x.base||norm(v.parts)===[...x.p].sort().join('+');
    return{type:types.includes(v.type)?v.type:'',why:String(v.why||'').trim(),
      theories:Array.isArray(v.theories)?v.theories.filter(t=>t&&t.text).slice(0,4).map(t=>({name:String(t.name||'설'),text:String(t.text)})):[],
      parts:v.parts||[],sound:v.sound_part||null,confidence:v.confidence||'',partsOk,
      sources,suggest:(gm.searchEntryPoint&&gm.searchEntryPoint.renderedContent)||'',queries:gm.webSearchQueries||[],
      searched,model:CFG.model,at:Date.now(),kind:'ai'};
  }

  function card(r,c){
    const fmt=t=>{try{return new Date(t).toLocaleDateString('ko-KR',{month:'short',day:'numeric'});}catch(e){return'';}};
    return`<div class="wcard">
      <div class="wmeta"><span class="wkind k-ai">🤖 AI 해설</span><span>${esc(r.model)} · ${fmt(r.at)}${r.searched?` · 검색 ${r.sources.length}건 참고`:' · 검색 없이 작성'}</span></div>
      ${r.type?`<div class="wtype">${esc(r.type)}${r.sound?` · 소리 부품 <b class="hzf">${esc(r.sound)}</b>`:''}</div>`:''}
      ${r.partsOk?'':`<p class="wwarn">AI는 짜임을 ${esc((r.parts||[]).join('+')||'?')}(으)로 봤어요. 게임 데이터(${esc(D[c].p.join('+'))})와 달라요. 참고만 해 주세요.</p>`}
      <p class="wwhy">${esc(r.why)}</p>
      ${r.theories.length?`<div class="wth">${r.theories.map(t=>`<div><b>${esc(t.name)}</b> ${esc(t.text)}</div>`).join('')}</div>`:''}
      ${r.sources.length?`<div class="wsrc"><b>출처</b>${r.sources.map(s=>`<a href="${esc(s.uri)}" target="_blank" rel="noopener">${esc(s.title)}</a>`).join('')}</div>`:''}
      ${r.suggest?'<iframe class="wsug" sandbox="allow-popups allow-popups-to-escape-sandbox" title="Google 검색 제안"></iframe>':''}
      <p class="wwarn">AI가 쓴 해설이에요. 틀린 내용이 있을 수 있어요.</p>
    </div>`;
  }
  function mount(box,c){
    const r=CACHE[c];
    if(r){
      box.innerHTML=card(r,c)+'<div class="wbtns"><button class="wbtn regen">↻ 다시 만들기</button></div>';
      const f=box.querySelector('.wsug');if(f)f.srcdoc=r.suggest;
      box.querySelector('.regen').onclick=()=>run(box,c);
      return;
    }
    box.innerHTML=`<p class="wmuted">Gemini가 검색으로 근거를 찾아 이 글자의 해설을 써 줘요.<br>한 번 만든 해설은 이 기기에 저장돼요.</p>
      <div class="wbtns"><button class="wbtn primary make">🤖 AI 해설 만들기</button></div>`;
    box.querySelector('.make').onclick=()=>run(box,c);
  }
  async function run(box,c){
    box.querySelectorAll('button').forEach(b=>b.disabled=true);
    const btn=box.querySelector('.make,.regen');if(btn)btn.textContent='🤖 검색하며 쓰는 중…';
    try{const r=await generate(c);CACHE[c]=r;saveCache();mount(box,c);}
    catch(e){
      const msg=e&&e.kind==='parse'?'AI 답을 읽지 못했어요. 다시 시도해 주세요.':errText(e);
      box.querySelectorAll('.wwarn.err').forEach(n=>n.remove());
      box.insertAdjacentHTML('afterbegin',`<p class="wwarn err">${esc(msg)}</p>`);
      box.querySelectorAll('button').forEach(b=>b.disabled=false);if(btn)btn.textContent=CACHE[c]?'↻ 다시 만들기':'🤖 AI 해설 만들기';
    }
  }

  // ---------- 설정 화면 ----------
  function openSettings(){
    const el=$('#settings');
    const tail=CFG.key?CFG.key.slice(-4):'';
    el.innerHTML=`<div class="bookIn">
      <div class="bookH"><b>⚙️ 설정</b><button class="xbtn" aria-label="닫기">✕</button></div>
      <section class="setCard">
        <div class="setRow"><div><b>🤖 AI 해설</b><p>Gemini가 Google 검색으로 근거를 찾아 한자 해설을 써 줘요. 켜면 도감에 'AI 해설' 탭이 생겨요.</p></div>
          <label class="tg ${verified()?'':'off'}"><input type="checkbox" id="aiTg" ${on()?'checked':''} ${verified()?'':'disabled'}><span></span></label></div>
        <div class="setSub">
          <b>Gemini API 키 인증 ${verified()?'<span class="okB">✓ 인증됨</span>':'<span class="needB">켜려면 먼저 인증</span>'}</b>
          ${verified()?`
            <p class="keyLine">키 ••••${esc(tail)}</p>
            <label class="mdl">사용할 모델<select id="mdlSel">${CFG.models.map(n=>`<option ${n===CFG.model?'selected':''}>${esc(n)}</option>`).join('')}</select></label>
            <div class="wbtns" style="justify-content:flex-start"><button class="wbtn" id="reKey">다른 키로 바꾸기</button><button class="wbtn danger" id="delKey">키 삭제</button></div>`
          :`
            <input id="keyIn" type="password" autocomplete="off" spellcheck="false" placeholder="Gemini API 키 붙여넣기 (AIza…)">
            <div class="wbtns" style="justify-content:flex-start"><button class="wbtn primary" id="verifyBtn">인증하기</button></div>
            <p class="small">키는 <a href="https://aistudio.google.com/apikey" target="_blank" rel="noopener">Google AI Studio</a>에서 발급할 수 있어요. (aistudio.google.com/apikey)</p>`}
          <p class="small" id="authMsg"></p>
        </div>
        <p class="small">🔒 키는 이 기기에만 저장되고 Google API로만 보내져요. 사용량에 따라 키 주인에게 요금이 청구될 수 있어요.</p>
        <div class="wbtns" style="justify-content:flex-start"><button class="wbtn" id="clrCache">저장된 AI 해설 지우기 (${Object.keys(CACHE).length}개)</button></div>
      </section>
      <section class="setCard" style="margin-top:14px">
        <div class="setRow"><div><b>📳 진동</b><p>카드가 붙을 때 '톡', 합성될 때 '찰싹-쿵' 하고 진동해요. 아이폰은 앱으로 설치하면 제대로 느껴져요(웹에서는 iOS 18 이상에서 짧게만).</p></div>
          <label class="tg"><input type="checkbox" id="vibeTg" ${VIBE.on?'checked':''}><span></span></label></div>
        <div class="vTest" style="margin-top:8px"><p style="margin:0 0 6px;font-size:12.5px;color:var(--ink2)">진동이 안 느껴지면 아래 버튼을 하나씩 눌러 보고, 어느 게 울리는지 알려 주세요. (시험용)</p>
          <div class="wbtns" style="justify-content:flex-start"><button class="wbtn" data-v="a">① 톡</button><button class="wbtn" data-v="b">② 길게</button><button class="wbtn" data-v="c">③ 웹 방식</button></div></div>
        <div class="setRow" style="margin-top:12px"><div><b>✨ 짝 카드 반짝이기</b><p>카드를 집으면 합칠 수 있는 카드가 반짝여요. ✨가 붙은 짝은 아직 못 만든 새 한자가 나와요. 스스로 찾아보고 싶으면 꺼 두세요.</p></div>
          <label class="tg"><input type="checkbox" id="mateTg" ${MATE.on?'checked':''}><span></span></label></div>
      </section>
      <section class="sec" style="margin-top:14px"><b>도움말</b>
        <div class="wbtns" style="justify-content:flex-start;margin-top:8px"><button class="wbtn" id="obReplay">처음 안내 다시 보기</button><a class="wbtn" id="mailBtn" href="mailto:jinsic237@gmail.com?subject=%5B%ED%95%9C%EC%9E%90%20%ED%95%A9%EC%84%B1%5D%20%EB%AC%B8%EC%9D%98" target="_blank" rel="noopener" style="text-decoration:none">✉️ 문의하기</a></div>
        <p style="margin:8px 0 0;font-size:12.5px;color:var(--ink2)">문의·오류 제보: <span style="user-select:all;color:var(--ink)">jinsic237@gmail.com</span></p>
      </section>
      ${MLK.state==='off'?'':`<section class="sec" style="margin-top:14px"><b>🧠 손글씨 인식 모델</b>
        <p style="margin:6px 0 8px;font-size:12.5px;color:var(--ink2)">구글 손글씨 인식(일본어)을 받으면 쓴 글자를 훨씬 정확하게 알아봐요. 처음 한 번 약 20MB를 받고, 그 뒤엔 인터넷 없이 돼요. 와이파이에서 받는 걸 권해요.</p>
        <div class="wbtns" style="justify-content:flex-start"><button class="wbtn" id="mlkBtn"></button></div>
      </section>`}
      <section class="sec" style="margin-top:14px"><b>✍️ 손글씨 기록</b>
        <p style="margin:6px 0 8px;font-size:12.5px;color:var(--ink2)">단어장 '써 보기'에서 쓴 글씨 ${INK.all().length}개가 이 폰에만 저장돼 있어요. 파일로 보내 주시면 채점을 더 정확하게 고치는 데 써요.</p>
        <div class="wbtns" style="justify-content:flex-start"><button class="wbtn" id="inkExp">기록 내보내기</button></div>
      </section>
    </div>`;
    el.classList.add('on');
    const q=s=>el.querySelector(s),msg=t=>{q('#authMsg').innerHTML=t;};
    q('#inkExp').onclick=()=>INK.exp();
    const mb=q('#mlkBtn');if(mb){
      const paint=s=>{if(!mb.isConnected)return MLK.off(paint);mb.disabled=s==='dl'||s==='ready'||s==='check';
        mb.textContent={check:'확인 중…',none:'📥 인식 모델 받기 (약 20MB)',dl:'받는 중… 잠시만요',ready:'✓ 받았어요 · 정확한 인식을 쓰고 있어요',fail:'다시 확인하기'}[s]||s;};
      MLK.on(paint);paint(MLK.state);
      mb.onclick=()=>MLK.state==='fail'?MLK.check():mlkGet();}
    q('.xbtn').onclick=()=>el.classList.remove('on');
    q('#obReplay').onclick=()=>{el.classList.remove('on');OB.start(true);};
    q('#mateTg').onchange=e=>{MATE.on=e.target.checked;try{localStorage.setItem('hm_mate',MATE.on?'1':'0');}catch(_){}
      toast(MATE.on?'짝 카드가 반짝여요':'짝 카드 반짝이기를 껐어요');};
    // 진동 시험: ① 예전 방식(파형) ② 길이 진동(지금 방식) ③ 브라우저 진동 — 켜기/끄기와 상관없이 바로 울림
    el.querySelectorAll('.vTest [data-v]').forEach(b=>b.onclick=async()=>{const H=NATIVE.Haptics,v=b.dataset.v;
      try{if(v==='c'){if(!navigator.vibrate)return toast('③ 이 화면에선 웹 진동을 못 써요');toast(navigator.vibrate(300)?'③ 진동을 보냈어요':'③ 폰이 진동을 막았어요');return;}
        if(!H)return toast('①② 는 앱에서만 시험할 수 있어요');
        if(v==='a')await H.impact({style:'HEAVY'});else await H.vibrate({duration:300});toast(`${v==='a'?'①':'②'} 진동을 보냈어요`);}
      catch(e){toast('진동 오류: '+String(e&&e.message||e).replace(/[<>&]/g,''));}});
    q('#vibeTg').onchange=e=>{VIBE.on=e.target.checked;try{localStorage.setItem('hm_vibe',VIBE.on?'1':'0');}catch(_){}
      if(VIBE.on)haptic('HEAVY');toast(VIBE.on?'진동을 켰어요':'진동을 껐어요');};
    q('.tg').onclick=e=>{if(!verified()){e.preventDefault();toast('먼저 Gemini API 키를 인증해 주세요');q('#keyIn')&&q('#keyIn').focus();}};
    q('#aiTg').onchange=e=>{CFG.aiOn=e.target.checked;saveCfg();toast(CFG.aiOn?'AI 해설을 켰어요 · 도감에서 확인해 보세요':'AI 해설을 껐어요');};
    if(q('#verifyBtn'))q('#verifyBtn').onclick=async()=>{
      const key=q('#keyIn').value.trim();
      if(key.length<20){msg('<span class="errT">키를 끝까지 붙여 넣어 주세요.</span>');return;}
      const b=q('#verifyBtn');b.disabled=true;b.textContent='인증 중…';
      try{await verify(key);CFG.aiOn=true;saveCfg();haptic('MEDIUM');toast('인증됐어요! AI 해설을 켰어요');openSettings();}
      catch(e){b.disabled=false;b.textContent='인증하기';msg(`<span class="errT">${esc(errText(e))}</span>`);}
    };
    if(q('#mdlSel'))q('#mdlSel').onchange=e=>{CFG.model=e.target.value;saveCfg();toast(`모델: ${CFG.model}`);};
    if(q('#reKey'))q('#reKey').onclick=()=>{CFG.verifiedAt=0;CFG.key='';CFG.aiOn=false;saveCfg();openSettings();};
    if(q('#delKey'))q('#delKey').onclick=()=>{CFG={aiOn:false,key:'',model:'',models:[],verifiedAt:0};saveCfg();toast('키를 삭제하고 AI 해설을 껐어요');openSettings();};
    q('#clrCache').onclick=()=>{CACHE={};saveCache();toast('저장된 AI 해설을 지웠어요');openSettings();};
  }
  return{on,mount,openSettings};
})();
$('#setBtn').onclick=()=>AI.openSettings();

/* ======================================================================
   시작
   ====================================================================== */
/* ── 첫 방문 온보딩: 쿠키(+localStorage)로 한 번만 ───────────────── */
const OB=(()=>{
  const KEY='hm_onboarded',ob=$('#ob'),hole=ob.querySelector('.hole'),tip=ob.querySelector('.tip');
  const seen=()=>{if(/(?:^|;\s*)hm_onboarded=1/.test(document.cookie))return true;try{return localStorage.getItem(KEY)==='1';}catch(e){return false;}};
  const mark=()=>{try{document.cookie=`${KEY}=1; max-age=${60*60*24*365*2}; path=/; SameSite=Lax`+(location.protocol==='https:'?'; Secure':'');}catch(e){}
    try{localStorage.setItem(KEY,'1');}catch(e){}};
  let step=-1,offMerge=null,waitT=null,obIds=[];
  const spots=()=>{const cx=bw()/2,y=Math.max(TOP()+40,bh()*0.22);return[[cx-TW-26,y],[cx+26,y+8]];};
  function prepTiles(){                     // 보드 위쪽 빈 곳에 木 두 개를 나란히
    const sp=spots();let ws=S.tiles.filter(x=>x.c==='木').slice(0,2);
    while(ws.length<2)ws.push(addTile('木',sp[ws.length][0],sp[ws.length][1]));
    ws.forEach((t,k)=>{t.x=sp[k][0];t.y=sp[k][1];clampT(t);const el=elOf(t);if(el){el.classList.add('glide');pos(el,t);setTimeout(()=>el.classList.remove('glide'),350);}});
    // 그 자리에 있던 다른 타일은 아래로 비켜 주기
    const x0=sp[0][0]-30,x1=sp[1][0]+TW+30,y0=sp[0][1]-30,y1=sp[1][1]+TH+30;let n=0;
    S.tiles.forEach(t=>{if(ws.includes(t))return;if(t.x+TW>x0&&t.x<x1&&t.y+TH>y0&&t.y<y1){
      t.x=bw()/2-TW/2+((n%3)-1)*(TW+14);t.y=y1+40+Math.floor(n/3)*(TH+12);n++;clampT(t);const el=elOf(t);if(el){el.classList.add('glide');pos(el,t);setTimeout(()=>el.classList.remove('glide'),350);}}});
    obIds=ws.map(t=>t.id);save();
  }
  const hz=c=>`<span class="hzf">${c}</span>`;
  const STEPS=[
    {center:true,h:'한자 합성에 어서 와요!',p:`부수를 겹쳐서 새 한자를 만드는 게임이에요.<br>${hz('木')}+${hz('木')}=${hz('林')}, ${hz('日')}+${hz('月')}=${hz('明')}처럼요.<br>30초만 같이 둘러볼까요?`,go:'좋아요'},
    {target:'tiles',h:'끌어서 겹치면 합성!',p:`${hz('木')} 하나를 손가락으로 끌어서<br>다른 ${hz('木')} 위에 겹쳐 보세요.`,wait:'merge'},
    {target:'#fab',h:'직접 써서 꺼내기',p:`＋를 누르면 十 칸에 한자를 쓸 수 있어요.<br>모양이 맞으면 도면이 <b style="color:#3f8a4b">연초록</b>이 되고, 탭하면 보드에 나와요.<br>도면을 꾹 누르면 획순도 보여줘요.`,go:'다음'},
    {target:'#bookBtn',h:'도감',p:`모은 한자의 뜻·읽기와 <b>왜 이 부수가 들어갔는지</b> 해설이 있어요.<br>한자·뜻·히라가나로 검색도 돼요.`,go:'다음'},
    {target:'#nextPill',h:'새 부수 해방',p:'합성 한자를 모을수록 단계가 열리고<br>새 부수가 생겨요. 남은 수가 여기 보여요.',go:'다음'},
    {target:'#hintBtn',h:'막히면 💡 힌트',p:'다음에 뭘 합칠지 모르겠으면 눌러 보세요.<br>뜻 → 부품 → 보드에 꺼내기 순서로 알려 줘요.<br>새 한자 3자를 만들 때마다 1개씩 충전돼요.',go:'다음'},
    {target:'#trash',h:'정리하기',p:'타일을 <b>길게 누르면 복사</b>, 휴지통으로 끌면 버려요.<br>빈 곳을 <b>꾹 누르면</b> 정렬·비우기 메뉴가 나와요.',go:'시작하기!'},
  ];
  function rectOf(t){
    if(t==='tiles'){const els=S.tiles.filter(x=>obIds.includes(x.id)).map(elOf).filter(Boolean);if(!els.length)return null;
      const R=els.map(e=>e.getBoundingClientRect());return{left:Math.min(...R.map(r=>r.left)),top:Math.min(...R.map(r=>r.top)),right:Math.max(...R.map(r=>r.right)),bottom:Math.max(...R.map(r=>r.bottom))};}
    const e=$(t);if(!e||getComputedStyle(e).display==='none')return null;const r=e.getBoundingClientRect();return r.width?r:null;
  }
  function place(){
    const st=STEPS[step];if(!st)return;
    tip.classList.toggle('center',!!st.center);
    const r=st.center?null:rectOf(st.target);
    if(!r){hole.style.cssText='left:50%;top:50%;width:0;height:0';hole.classList.remove('ring');tip.style.left=tip.style.top=tip.style.transform='';tip.classList.add('center');return;}
    const pd=st.target==='tiles'?14:st.target==='#nextPill'?3:8,W0=innerWidth,H0=innerHeight;
    const hl=Math.max(8,r.left-pd),ht=Math.max(8,r.top-pd),hr=Math.min(W0-8,r.right+pd),hb=Math.min(H0-8,r.bottom+pd);
    hole.style.cssText=`left:${hl}px;top:${ht}px;width:${hr-hl}px;height:${hb-ht}px`;
    hole.classList.add('ring');
    const W=innerWidth,H=innerHeight,tw=Math.min(320,W-24);tip.style.transform='none';
    const th=tip.offsetHeight||150,below=(r.top+r.bottom)/2<H*0.45;
    let top=below?r.bottom+pd+14:r.top-pd-14-th;top=Math.max(12,Math.min(H-th-12,top));
    let left=(r.left+r.right)/2-tw/2;left=Math.max(12,Math.min(W-tw-12,left));
    tip.style.left=left+'px';tip.style.top=top+'px';
  }
  function show(i){
    document.body.classList.add('obOn');
    step=i;const st=STEPS[i];$('#trash').classList.toggle('obShow',!!st&&st.target==='#trash');if(!st){finish();return;}
    ob.classList.add('on');ob.classList.toggle('pass',st.wait==='merge');
    hole.style.display=st.center?'none':'';
    tip.innerHTML=(st.center?`<div class="big">合</div>`:'')+`<h3>${st.h}</h3><p>${st.p}</p>
      <div class="bar"><button class="skip">${i===STEPS.length-1?'':'건너뛰기'}</button>
      <div class="dots">${STEPS.map((_,k)=>`<i class="${k===i?'on':''}"></i>`).join('')}</div>
      ${st.wait?`<span class="wait">직접 해 보세요 ↑</span>`:`<button class="go">${st.go}</button>`}</div>`;
    if(st.center)tip.querySelector('.bar').style.justifyContent='space-between';
    tip.style.animation='none';void tip.offsetWidth;tip.style.animation='';
    const sk=tip.querySelector('.skip');if(sk.textContent)sk.onclick=finish;else sk.style.visibility='hidden';
    const go=tip.querySelector('.go');if(go)go.onclick=()=>show(i+1);
    requestAnimationFrame(place);
    if(st.wait==='merge'){
      // 木이 두 개 없으면(다시 보기 등) 꺼내 놓기
      prepTiles();requestAnimationFrame(place);setTimeout(place,420);   // 움직임·등장 애니메이션 끝난 뒤 다시 맞춤
      const h=e=>{document.removeEventListener('hm:merge',h);offMerge=null;
        const res=e.detail,isNew=!S.owned.includes(res);   // 이벤트는 도감에 넣기 전에 옴
        if(!isNew){   // 이미 가진 글자(다시 보기 등): 해설 창이 안 뜨니 바로 칭찬 카드 → 직접 「다음」
          hole.style.display='';hole.style.cssText='left:50%;top:50%;width:0;height:0';hole.classList.remove('ring');ob.classList.remove('pass');setTimeout(()=>$('#toast').classList.remove('on'),30);tip.classList.add('center');tip.style.left=tip.style.top=tip.style.transform='';
          tip.innerHTML=`<div class="big">${res}</div><h3>잘했어요!</h3><p>${hz(D[res].p[0])}+${hz(D[res].p[1])}=${hz(res)} ${ko(res)}<br>이렇게 부수를 겹쳐서 한자를 모아요.</p>
            <div class="bar"><button class="skip">건너뛰기</button><div class="dots">${STEPS.map((_,k)=>`<i class="${k===i?'on':''}"></i>`).join('')}</div><button class="go">다음</button></div>`;
          tip.querySelector('.skip').onclick=finish;tip.querySelector('.go').onclick=()=>show(i+1);return;}
        // 새 한자: 해설 창(그리고 해방 알림)이 열렸다가 닫히면 다음으로
        ob.classList.remove('on');
        let saw=false,t0=Date.now();clearInterval(waitT);waitT=setInterval(()=>{const on=$('#veil').classList.contains('on');if(on)saw=true;
          if(!on&&(saw||Date.now()-t0>4000)){clearInterval(waitT);setTimeout(()=>show(i+1),250);}},200);};
      document.addEventListener('hm:merge',h);offMerge=()=>document.removeEventListener('hm:merge',h);
    }
  }
  function finish(){document.body.classList.remove('obOn');$('#trash').classList.remove('obShow');mark();offMerge&&offMerge();clearInterval(waitT);step=-1;ob.classList.remove('on');}
  function start(force){if(!force&&seen())return;$('#book').classList.remove('on');setTimeout(()=>show(0),force?200:700);}
  addEventListener('resize',()=>{if(step>=0)place();});
  ob.querySelector('.blk').addEventListener('click',e=>e.stopPropagation());
  return{seen,start,mark,get step(){return step;}};
})();
function seedBoard(){
  if(!S.first)return;S.first=false;
  const cx=bw()/2;
  const y=Math.max(TOP()+40,bh()*0.22);addTile('木',cx-TW-26,y,null);addTile('木',cx+26,y+8,null);addTile('火',cx-TW/2,bh()*0.68,null);
  if(OB.seen())setTimeout(()=>toast('<span class="hzf">木</span>을 다른 <span class="hzf">木</span> 위로 끌어 겹쳐 보세요!'),600);
  save();
}
// 휴대폰 뒤로가기 — 리스너는 여기 하나만(예전엔 app/native.js에도 있어서 둘이 같이 돌다 앱이 꺼졌음)
// 순서: 팝업 → 단어장(화면 안 ‹ 버튼 → 그 화면의 DLG_BACK → 단어장 닫기) → 도감 → 앱 종료
function phoneBack(){
  if($('#veil').classList.contains('on')){if(DLG_BACK)DLG_BACK();else closeDlg();return true;}
  const np=document.getElementById('notesPage');
  if(np&&np.classList.contains('on')){
    const bk=np.querySelector('.nBack');
    if(bk&&bk.offsetParent)bk.click();
    else{try{if(DLG_BACK){DLG_BACK();return true;}}catch(e){}const x=np.querySelector('.xbtn');if(x)x.click();else np.classList.remove('on');}
    return true;}
  if($('#book').classList.contains('on')){$('#book').classList.remove('on');return true;}
  return false;}
if(NATIVE.App){NATIVE.App.addListener('backButton',()=>{if(!phoneBack())NATIVE.App.exitApp();});}
document.addEventListener('contextmenu',e=>e.preventDefault());
document.addEventListener('visibilitychange',()=>{if(document.hidden)save();});
$('#nextPill').onclick=()=>openBook(S.stage+1<STAGES.length?S.stage+1:S.stage);
renderBoard();updateCount();seedBoard();save();setTimeout(pillCheck,100);
hintBadge();
if(!OB.seen()){if(compCount()>0)OB.mark();else OB.start();}
if(migrated&&S.stage>0)setTimeout(()=>toast(`이전 기록으로 ${S.stage}단계까지 해방됐어요!`),800);
if(document.fonts){document.fonts.load(`700 80px "Noto Serif JP"`,Object.keys(D).join('')).then(()=>{for(const k in glyphCache)delete glyphCache[k];}).catch(()=>{});}
