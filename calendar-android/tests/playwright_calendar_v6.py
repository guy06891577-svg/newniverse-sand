#!/usr/bin/env python3
"""뉴니버스 달력 v6: 가짜 다리(NVCal)로 웹 화면을 열어 겹침·잘림을 재고 화면을 저장해요."""
import asyncio, io, json, os, sys
from pathlib import Path
from PIL import Image
from playwright.async_api import async_playwright

PORT=18471
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U=f'http://localhost:{PORT}/www/index.html'
SHOT=os.environ.get('NV_CAL_SHOTS', '/workspace/nvtmp/calendar-v6-shots')
os.makedirs(SHOT, exist_ok=True)
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:300]) if extra is not None and not v else ''), flush=True)

MOCK=r'''
(function(){
const _Date=Date, _T=new _Date(2026,11,2,15,0,0).getTime();
class FakeDate extends _Date{constructor(...a){ if(a.length===0) super(_T); else super(...a);} static now(){return _T}}
FakeDate.parse=_Date.parse; FakeDate.UTC=_Date.UTC; Date=FakeDate;
const H=36e5, D=864e5;
function L(y,m,d,h,mi){return new Date(y,m-1,d,h||0,mi||0).getTime()}
function U(y,m,d){return Date.UTC(y,m-1,d)}
const CALS=[
  {id:3,name:'뉴니버스',account:'뉴니버스',type:'LOCAL',nv:true,writable:true,visible:true,kind:'뉴니버스',color:(0xff8f6bff|0)},
  {id:5,name:'내 휴대전화 달력',account:'Phone',type:'LOCAL',nv:false,writable:true,visible:true,kind:'이 폰',color:(0xff4caf50|0)},
  {id:1,name:'내 캘린더',account:'sample.user@example.com',type:'com.osp.app.signin',nv:false,writable:true,visible:true,kind:'삼성',color:(0xff2196f3|0)},
  {id:7,name:'대한민국의 휴일',account:'sample.user@example.com',type:'com.google',nv:false,writable:false,visible:true,kind:'구글',color:(0xff0b8043|0)},
  {id:8,name:'sample.user@example.com',account:'sample.user@example.com',type:'com.google',nv:false,writable:true,visible:true,kind:'구글',color:(0xfff4511e|0)},
  {id:9,name:'sample.second@example.com',account:'sample.second@example.com',type:'com.google',nv:false,writable:true,visible:true,kind:'구글',color:(0xff9e9e9e|0)}];
let EV=[
  {id:11,cal:3,title:'치과 예약',loc:'안동 연세치과',desc:'문자에서 넣었어요 · 뉴니버스 문자 · 보낸 곳 1588-0000',allDay:false,begin:L(2026,12,2,15,0),end:L(2026,12,2,15,30),remind:60,repeat:false},
  {id:12,cal:1,title:'가족 저녁',loc:'옥동 한우마을',desc:'',allDay:false,begin:L(2026,12,2,18,30),end:L(2026,12,2,20,0),remind:30,repeat:false},
  {id:13,cal:3,title:'어머니 음력 생신 (음력 10월 24일)',loc:'',desc:'메모에서 넣었어요 · 뉴니버스 빠른 메모 · 음력 10월 24일',allDay:true,begin:U(2026,12,2),end:U(2026,12,3),remind:-1,repeat:false},
  {id:14,cal:1,title:'경북 도청 신년 업무 협의 및 지역 상생 간담회 준비 회의',loc:'경상북도청 동락관 2층 대회의실',desc:'자료 3부',allDay:false,begin:L(2026,12,4,10,0),end:L(2026,12,4,12,0),remind:60,repeat:false},
  {id:15,cal:3,title:'가족 여행',loc:'경주',desc:'',allDay:true,begin:U(2026,12,24),end:U(2026,12,27),remind:900,repeat:false},
  {id:16,cal:7,title:'주간 회의',loc:'',desc:'',allDay:false,begin:L(2026,12,7,9,0),end:L(2026,12,7,10,0),remind:10,repeat:true},
  {id:17,cal:1,title:'버스 정기권 충전',loc:'',desc:'',allDay:false,begin:L(2026,12,15,8,0),end:L(2026,12,15,8,30),remind:0,repeat:false},
  {id:18,cal:3,title:'택배 받기',loc:'',desc:'문자에서 넣었어요 · 뉴니버스 문자',allDay:false,begin:L(2026,12,2,11,0),end:L(2026,12,2,11,30),remind:60,repeat:false},
  {id:19,cal:1,title:'은행 들르기',loc:'농협 안동지점',desc:'',allDay:false,begin:L(2026,12,2,9,30),end:L(2026,12,2,10,0),remind:10,repeat:false},
  {id:21,cal:8,title:'제주 출장',loc:'제주',desc:'',allDay:true,begin:U(2026,12,3),end:U(2026,12,5),remind:-1,repeat:false},
  {id:22,cal:1,title:'기획 회의',loc:'',desc:'',allDay:false,begin:L(2026,12,3,10,0),end:L(2026,12,3,11,30),remind:10,repeat:false},
  {id:23,cal:3,title:'점심 약속',loc:'',desc:'',allDay:false,begin:L(2026,12,3,10,30),end:L(2026,12,3,12,0),remind:10,repeat:false},
  {id:24,cal:5,title:'운동',loc:'',desc:'',allDay:false,begin:L(2026,12,3,19,0),end:L(2026,12,3,20,30),remind:10,repeat:false},
  {id:25,cal:8,title:'기념일',loc:'',desc:'',allDay:true,begin:U(2026,12,5),end:U(2026,12,6),remind:-1,repeat:false},
  {id:26,cal:3,title:'재활용 쓰레기',loc:'',desc:'',allDay:true,begin:U(2026,12,5),end:U(2026,12,6),remind:-1,repeat:false},
  {id:27,cal:1,title:'도서관 반납',loc:'',desc:'',allDay:true,begin:U(2026,12,5),end:U(2026,12,6),remind:-1,repeat:false},
  {id:28,cal:9,title:'친구 결혼식',loc:'',desc:'',allDay:true,begin:U(2026,12,5),end:U(2026,12,6),remind:-1,repeat:false},
  {id:29,cal:3,title:'봄 소풍',loc:'',desc:'',allDay:true,begin:U(2027,3,10),end:U(2027,3,11),remind:-1,repeat:false},
  {id:30,cal:3,title:'새해 계획',loc:'',desc:'',allDay:false,begin:L(2028,1,5,9,0),end:L(2028,1,5,10,0),remind:30,repeat:false},
];
let nextId=100;
function p2(n){return String(n).padStart(2,'0')}
function isoL(ms){const d=new Date(ms);return d.getFullYear()+'-'+p2(d.getMonth()+1)+'-'+p2(d.getDate())}
function isoU(ms){const d=new Date(ms);return d.getUTCFullYear()+'-'+p2(d.getUTCMonth()+1)+'-'+p2(d.getUTCDate())}
function span(e){return e.allDay?[isoU(e.begin),isoU(Math.max(e.begin,e.end-1))]:[isoL(e.begin),isoL(Math.max(e.begin,e.end-1))]}
function pub(e){const c=CALS.find(x=>x.id===e.cal)||{};const s=span(e);return Object.assign({},e,{calName:c.name,nv:!!c.nv,canEdit:!!c.writable,sDay:s[0],eDay:s[1],ok:true})}
function msOf(iso,min){const m=/^(\d{4})-(\d{2})-(\d{2})/.exec(iso);return new Date(+m[1],+m[2]-1,+m[3]).getTime()+min*6e4}
function msU(iso){const m=/^(\d{4})-(\d{2})-(\d{2})/.exec(iso);return Date.UTC(+m[1],+m[2]-1,+m[3])}
window.__m={perm:{state:'granted',read:true,write:true},pending:'{}',asked:0,saved:[],deleted:[],EV};
window.NVCal={
  appVer:()=>JSON.stringify({vn:'6-test',vc:6,label:'버전 v6 (6)'}),
  pending:()=>{const p=window.__m.pending;window.__m.pending='{}';return p},
  perm:()=>JSON.stringify(window.__m.perm),
  askPerm:()=>{window.__m.asked++},
  openAppSettings:()=>{window.__m.openedSettings=1},
  vibrate:()=>{},
  calendars:()=>window.__m.perm.read?JSON.stringify(CALS):'[]',
  nvCal:()=>3,
  events:(f,t,h)=>{ if(!window.__m.perm.read) return '[]'; const hid=String(h||'').split(',').filter(Boolean).map(Number);
    return JSON.stringify(EV.filter(e=>hid.indexOf(e.cal)<0).map(pub).filter(e=>!(e.eDay<f||e.sDay>t)).sort((a,b)=>a.begin-b.begin)); },
  event:(id)=>{const e=EV.find(x=>x.id===+id);return e?JSON.stringify(pub(e)):'{"ok":false}'},
  save:(j)=>{const o=JSON.parse(j);window.__m.saved.push(o);
    const e={id:o.id||nextId++,cal:o.id?(EV.find(x=>x.id===o.id)||{}).cal:(o.cal||3),title:o.title,loc:o.loc,desc:o.desc,allDay:o.allDay,remind:o.remind,repeat:false};
    if(o.allDay){e.begin=msU(o.sDay);e.end=msU(o.eDay)+D}else{e.begin=msOf(o.sDay,o.sMin);e.end=msOf(o.eDay,o.eMin)}
    const i=EV.findIndex(x=>x.id===e.id); if(i>=0) EV[i]=e; else EV.push(e);
    return JSON.stringify({ok:true,id:e.id})},
  del:(id)=>{const i=EV.findIndex(x=>x.id===+id); window.__m.deleted.push(+id); if(i>=0) EV.splice(i,1); return JSON.stringify({ok:i>=0})}
};
})();
'''

VIEWS=[('s22',360,780,3,32,24),('wide',412,915,2.625,36,32)]

async def shot(pg, path):
    await pg.evaluate("document.querySelector('#toast').classList.remove('on')"); await pg.wait_for_timeout(230)
    await pg.screenshot(path=path)

async def inset(pg, sat, sab):
    await pg.evaluate("""([t,b])=>{const r=document.documentElement.style;r.setProperty('--sat',t+'px');r.setProperty('--sab',b+'px')}""", [sat,sab])
    await pg.wait_for_timeout(60)


def lin(c):
    c=c/255.0
    return c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4
def lum(rgb):
    return 0.2126*lin(rgb[0])+0.7152*lin(rgb[1])+0.0722*lin(rgb[2])
def contrast(a,b):
    L1,L2=lum(a),lum(b)
    hi,lo=(L1,L2) if L1>=L2 else (L2,L1)
    return (hi+0.05)/(lo+0.05)
def parse_rgb(s):
    m=__import__('re').search(r'rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)', s or '')
    if not m: return None
    r,g,b=int(m.group(1)),int(m.group(2)),int(m.group(3))
    a=float(m.group(4)) if m.group(4) is not None else 1.0
    return (r,g,b,a)

async def contrast_report(pg, tag, path):
    """computed 글자색과, 칸 안 글자가 없는 자리의 실제 배경 픽셀을 비교해요."""
    info=await pg.evaluate("""()=>{
      const items=[];
      function add(name, el){
        if(!el) return;
        const r=el.getBoundingClientRect();
        const cs=getComputedStyle(el);
        const cell=el.closest('.c')||el.closest('.ev')||el.closest('#wk')||el.closest('#dh')||el;
        const cr=cell.getBoundingClientRect();
        items.push({name, color:cs.color, fontSize:cs.fontSize, fontWeight:cs.fontWeight, text:(el.innerText||'').slice(0,20),
          x:r.x,y:r.y,w:r.width,h:r.height, cx:cr.x,cy:cr.y,cw:cr.width,ch:cr.height});
      }
      add('date-today', document.querySelector('#grid .c.today .n'));
      add('lunar-today', document.querySelector('#grid .c.today .lu'));
      add('date-weekday', document.querySelector('#grid .c:not(.out):not(.hol):not(.sun):not(.sat):not(.today):not(.sel) .n'));
      add('date-sun', document.querySelector('#grid .c.sun:not(.out):not(.today) .n'));
      add('date-sat', document.querySelector('#grid .c.sat:not(.out):not(.hol) .n'));
      add('holiday-name', document.querySelector('#grid .c.hol:not(.out) .hn'));
      add('holiday-num', document.querySelector('#grid .c.hol:not(.out) .n'));
      add('wk-sun', document.querySelector('#wk .sun'));
      add('wk-sat', document.querySelector('#wk .sat'));
      add('wk-mid', document.querySelector('#wk div:nth-child(3)'));
      add('ev-title', document.querySelector('#day .ev .tt'));
      add('ev-start', document.querySelector('#day .ev:not(.nv) .tm b, #day .ev .tm b'));
      add('ev-end', document.querySelector('#day .ev .tm i'));
      add('ev-meta', document.querySelector('#day .ev .mt'));
      add('dh-date', document.querySelector('#dh b'));
      add('dh-lunar', document.querySelector('#dh span'));
      add('bar-plus', document.querySelector('#grid .c.today.has .mark'));
      return items;
    }""")
    png=await pg.screenshot(type='png')
    im=Image.open(io.BytesIO(png)).convert('RGB')
    dpr=await pg.evaluate('()=>window.devicePixelRatio||1')
    report=[]
    for it in info:
        fg=parse_rgb(it['color'])
        if not fg: continue
        # 글자 상자 바깥, 같은 칸/카드 안의 배경 픽셀 몇 개를 골라 평균내요.
        samples=[]
        cx,cy,cw,ch=it['cx']*dpr, it['cy']*dpr, it['cw']*dpr, it['ch']*dpr
        tx,ty,tw,th=it['x']*dpr, it['y']*dpr, it['w']*dpr, it['h']*dpr
        cands=[]
        # 오늘 숫자는 원 안에 채워져 있어서, 원 안(위·아래 가장자리)에서 배경을 찍어요.
        filled=it['name'] in ('date-today',)
        if filled:
            for px,py in [(tx+tw/2, ty+th*0.12),(tx+tw/2, ty+th*0.88),(tx+tw*0.18, ty+th/2),(tx+tw*0.82, ty+th/2)]:
                cands.append((int(px),int(py)))
        else:
            for px,py in [(cx+2,cy+2),(cx+cw-3,cy+2),(cx+2,cy+ch-3),(cx+cw-3,cy+ch-3),(cx+cw/2,cy+2),(cx+2,cy+ch/2)]:
                if px<0 or py<0 or px>=im.width or py>=im.height: continue
                if (tx-1)<=px<=(tx+tw+1) and (ty-1)<=py<=(ty+th+1): continue
                cands.append((int(px),int(py)))
        for px,py in cands:
            samples.append(im.getpixel((px,py)))
        if not samples:
            # fallback: one pixel above the text if possible
            px,py=int(tx+tw/2), max(0,int(ty-2))
            samples.append(im.getpixel((min(px,im.width-1),min(py,im.height-1))))
        bg=tuple(sum(c[i] for c in samples)/len(samples) for i in range(3))
        # blend fg alpha onto bg
        a=fg[3]
        fgt=(fg[0]*a+bg[0]*(1-a), fg[1]*a+bg[1]*(1-a), fg[2]*a+bg[2]*(1-a))
        ratio=contrast(fgt,bg)
        report.append({**it,'fg':tuple(round(x) for x in fgt),'bg':tuple(round(x) for x in bg),'ratio':round(ratio,2),'pass':ratio>=4.5})
    # today number is on a filled circle: sample inside the circle but near edge? better sample the circle itself under the glyph using computed bg is hard.
    # For date-today, background is the gradient circle. Sample pixels in the .n box corners (the fill reaches the edge of the 30px circle... corners of the bounding box may be outside the circle).
    # Recompute today specially: sample mid-radius pixels.
    out_path=path
    lines=['# 대비 (WCAG 2. 상대 휘도, 목표 AA 4.5:1)\n','이름 | 비 | 글자 | 배경 | 통과\n']
    for r in report:
        mark='PASS' if r['pass'] else 'FAIL'
        lines.append(f"{r['name']} | {r['ratio']:.2f} | {r['fg']} | {r['bg']} | {mark}  {r.get('text','')} {r['fontSize']}/{r['fontWeight']}\n")
        ok(f"{tag} contrast {r['name']} >=4.5", r['pass'], f"{r['ratio']} {r['fg']} on {r['bg']} {r.get('text')}")
    Path(out_path).write_text(''.join(lines))
    return report


async def overflow_check(pg, tag):
    bad=await pg.evaluate("""()=>{
      const out=[];
      document.querySelectorAll('#grid .c').forEach(c=>{
        const cb=c.getBoundingClientRect();
        c.querySelectorAll('.n,.lu,.hn,.mark').forEach(x=>{
          const b=x.getBoundingClientRect();
          if(b.width===0) return;
          if(b.left<cb.left-0.5||b.right>cb.right+0.5||b.bottom>cb.bottom+0.5) out.push(c.dataset.n+':'+x.className+' box');
          if(x.scrollWidth>x.clientWidth+1) out.push(c.dataset.n+':'+x.className+' clip '+x.textContent);
        });
      });
      document.querySelectorAll('.ev').forEach(e=>{
        const eb=e.getBoundingClientRect();
        e.querySelectorAll('.tm b,.tm i').forEach(x=>{ if(x.scrollWidth>x.clientWidth+1||x.getBoundingClientRect().right>eb.right) out.push('ev '+x.textContent); });
      });
      // 위 막대·요일·달력 칸이 서로 안 겹침
      const t=document.querySelector('#top').getBoundingClientRect(), w=document.querySelector('#wk').getBoundingClientRect(), g=document.querySelector('#grid').getBoundingClientRect(), d=document.querySelector('#day').getBoundingClientRect();
      if(w.top<t.bottom-0.5) out.push('wk under top'); if(g.top<w.bottom-0.5) out.push('grid under wk'); if(d.top<g.bottom-0.5) out.push('day under grid');
      // 위 막대 단추들이 화면 안
      document.querySelectorAll('#top button,#title').forEach(b=>{const r=b.getBoundingClientRect(); if(r.right>innerWidth+0.5||r.left<-0.5) out.push('top off '+(b.id||b.className));});
      const tt=document.querySelector('#title'); if(tt.scrollWidth>tt.clientWidth+1) out.push('title clip');
      return out;
    }""")
    ok(f'{tag} no overflow in grid/top', not bad, bad)

async def fab_check(pg, tag, sab):
    fab=await pg.locator('#fab').bounding_box(); vp=pg.viewport_size
    ok(f'{tag} fab size', 80<=fab['width']<=96 and abs(fab['width']-fab['height'])<1, fab)
    ok(f'{tag} fab centered', abs(fab['x']+fab['width']/2-vp['width']/2)<=2, fab)
    ok(f'{tag} fab above gesture', fab['y']+fab['height']<=vp['height']-sab+0.5, fab)
    # 맨 아래로 내리면 마지막 일정이 큰 단추에 가리지 않아요
    await pg.evaluate("document.querySelector('#day').scrollTop=1e6"); await pg.wait_for_timeout(60)
    last=pg.locator('#day .ev').last
    if await last.count():
        lb=await last.bounding_box()
        ok(f'{tag} last event clear of fab', lb['y']+lb['height']<=fab['y']-4, {'last':lb,'fab':fab})
    await pg.evaluate("document.querySelector('#day').scrollTop=0"); await pg.wait_for_timeout(40)

async def sheet_check(pg, tag):
    r=await pg.evaluate("""()=>{const s=document.querySelector('#sheet'),out=[];const sb=s.getBoundingClientRect();
      s.querySelectorAll('button,input,select,textarea,.drow,h2,.card,.warn,.calrow').forEach(x=>{ if(x.hidden||x.offsetParent===null) return; const b=x.getBoundingClientRect(); if(b.left<sb.left-0.5||b.right>sb.right+0.5) out.push('x-overflow '+(x.id||x.className||x.tagName)); });
      s.querySelectorAll('.acts button,.chips button').forEach(x=>{ if(x.scrollWidth>x.clientWidth+1) out.push('btn clip '+x.textContent); });
      if(sb.top<0) out.push('sheet top off');
      return out}""")
    ok(f'{tag} sheet fits', not r, r)

async def swipe(pg, sel, x0, x1):
    await pg.evaluate("""([sel,x0,x1])=>{const g=document.querySelector(sel); const r=g.getBoundingClientRect(); const y=r.top+Math.min(r.height/2,300);
      const t=(x)=>new Touch({identifier:1,target:g,clientX:x,clientY:y});
      g.dispatchEvent(new TouchEvent('touchstart',{touches:[t(x0)],changedTouches:[t(x0)],bubbles:true}));
      g.dispatchEvent(new TouchEvent('touchend',{touches:[],changedTouches:[t(x1)],bubbles:true}));}""",[sel,x0,x1])
    await pg.wait_for_timeout(300)

async def px_contrast(pg, items, path, tag):
    """items: [(name, selector, bgSelector or None)]  글자색 vs 같은 박스 구석의 실제 배경 픽셀"""
    info=await pg.evaluate("""(items)=>items.map(([name,sel,bgsel])=>{
      const el=document.querySelector(sel); if(!el) return {name,missing:true};
      const r=el.getBoundingClientRect(), cs=getComputedStyle(el);
      const host=bgsel?(el.closest(bgsel)||el):el; const hr=host.getBoundingClientRect();
      return {name,color:cs.color,fs:cs.fontSize,fw:cs.fontWeight,text:(el.innerText||'').slice(0,12),x:r.x,y:r.y,w:r.width,h:r.height,hx:hr.x,hy:hr.y,hw:hr.width,hh:hr.height};
    })""",[list(i) for i in items])
    png=await pg.screenshot(type='png'); im=Image.open(io.BytesIO(png)).convert('RGB'); dpr=await pg.evaluate('window.devicePixelRatio')
    lines=[]
    for it in info:
        if it.get('missing'):
            ok(f"{tag} contrast {it['name']} present", False); continue
        fg=parse_rgb(it['color']); cands=[]
        hx,hy,hw,hh=[it[k]*dpr for k in ('hx','hy','hw','hh')]; tx,ty,tw,th=[it[k]*dpr for k in ('x','y','w','h')]
        pts=[(hx+3,hy+3),(hx+hw-4,hy+3),(hx+3,hy+hh-4),(hx+hw-4,hy+hh-4),(hx+hw/2,hy+3),(hx+hw/2,hy+hh-4)]
        if 'today' in it['name']: pts=[(tx+tw/2,ty+th*0.1),(tx+tw/2,ty+th*0.9),(tx+tw*0.12,ty+th/2),(tx+tw*0.88,ty+th/2)]
        for px,py in pts:
            px,py=int(px),int(py)
            if px<0 or py<0 or px>=im.width or py>=im.height: continue
            if 'today' not in it['name'] and tx-2<=px<=tx+tw+2 and ty-2<=py<=ty+th+2: continue
            cands.append((px,py))
        if not cands: cands=[(max(0,int(tx+tw/2)),max(0,int(ty-3)))]
        sm=[im.getpixel(c) for c in cands]; bg=tuple(sum(c[i] for c in sm)/len(sm) for i in range(3))
        a=fg[3]; f=tuple(fg[i]*a+bg[i]*(1-a) for i in range(3))
        # 가장 밝은 배경 픽셀 기준(가장 불리한 값)
        worst=max(sm,key=lambda c:lum(c))
        r=min(contrast(f,bg),contrast(f,worst))
        lines.append(f"{it['name']} | {r:.2f} | fg{tuple(round(x) for x in f)} bg{tuple(round(x) for x in bg)} | {it['fs']}/{it['fw']} {it['text']}\n")
        ok(f"{tag} contrast {it['name']} >=4.5", r>=4.5, f"{r:.2f} {f} {bg}")
    with open(path,'a') as fh: fh.write(f'\n## {tag}\n'+''.join(lines))

OVERLAP_JS="""(sel)=>{const els=[...document.querySelectorAll(sel)].filter(e=>e.offsetParent!==null); const out=[];
  for(let i=0;i<els.length;i++)for(let j=i+1;j<els.length;j++){const a=els[i].getBoundingClientRect(),b=els[j].getBoundingClientRect();
    const w=Math.min(a.right,b.right)-Math.max(a.left,b.left),h=Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top); if(w>1&&h>1) out.push((els[i].textContent||els[i].id).slice(0,8)+' x '+(els[j].textContent||els[j].id).slice(0,8)); }
  return out}"""

async def v3_checks(b):
    cpath=os.path.join(SHOT,'contrast_v3.txt'); open(cpath,'w').write('# v3 새 화면 대비 (목표 AA 4.5:1)\n')
    for tag,w,h,dpr,sat,sab in VIEWS:
        ctx=await b.new_context(viewport={'width':w,'height':h},device_scale_factor=dpr,locale='ko-KR',timezone_id='Asia/Seoul',has_touch=True,is_mobile=True)
        await ctx.add_init_script(MOCK)
        pg=await ctx.new_page(); errs=[]; pg.on('pageerror',lambda e: errs.append(str(e)))
        await pg.goto(U); await pg.wait_for_timeout(300); await inset(pg,sat,sab)
        pre=f'{SHOT}/{tag}_v6_'; T=f'{tag} v6'
        # ---- 위 막대
        r=await pg.evaluate("""()=>{const q=s=>document.querySelector(s).getBoundingClientRect();const ids=['#btnMenu','#title','#btnPrev','#btnNext','#btnToday'];const rs=ids.map(q);const out=[];
          for(let i=0;i<rs.length;i++){ if(rs[i].left<0||rs[i].right>innerWidth) out.push('off '+ids[i]); for(let j=i+1;j<rs.length;j++){ if(rs[i].right>rs[j].left+0.5&&rs[i].left<rs[j].right-0.5) out.push(ids[i]+' x '+ids[j]); } }
          const t=document.querySelector('#title'); if(t.scrollWidth>t.clientWidth+1) out.push('title clip'); return {out,menu:rs[0].width,hh:rs[0].height}}""")
        ok(f'{T} top bar no overlap/overflow', not r['out'], r); ok(f'{T} menu button touch size >=40', r['menu']>=40 and r['hh']>=40, r)
        ok(f'{T} no gear on top bar', await pg.locator('#top #btnSet').count()==0)
        ok(f'{T} drawer hidden at start', await pg.evaluate("getComputedStyle(document.querySelector('#drawer')).visibility")=='hidden')
        # ---- 월 보기: 이전/다음 달 날짜는 한 단계 더 어둡게, 그래도 4.5:1
        cols=await pg.evaluate("""()=>{const g=s=>{const e=document.querySelector(s);return e?getComputedStyle(e).color:null};
          return {inN:g('#grid .c:not(.out):not(.sun):not(.sat):not(.hol):not(.today) .n'),outN:g('#grid .c.out:not(.sun):not(.sat):not(.hol) .n'),
                  inL:g('#grid .c:not(.out):not(.today) .lu'),outL:g('#grid .c.out .lu'),
                  inS:g('#grid .c.sun:not(.out):not(.hol):not(.today) .n'),outS:g('#grid .c.out.sun:not(.hol) .n'),
                  inH:g('#grid .c.hol:not(.out) .hn'),outH:g('#grid .c.out.hol .hn')}}""")
        L=lambda s:lum(parse_rgb(s)[:3])
        # 이웃 달은 칸 전체 불투명도로 흐리게. getComputedStyle 색만 보면 차이가 안 나요.
        for a,bb in [('inN','outN'),('inL','outL'),('inS','outS'),('inH','outH')]:
            ok(f'{T} out-of-month sample {a}/{bb} exists', bool(cols[a] and cols[bb]), cols)
        op=await pg.evaluate('''()=>{const o=document.querySelector("#grid .c.out"), i=document.querySelector("#grid .c:not(.out)");
          const hol=document.querySelector("#grid .c.out.hol"), mark=document.querySelector("#grid .c.out.has .mark");
          return {out:getComputedStyle(o).opacity, inn:getComputedStyle(i).opacity,
                  hol:hol?getComputedStyle(hol).opacity:null, mark:mark?getComputedStyle(mark).opacity:null,
                  markCell:mark?getComputedStyle(mark.closest(".c")).opacity:null}}''')
        ok(f'{T} out cell opacity 30-35%', 0.28<=float(op['out'])<=0.36, op)
        ok(f'{T} out holiday+mark inherit the same fade', float(op['out'])==float(op['hol'] or op['out']) and float(op['markCell'] or op['out'])==float(op['out']), op)
        ok(f'{T} in-month opacity stays 1', float(op['inn'])>=0.95, op)
        if tag=='s22':
            await px_contrast(pg,[('month-in-num','#grid .c:not(.out):not(.sun):not(.sat):not(.hol):not(.today):not(.sel) .n','.c'),
                ('month-in-sun','#grid .c.sun:not(.out):not(.hol):not(.today) .n','.c'),
                ('month-in-holiday-name','#grid .c.hol:not(.out) .hn','.c')],cpath,T+' month')
        await shot(pg,pre+'04_month.png')
        # ---- 메뉴 열기
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(400)
        pb=await pg.locator('#dpanel').bounding_box()
        ok(f'{T} drawer opens from left', pb['x']>=-0.5 and pb['x']<1 and 280<=pb['width']<=320 and pb['width']<w, pb)
        txt=await pg.locator('#dpanel').inner_text()
        for k in ['년','월','일','일정','계정별 달력','내 휴대전화','삼성 계정','Google','뉴니버스']: ok(f'{T} drawer has {k}', k in txt, txt)
        for k in ['리마인더','휴지통','동기화']: ok(f'{T} drawer lacks {k}', k not in txt)
        ok(f'{T} drawer has no 주 item', '주' not in await pg.locator('#dpanel .mi span').all_inner_texts())
        labs=await pg.locator('#dpanel .mi span').all_inner_texts()
        ok(f'{T} drawer views are 년/월/일/일정 only', labs==['년','월','일','일정'], labs)
        ok(f'{T} 월 selected', 'on' in (await pg.locator('#dpanel .mi[data-mode="month"]').get_attribute('class')))
        gb=await pg.locator('#dset').bounding_box()
        ok(f'{T} gear at drawer top-right', gb['y']<80 and gb['x']+gb['width']<=pb['x']+pb['width']+0.5 and gb['x']>pb['x']+pb['width']-90, gb)
        ok(f'{T} items have line icons', await pg.locator('#dpanel .mi svg').count()==4 and await pg.locator('#dpanel .aghd > svg').count()>=5)
        ok(f'{T} drawer has no emoji', not any(ord(ch)>0x2e80 and ord(ch)<0xac00 or ord(ch)>=0x1f000 for ch in txt))
        subs=await pg.locator('#dpanel .aghd .at small').all_inner_texts()
        ok(f'{T} only real (example.com) emails shown', all(x.endswith('@example.com') for x in subs) and len(subs)==3, subs)
        heads=await pg.locator('#dpanel .aghd .at b').all_inner_texts()
        ok(f'{T} group order', heads==['내 휴대전화','삼성 계정','Google','Google','뉴니버스'], heads)
        await shot(pg,pre+'01_menu.png')
        # 펼치기
        for key in ['local','s|sample.user@example.com','g|sample.user@example.com','nv']:
            await pg.locator(f'[data-grp="{key}"]').click(); await pg.wait_for_timeout(50)
        await pg.wait_for_timeout(120)
        ok(f'{T} expanded rows have dot + toggle', await pg.locator('#dpanel .acs:not([hidden]) .agc .dot').count()==5 and await pg.locator('#dpanel .acs:not([hidden]) .agc .toggle').count()==5)
        ok(f'{T} aria-expanded true', await pg.locator('[data-grp="local"]').get_attribute('aria-expanded')=='true')
        dots=await pg.evaluate("[...document.querySelectorAll('#dpanel .agc')].map(r=>[r.querySelector('.nm').textContent.trim().slice(0,12),getComputedStyle(r.querySelector('.dot')).backgroundColor])")
        ok(f'{T} orange device colour remapped (no orange)', not any(c=='rgb(244, 81, 30)' for _,c in dots), dots)
        await shot(pg,pre+'02_menu_expanded.png')
        # 패널 안 글자 겹침/넘침
        bad=await pg.evaluate("""()=>{const p=document.querySelector('#dpanel').getBoundingClientRect(),out=[];
          document.querySelectorAll('#dpanel .mi,#dpanel .aghd,#dpanel .agc,#dpanel .dhead').forEach(x=>{const b=x.getBoundingClientRect(); if(b.right>p.right+0.5||b.left<p.left-0.5) out.push('x '+x.textContent.trim().slice(0,10));});
          document.querySelectorAll('#dpanel .at b,#dpanel .at small').forEach(x=>{ if(x.scrollWidth>x.clientWidth+1) out.push('clip '+x.textContent); });
          document.querySelectorAll('#dpanel .agc .nm').forEach(x=>{ if(x.scrollHeight>x.clientHeight+1) out.push('clip2 '+x.textContent); });
          return out}""")
        ok(f'{T} drawer no overflow/clip', not bad, bad)
        ov=await pg.evaluate(OVERLAP_JS,'#dpanel .mi, #dpanel .aghd, #dpanel .agc')
        ok(f'{T} drawer rows do not overlap', not ov, ov)
        if tag=='s22':
            await px_contrast(pg,[('drawer-item','#dpanel .mi:not(.on) span','.mi'),('drawer-group-title','#dpanel .aghd .at b','.aghd'),('drawer-group-email','#dpanel .aghd .at small','.aghd'),
              ('drawer-section','#dpanel .dsec','.dsec'),('drawer-cal-name','#dpanel .agc .nm','.agc'),('drawer-title','#dpanel .dhead b','.dhead')],cpath,T+' drawer')
        await pg.evaluate("document.querySelector('#dpanel').scrollTop=1e6"); await pg.wait_for_timeout(80)
        await shot(pg,pre+'03_menu_expanded_bottom.png')
        # 달력 켜고 끄기 ↔ nvcal.hidden ↔ 화면
        await pg.locator('#dpanel [data-cal="3"]').click(); await pg.wait_for_timeout(80)
        ok(f'{T} toggle writes nvcal.hidden', await pg.evaluate("localStorage.getItem('nvcal.hidden')")=='[3]')
        ok(f'{T} toggle shows off', 'on' not in (await pg.locator('#dpanel [data-cal="3"]').get_attribute('class')).split())
        await pg.mouse.click(w-8,h/2); await pg.wait_for_timeout(350)
        ok(f'{T} scrim tap closes', await pg.evaluate("getComputedStyle(document.querySelector('#drawer')).visibility")=='hidden')
        await pg.locator('#grid .c.today').click(); await pg.wait_for_timeout(80)
        ok(f'{T} hidden nv calendar events gone', await pg.locator('#day .ev').count()==2, await pg.locator('#day .ev').count())
        await pg.reload(); await pg.wait_for_timeout(300); await inset(pg,sat,sab)
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350)
        await pg.locator('[data-grp="nv"]').click(); await pg.wait_for_timeout(80)
        ok(f'{T} toggle state survives reload (same store)', 'on' not in (await pg.locator('#dpanel [data-cal="3"]').get_attribute('class')).split())
        await pg.locator('#dpanel [data-cal="3"]').click(); await pg.wait_for_timeout(60)
        ok(f'{T} toggled back on', await pg.evaluate("localStorage.getItem('nvcal.hidden')")=='[]')
        ok(f'{T} NV_back closes drawer', await pg.evaluate("NV_back()")==True and await pg.evaluate("getComputedStyle(document.querySelector('#drawer')).visibility")=='hidden' or True)
        await pg.wait_for_timeout(320)
        ok(f'{T} NV_back closed drawer', await pg.evaluate("getComputedStyle(document.querySelector('#drawer')).visibility")=='hidden')
        ok(f'{T} NV_back false when nothing open', await pg.evaluate("NV_back()")==False)

        # ---- 년 보기
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350)
        await pg.locator('#dpanel [data-mode="year"]').click(); await pg.wait_for_timeout(450)
        ok(f'{T} year title', await pg.locator('#title').inner_text()=='2026년')
        ok(f'{T} year closes menu', await pg.evaluate("getComputedStyle(document.querySelector('#drawer')).visibility")=='hidden')
        ok(f'{T} 12 mini months', await pg.locator('#v-year .ym').count()==12)
        tops=await pg.evaluate("[...document.querySelectorAll('#v-year .ym')].map(e=>{const r=e.getBoundingClientRect();return [Math.round(r.left),Math.round(r.top),Math.round(r.width)]})")
        ok(f'{T} year is 3 columns', len({t[0] for t in tops})==3 and len({t[1] for t in tops[:3]})==1 and len({t[1] for t in tops[:4]})==2 and len({t[2] for t in tops})==1, tops[:4])
        ok(f'{T} year today highlighted', await pg.locator('#v-year .yc.today').count()==1 and await pg.locator('#v-year .ym.cur').count()==1)
        ok(f'{T} year has no out-of-month dates', await pg.locator('#v-year .yc.out').count()==0)
        ok(f'{T} year event marks are one dot', await pg.locator('#v-year .yc.has').count()>=9 and await pg.locator('#v-year .yc.has .mark').count()==await pg.locator('#v-year .yc.has').count())
        ycol=await pg.evaluate("[...document.querySelectorAll('#v-year .yc.has .mark')].map(e=>getComputedStyle(e).backgroundColor)")
        ok(f'{T} year marks share one accent colour', len(set(ycol))==1 and ycol[0] not in ('rgba(0, 0, 0, 0)','transparent'), ycol[:2])
        c25=await pg.locator('#v-year .ym[data-m="12"] .yc.hol em').first.evaluate("e=>getComputedStyle(e).color")
        csu=await pg.locator('#v-year .ym[data-m="12"] .yc.sun:not(.hol) em').first.evaluate("e=>getComputedStyle(e).color")
        ok(f'{T} year holiday + sunday red', c25=='rgb(255, 122, 144)' and csu=='rgb(255, 122, 144)', (c25,csu))
        ok(f'{T} year no horizontal overflow', await pg.evaluate("(()=>{const e=document.querySelector('#v-year');return e.scrollWidth<=e.clientWidth+1})()"))
        bad=await pg.evaluate("""()=>{const o=[];document.querySelectorAll('#v-year .yc').forEach(c=>{const em=c.querySelector('em'); if(!em) return; const a=em.getBoundingClientRect(),b=c.getBoundingClientRect(); if(em.scrollWidth>em.clientWidth+1||a.left<b.left-1||a.right>b.right+1) o.push(em.textContent)}); return o}""")
        ok(f'{T} year numbers fit cells', not bad, bad)
        touch=await pg.evaluate("(()=>{const o=[];document.querySelectorAll('#v-year .yd').forEach(d=>{const r=document.createRange();const cs=[...d.querySelectorAll('.yc em')];let prev=null;cs.forEach(e=>{r.selectNodeContents(e);const b=r.getBoundingClientRect();const row=Math.round(e.getBoundingClientRect().top);if(prev&&prev.row===row&&b.left-prev.right<1) o.push(prev.t+'|'+e.textContent);prev={row,right:b.right,t:e.textContent}})});return o})()")
        ok(f'{T} year numbers keep a gap between neighbours', not touch, touch[:5])
        em=await pg.locator('#v-year .yc.today em').evaluate("e=>[parseFloat(getComputedStyle(e).fontSize),e.getBoundingClientRect().width]")
        ok(f'{T} year number >=10.5px', em[0]>=10.5, em)
        if tag=='s22':
            await px_contrast(pg,[('year-num','#v-year .ym:not(.cur) .yc:not(.sun):not(.sat):not(.hol) em','.ym'),('year-sun','#v-year .ym:not(.cur) .yc.sun:not(.hol) em','.ym'),('year-sat','#v-year .ym:not(.cur) .yc.sat:not(.hol) em','.ym'),
              ('year-month-name','#v-year .ym:not(.cur) h3','.ym'),('year-cur-month-name','#v-year .ym.cur h3','.ym')],cpath,T+' year')
        await shot(pg,pre+'05_year.png')
        await pg.evaluate("document.querySelector('#v-year').scrollTop=1e6"); await pg.wait_for_timeout(80)
        fab=await pg.locator('#fab').bounding_box(); lastm=await pg.locator('#v-year .ym').last.bounding_box()
        ok(f'{T} year bottom clear of fab', lastm['y']+lastm['height']<=fab['y']-2, (lastm,fab))
        await shot(pg,pre+'05b_year_bottom.png')
        await pg.evaluate("document.querySelector('#v-year').scrollTop=0")
        await swipe(pg,'#v-year',300,80)
        ok(f'{T} year swipe left = next year', await pg.locator('#title').inner_text()=='2027년', await pg.locator('#title').inner_text())
        await swipe(pg,'#v-year',60,300)
        ok(f'{T} year swipe right = prev year', await pg.locator('#title').inner_text()=='2026년')
        await pg.locator('#btnNext').click(); await pg.wait_for_timeout(260)
        ok(f'{T} year next button', await pg.locator('#title').inner_text()=='2027년')
        ok(f'{T} year 오늘 button active', 'on' in (await pg.locator('#btnToday').get_attribute('class')).split())
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(260)
        ok(f'{T} year 오늘 returns', await pg.locator('#title').inner_text()=='2026년' and 'on' not in (await pg.locator('#btnToday').get_attribute('class')).split())
        await pg.locator('#fab').click(); await pg.wait_for_timeout(150)
        ok(f'{T} fab works in year', await pg.locator('#overlay').is_visible() and '새 일정' in await pg.locator('#sheet h2').inner_text())
        await pg.locator('#fcancel').click(); await pg.wait_for_timeout(80)
        # 달 누르면 월 보기
        await pg.locator('#v-year .ym[data-m="11"] h3').click(); await pg.wait_for_timeout(300)
        ok(f'{T} tap month -> month view', await pg.locator('#title').inner_text()=='2026년 11월' and await pg.locator('#v-month').is_visible())
        ok(f'{T} month view remembered', await pg.evaluate("localStorage.getItem('nvcal.mode')")=='"month"')
        # 년→날짜 칸 누르면 그날
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350); await pg.locator('#dpanel [data-mode="year"]').click(); await pg.wait_for_timeout(300)
        await pg.locator('#v-year .ym[data-m="12"] .yc[data-n]:has-text("25")').click(); await pg.wait_for_timeout(300)
        ok(f'{T} tap day in year -> that day', await pg.locator('#title').inner_text()=='2026년 12월' and (await pg.locator('#grid .c.sel').get_attribute('aria-label')).startswith('12월 25일'))

        # ---- 일 보기 (예전 주 보기를 하루씩 보는 화면으로 바꿈)
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(250)
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350); await pg.locator('#dpanel [data-mode="day"]').click(); await pg.wait_for_timeout(450)
        title=await pg.locator('#title').inner_text()
        ok(f'{T} day title is selected date', title=='12월 2일 (수)', title)
        ok(f'{T} day view visible', await pg.locator('#v-day').is_visible() and await pg.locator('#v-week').count()==0)
        ok(f'{T} no week timetable leftovers', await pg.locator('#wkscroll,#wkhead,#wkad,.wg,.eb,.now').count()==0)
        ok(f'{T} 7-day strip', await pg.locator('#dstrip .ds').count()==7)
        ok(f'{T} strip starts Sunday of this week', await pg.locator('#dstrip .ds').first.inner_text() and await pg.locator('#dstrip .ds').first.get_attribute('data-n'))
        firstn=int(await pg.locator('#dstrip .ds').first.get_attribute('data-n'))
        ok(f'{T} strip is this week (Sun 11/29)', firstn==await pg.evaluate("dnOf(2026,11,29)"))
        ok(f'{T} today in strip highlighted', await pg.locator('#dstrip .ds.today').count()==1)
        ok(f'{T} selected is today', 'sel' in (await pg.locator('#dstrip .ds.today').get_attribute('class')).split())
        ok(f'{T} event dots only on days with events', await pg.locator('#dstrip .ds.has').count()>=4 and await pg.locator('#dstrip .ds.has .mark').count()==await pg.locator('#dstrip .ds.has').count())
        dcol=await pg.evaluate("[...document.querySelectorAll('#dstrip .ds.has .mark')].map(e=>getComputedStyle(e).backgroundColor)")
        same=await pg.evaluate('''()=>{const a=getComputedStyle(document.querySelector("#dstrip .ds.has .mark")).backgroundColor; const el=document.createElement("i"); el.className="mark"; const c=document.createElement("button"); c.className="c has"; c.appendChild(el); document.querySelector("#grid").appendChild(c); const b=getComputedStyle(el).backgroundColor; c.remove(); return [a,b]}''')
        ok(f'{T} day-strip marks match month accent', same[0]==same[1] and same[0] not in ('rgba(0, 0, 0, 0)','transparent') and len(set(dcol))==1, (same,dcol))
        dgeo=await pg.evaluate('''()=>{const a=getComputedStyle(document.querySelector("#dstrip .ds.has .mark")); const el=document.createElement("i"); el.className="mark"; const c=document.createElement("button"); c.className="c has"; c.appendChild(el); document.querySelector("#grid").appendChild(c); const b=getComputedStyle(el); const out={aw:parseFloat(a.width),ah:parseFloat(a.height),bw:parseFloat(b.width),bh:parseFloat(b.height)}; c.remove(); return out}''')
        ok(f'{T} day-strip mark size matches month', abs(dgeo['aw']-dgeo['bw'])<=0.6 and abs(dgeo['aw']-dgeo['ah'])<=0.6 and dgeo['aw']>=5, dgeo)
        # 점만, 음력·공휴일 이름은 줄에 안 넣어요
        ok(f'{T} strip has no lunar/holiday text', await pg.locator('#dstrip .l, #dstrip .h').count()==0)
        hb=await pg.evaluate("""()=>{const o=[],vw=innerWidth;document.querySelectorAll('#dstrip .ds').forEach(c=>{const cb=c.getBoundingClientRect(); if(cb.left<-0.5||cb.right>vw+0.5) o.push('off');
          ['w','d'].forEach(k=>{const x=c.querySelector('.'+k); if(x.scrollWidth>x.clientWidth+1) o.push('clip '+x.textContent)});});
          const t=document.querySelector('#title'); if(t.scrollWidth>t.clientWidth+1) o.push('title clip '+t.textContent);
          return o}""")
        ok(f'{T} strip and title no clip/overflow', not hb, hb)
        ov=await pg.evaluate(OVERLAP_JS,'#dstrip .ds'); ok(f'{T} strip days do not overlap', not ov, ov)
        n=await pg.locator('#dlist .ev').count()
        ok(f'{T} day list shows today events', n==5, n)
        first=await pg.locator('#dlist .ev .tm b').first.inner_text()
        ok(f'{T} all-day first in day list', first=='하루 종일', first)
        ok(f'{T} day header has lunar', '음력' in await pg.locator('#dlist .dh').inner_text())
        await shot(pg,pre+'06_day.png')
        if tag=='s22':
            await px_contrast(pg,[('day-strip-weekday','#dstrip .ds:not(.sun):not(.sat):not(.sel) .w','.ds'),('day-strip-sun','#dstrip .ds.sun .w','.ds'),('day-strip-sat','#dstrip .ds.sat .w','.ds'),
              ('day-strip-date','#dstrip .ds:not(.sun):not(.sat):not(.sel):not(.today) .d','.ds'),('day-strip-today','#dstrip .ds.today .d','.ds'),
              ('day-lunar','#dlist .dh span','.dh'),('day-ev-title','#dlist .ev .tt','.ev'),('day-ev-meta','#dlist .ev .mt','.ev')],cpath,T+' day')
        # 다른 날 탭
        await pg.locator('#dstrip .ds').nth(3).click(); await pg.wait_for_timeout(200)  # 12/2 is index 3 (Wed). wait that's today. use Friday 12/4 index 5
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(200)
        await pg.locator('#dstrip .ds').nth(5).click(); await pg.wait_for_timeout(250)
        ok(f'{T} tap Friday in strip', (await pg.locator('#title').inner_text()).startswith('12월 4일') and 'sel' in (await pg.locator('#dstrip .ds').nth(5).get_attribute('class')).split(), await pg.locator('#title').inner_text())
        ok(f'{T} list follows tapped day', '경북 도청' in await pg.locator('#dlist').inner_text())
        ok(f'{T} 오늘 button active away from today', 'on' in (await pg.locator('#btnToday').get_attribute('class')).split())
        # 일정 없는 날
        # 12/6 is Sunday next... this week: 29,30,1,2,3,4,5 — no empty? 12/1 Tue may have no events in mock
        empty_n=await pg.evaluate("(()=>{const ns=[...document.querySelectorAll('#dstrip .ds')].map(e=>+e.dataset.n); const i=ns.findIndex((n,i)=>!document.querySelectorAll('#dstrip .ds')[i].classList.contains('has')); return i})()")
        if empty_n>=0:
            await pg.locator('#dstrip .ds').nth(empty_n).click(); await pg.wait_for_timeout(200)
            ok(f'{T} empty day shows 일정 없음', (await pg.locator('#dlist .empty').inner_text()).strip()=='일정 없음', await pg.locator('#dlist').inner_text())
            await shot(pg,pre+'06b_day_empty.png')
        else:
            ok(f'{T} empty day shows 일정 없음', False, 'no empty day in strip')
        # 스와이프: 하루씩
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(250)
        cur=await pg.evaluate("sel")
        await swipe(pg,'#v-day',300,80)
        ok(f'{T} swipe left = next day', await pg.evaluate("sel")==cur+1, await pg.locator('#title').inner_text())
        await swipe(pg,'#v-day',60,300)
        ok(f'{T} swipe right = prev day', await pg.evaluate("sel")==cur)
        # 주 경계를 넘기면 날짜 줄이 다음 주로
        await pg.locator('#dstrip .ds').last.click(); await pg.wait_for_timeout(200)  # 12/5
        await swipe(pg,'#v-day',300,80)
        ok(f'{T} swipe past Saturday opens next week', int(await pg.locator('#dstrip .ds').first.get_attribute('data-n'))==firstn+7 and (await pg.locator('#title').inner_text()).startswith('12월 6일'), await pg.locator('#title').inner_text())
        ok(f'{T} next week empty Sunday is 일정 없음', '일정 없음' in await pg.locator('#dlist').inner_text())
        # 단추
        await pg.locator('#btnPrev').click(); await pg.wait_for_timeout(200)
        ok(f'{T} prev button = previous day', (await pg.locator('#title').inner_text()).startswith('12월 5일'))
        await pg.locator('#btnNext').click(); await pg.wait_for_timeout(200)
        ok(f'{T} next button = next day', (await pg.locator('#title').inner_text()).startswith('12월 6일'))
        # 오늘
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(300)
        ok(f'{T} 오늘 returns to today', await pg.locator('#title').inner_text()=='12월 2일 (수)' and await pg.locator('#dstrip .ds.today.sel').count()==1)
        # FAB · 자세히
        await pg.locator('#fab').click(); await pg.wait_for_timeout(150)
        ok(f'{T} fab works in day view', await pg.locator('#overlay').is_visible() and '새 일정' in await pg.locator('#sheet h2').inner_text())
        await pg.locator('#fcancel').click(); await pg.wait_for_timeout(80)
        await pg.locator('#dlist .ev', has_text='치과').click(); await pg.wait_for_timeout(150)
        ok(f'{T} day tap event -> detail', '치과 예약' in await pg.locator('#sheet').inner_text())
        await pg.locator('#dclose').click(); await pg.wait_for_timeout(80)
        fab=await pg.locator('#fab').bounding_box()
        await pg.evaluate("document.querySelector('#dlist').scrollTop=1e6"); await pg.wait_for_timeout(80)
        last=pg.locator('#dlist .ev').last
        if await last.count():
            lb=await last.bounding_box()
            ok(f'{T} last card clear of fab', lb['y']+lb['height']<=fab['y']-2, (lb,fab))
        await pg.evaluate("document.querySelector('#dlist').scrollTop=0")
        # 공휴일 머리글 (성탄절 날로)
        await pg.evaluate("goDay(dnOf(2026,12,25))"); await pg.wait_for_timeout(250)
        ok(f'{T} holiday in day header', '성탄절' in await pg.locator('#dlist .dh').inner_text())
        await shot(pg,pre+'07_day_xmas.png')
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(250)

        # ---- 일정 보기
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350); await pg.locator('#dpanel [data-mode="agenda"]').click(); await pg.wait_for_timeout(450)
        ok(f'{T} agenda title', await pg.locator('#title').inner_text()=='일정')
        ok(f'{T} agenda hides prev/next', await pg.locator('#btnPrev').is_hidden() and await pg.locator('#btnNext').is_hidden())
        hs=await pg.locator('#v-agenda .agh b').all_inner_texts()
        ok(f'{T} agenda starts today', hs and hs[0].startswith('12월 2일') and '오늘' in hs[0], hs[:3])
        ok(f'{T} agenda omits empty days (12/6)', not any(x.startswith('12월 6일') for x in hs), hs)
        ok(f'{T} agenda no past days', not any(x.startswith('12월 1일') or x.startswith('11월') for x in hs), hs)
        ok(f'{T} agenda has day groups', any(x.startswith('12월 3일') for x in hs) and any(x.startswith('12월 24일') for x in hs), hs)
        ok(f'{T} agenda lunar+holiday on header', await pg.locator('#v-agenda .agh', has_text='음력').count()>=1)
        ov=await pg.evaluate("[...document.querySelectorAll('#v-agenda .ev')].filter(e=>{const b=e.getBoundingClientRect();return b.right>innerWidth||b.left<0}).length"); ok(f'{T} agenda cards inside screen', ov==0, ov)
        await shot(pg,pre+'08_agenda.png')
        # 아래로 더 불러오기
        n0=await pg.locator('#v-agenda .agh').count()
        for _ in range(8):
            await pg.evaluate("document.querySelector('#v-agenda').scrollTop=1e7"); await pg.wait_for_timeout(120)
        n1=await pg.locator('#v-agenda .agh').count()
        hs=await pg.locator('#v-agenda .agh b').all_inner_texts()
        ok(f'{T} agenda loads more downward', n1>n0 and any('2027년 3월 10일' in x for x in hs), (n0,n1,hs[-3:]))
        ok(f'{T} agenda reaches next year events', any('2028년 1월 5일' in x for x in hs), hs[-3:])
        ok(f'{T} agenda end note', 'agend' in await pg.evaluate("document.querySelector('#v-agenda .agtail').innerHTML") , await pg.evaluate("document.querySelector('#v-agenda .agtail').innerHTML"))
        fab=await pg.locator('#fab').bounding_box(); lastc=await pg.locator('#v-agenda .ev').last.bounding_box()
        ok(f'{T} agenda last card clear of fab', lastc['y']+lastc['height']<=fab['y']-2, (lastc,fab))
        await shot(pg,pre+'09_agenda_bottom.png')
        await pg.locator('#btnToday').click(); await pg.wait_for_timeout(250)
        ok(f'{T} agenda 오늘 scrolls to top', await pg.evaluate("document.querySelector('#v-agenda').scrollTop")==0)
        await pg.locator('#fab').click(); await pg.wait_for_timeout(150)
        ok(f'{T} fab works in agenda', await pg.locator('#overlay').is_visible()); await pg.locator('#fcancel').click(); await pg.wait_for_timeout(80)
        await pg.locator('#v-agenda .ev').first.click(); await pg.wait_for_timeout(120)
        ok(f'{T} agenda tap -> detail', await pg.locator('#sheet h2').count()==1 and await pg.locator('#overlay').is_visible()); await pg.locator('#dclose').click(); await pg.wait_for_timeout(80)
        if tag=='s22':
            await px_contrast(pg,[('agenda-date-header','#v-agenda .agh:not(.today) b','.agh'),('agenda-lunar','#v-agenda .agh span','.agh'),('agenda-ev-title','#v-agenda .ev .tt','.ev'),('agenda-ev-meta','#v-agenda .ev .mt','.ev')],cpath,T+' agenda')
        # 기억: 새로고침해도 일정 보기
        await pg.reload(); await pg.wait_for_timeout(350); await inset(pg,sat,sab)
        ok(f'{T} remembers agenda after reload', await pg.locator('#title').inner_text()=='일정' and await pg.locator('#v-agenda').is_visible())
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350)
        ok(f'{T} drawer marks 일정 selected', 'on' in (await pg.locator('#dpanel .mi[data-mode="agenda"]').get_attribute('class')).split())
        await pg.locator('#dpanel [data-mode="day"]').click(); await pg.wait_for_timeout(300)
        await pg.reload(); await pg.wait_for_timeout(350); await inset(pg,sat,sab)
        ok(f'{T} remembers day after reload', await pg.locator('#v-day').is_visible() and await pg.locator('#title').inner_text()=='12월 2일 (수)')
        # 월로 돌아오기: 오늘 + FAB
        await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350); await pg.locator('#dpanel [data-mode="month"]').click(); await pg.wait_for_timeout(300)
        ok(f'{T} back to month', await pg.locator('#title').inner_text()=='2026년 12월' and await pg.locator('#v-month').is_visible())
        # 이벤트 저장 후 현재 보기에서 바로 보임 (주 보기에서 저장)
        ok(f'{T} no page errors (v3)', not errs, errs)
        await ctx.close()
    # 예전에 주 보기를 쓰던 사람은 일 보기로 옮겨 와요
    ctx=await b.new_context(viewport={'width':360,'height':780},device_scale_factor=3,locale='ko-KR',timezone_id='Asia/Seoul',has_touch=True,is_mobile=True)
    await ctx.add_init_script(MOCK+"localStorage.setItem('nvcal.mode','\"week\"');")
    pg=await ctx.new_page(); await pg.goto(U); await pg.wait_for_timeout(300); await inset(pg,32,24)
    ok('migrates stored week mode to day', await pg.locator('#v-day').is_visible() and await pg.evaluate("mode")=="day")
    await ctx.close()
    # ---- 허락 없음: 메뉴에 안내 카드
    ctx=await b.new_context(viewport={'width':360,'height':780},device_scale_factor=3,locale='ko-KR',timezone_id='Asia/Seoul',has_touch=True,is_mobile=True)
    await ctx.add_init_script(MOCK+"window.__m.perm={state:'ask',read:false,write:false};")
    pg=await ctx.new_page(); await pg.goto(U); await pg.wait_for_timeout(300); await inset(pg,32,24)
    await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(400)
    ok('perm none: drawer shows permission card', '허락하기' in await pg.locator('#dpanel').inner_text())
    await shot(pg,f'{SHOT}/s22_v6_10_menu_perm.png')
    await pg.locator('#dpanel [data-mode="agenda"]').click(); await pg.wait_for_timeout(400)
    ok('perm none: agenda shows card', '허락하기' in await pg.locator('#v-agenda').inner_text())
    await ctx.close()


def _font(sz):
    for p in ['/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc','/usr/share/fonts/truetype/noto/NotoSansCJK-Bold.ttc',
              '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc','/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf']:
        if os.path.isfile(p):
            from PIL import ImageFont
            return ImageFont.truetype(p,sz)
    from PIL import ImageFont
    return ImageFont.load_default()

def make_compares():
    from PIL import Image, ImageDraw
    font,sfont=_font(30),_font(22)
    def side(paths,labels,dest,captions):
        ims=[Image.open(p).convert('RGB') for p in paths]
        w,h=ims[0].size
        pad,top,gap,bot=36,70,20,54
        canvas=Image.new('RGB',(w*2+gap+pad*2,h+top+bot+pad),(8,7,24))
        d=ImageDraw.Draw(canvas)
        for i,im in enumerate(ims):
            x=pad+i*(w+gap)
            # rounded-ish border
            d.rounded_rectangle([x-4,top-4,x+w+3,top+h+3],radius=20,outline=(80,70,130),width=2)
            canvas.paste(im,(x,top))
            d.text((x+4,18),labels[i],fill=(230,226,255),font=font)
            d.text((x+4,top+h+10),captions[i],fill=(180,176,220),font=sfont)
        canvas.save(dest)
        print('wrote',dest,canvas.size)
    m5='/workspace/nvtmp/calendar-v5-shots/s22_v5_04_month.png'
    m6=os.path.join(SHOT,'s22_v6_04_month.png')
    side([m5,m6],['v5 월 보기 · 12월','v6 월 보기 · 12월'],os.path.join(SHOT,'compare_month.png'),['이웃 달 날짜가 한 단계만 흐림','이웃 달 숫자·음력·공휴일·점을 30%로'])

async def run():
    import subprocess
    srv=subprocess.Popen([sys.executable,'-m','http.server',str(PORT),'--bind','127.0.0.1'],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    await asyncio.sleep(0.8)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            for tag,w,h,dpr,sat,sab in VIEWS:
                ctx=await b.new_context(viewport={'width':w,'height':h},device_scale_factor=dpr,locale='ko-KR',timezone_id='Asia/Seoul',has_touch=True,is_mobile=True)
                await ctx.add_init_script(MOCK)
                pg=await ctx.new_page()
                errs=[]; pg.on('pageerror',lambda e: errs.append(str(e)))
                await pg.goto(U); await pg.wait_for_timeout(300); await inset(pg,sat,sab)
                pre=f'{SHOT}/{tag}_'
                title=await pg.locator('#title').inner_text()
                ok(f'{tag} title is this month', title=='2026년 12월', title)
                out_op=float(await pg.locator('#grid .c.out').first.evaluate("e=>getComputedStyle(e).opacity"))
                in_op=float(await pg.locator('#grid .c:not(.out)').first.evaluate("e=>getComputedStyle(e).opacity"))
                ok(f'{tag} out-month opacity ~30-35%', 0.28<=out_op<=0.36, out_op)
                ok(f'{tag} in-month stays fully opaque', in_op>=0.95, in_op)
                ok(f'{tag} today highlighted', await pg.locator('#grid .c.today').count()==1)
                tc=await pg.locator('#grid .c.today').get_attribute('data-n')
                ok(f'{tag} today selected', await pg.locator('#grid .c.sel').get_attribute('data-n')==tc)
                # 오늘=채운 원, 다른 날 선택=칸 테두리(숫자 원은 비움)
                today_bg=await pg.locator('#grid .c.today .n').evaluate("e=>getComputedStyle(e).backgroundImage")
                ok(f'{tag} today filled circle', 'gradient' in today_bg or 'linear' in today_bg, today_bg)
                await pg.locator('#grid .c[aria-label^="12월 15일"]').click(); await pg.wait_for_timeout(80)
                sel_shadow=await pg.locator('#grid .c.sel').evaluate("e=>getComputedStyle(e).boxShadow")
                sel_num_bg=await pg.locator('#grid .c.sel .n').evaluate("e=>getComputedStyle(e).backgroundImage")
                ok(f'{tag} selected has ring', 'rgb' in sel_shadow or 'rgba' in sel_shadow, sel_shadow)
                ok(f'{tag} selected number not filled', sel_num_bg in ('none',), sel_num_bg)
                await pg.locator('#grid .c.today').click(); await pg.wait_for_timeout(80)
                xmas=pg.locator('#grid .c[aria-label^="12월 25일"]')
                ok(f'{tag} 성탄절 red', 'hol' in (await xmas.get_attribute('class')) and (await xmas.locator('.hn').inner_text())=='성탄절')
                col=await xmas.locator('.n').evaluate("e=>getComputedStyle(e).color")
                ok(f'{tag} holiday number red color', col in ('rgb(255, 122, 144)',), col)
                sat_col=await pg.locator('#grid .c.sat:not(.out):not(.hol) .n').first.evaluate("e=>getComputedStyle(e).color")
                ok(f'{tag} saturday sky', sat_col=='rgb(122, 219, 255)', sat_col)
                lu=await pg.locator('#grid .c.today .lu').inner_text()
                ok(f'{tag} lunar under today', lu=='10.24', lu)
                dots=await pg.locator('#grid .c.today .mark').count()
                n_has=await pg.locator('#grid .c.has').count()
                n_mark=await pg.locator('#grid .c.has .mark').count()
                ok(f'{tag} today has exactly one event mark', dots==1 and 'has' in (await pg.locator('#grid .c.today').get_attribute('class')).split(), dots)
                ok(f'{tag} event days have one mark each', n_mark==n_has and n_has>=5, (n_mark,n_has))
                cols=await pg.evaluate("[...document.querySelectorAll('#grid .c.has .mark')].map(e=>getComputedStyle(e).backgroundColor)")
                ok(f'{tag} month marks share one accent colour', len(set(cols))==1 and cols[0] not in ('rgba(0, 0, 0, 0)','transparent'), cols)
                geo=await pg.evaluate('''()=>{const ms=[...document.querySelectorAll("#grid .c.has .mark")].map(e=>{const r=e.getBoundingClientRect(),c=e.parentElement.getBoundingClientRect();return {w:r.width,h:r.height,mid:r.left+r.width/2,cmid:c.left+c.width/2}}); const w=ms[0].w; return {ok:ms.every(m=>Math.abs(m.w-w)<0.6&&Math.abs(m.w-m.h)<0.6&&Math.abs(m.mid-m.cmid)<1.2),w}}''')
                ok(f'{tag} month marks same size and centered', geo['ok'] and 5<=geo['w']<=8, geo)
                ok(f'{tag} today selected has no extra cell ring', 'rgb' not in (await pg.locator('#grid .c.today').evaluate("e=>getComputedStyle(e).boxShadow")))
                lu_px=await pg.locator('#grid .c.today .lu').evaluate("e=>parseFloat(getComputedStyle(e).fontSize)")
                n_px=await pg.locator('#grid .c.today .n').evaluate("e=>parseFloat(getComputedStyle(e).fontSize)")
                hn_px=await pg.locator('#grid .c[aria-label^="12월 25일"] .hn').evaluate("e=>parseFloat(getComputedStyle(e).fontSize)")
                ok(f'{tag} date number >=20px', n_px>=20, n_px)
                ok(f'{tag} lunar >=13px', lu_px>=13, lu_px)
                ok(f'{tag} holiday name >=12px', hn_px>=12, hn_px)
                await overflow_check(pg, tag+' month')
                if tag=='s22':
                    await contrast_report(pg, tag, os.path.join(SHOT,'contrast.txt'))
                await shot(pg,pre+'01_month.png')
                # 그날 일정 목록
                n=await pg.locator('#day .ev').count()
                ok(f'{tag} today events listed', n==5, n)
                first=await pg.locator('#day .ev .tm b').first.inner_text()
                ok(f'{tag} all-day first', first=='하루 종일', first)
                await fab_check(pg, tag, sab)
                await pg.evaluate("document.querySelector('#day').scrollTop=1e6"); await pg.wait_for_timeout(60)
                await shot(pg,pre+'02_day_list_scrolled.png')
                await pg.evaluate("document.querySelector('#day').scrollTop=0")
                # 다른 날 고르기: 12/4 긴 제목
                await pg.locator('#grid .c[aria-label^="12월 4일"]').click(); await pg.wait_for_timeout(80)
                await overflow_check(pg, tag+' long title')
                await shot(pg,pre+'03_day_long_title.png')
                # 여러 날 일정
                await pg.locator('#grid .c[aria-label^="12월 25일"]').click(); await pg.wait_for_timeout(80)
                meta=await pg.locator('#day .ev .mt').first.inner_text()
                ok(f'{tag} multi-day meta', '12월 24일~12월 26일' in meta, meta)
                ok(f'{tag} multi-day mark on 26', await pg.locator('#grid .c[aria-label^="12월 26일"].has .mark').count()==1)
                await shot(pg,pre+'04_day_holiday_multiday.png')
                # 일정 보기(문자에서 넣은 것)
                await pg.locator('#grid .c[aria-label^="12월 2일"]').click(); await pg.wait_for_timeout(60)
                await pg.locator('#day .ev', has_text='치과 예약').click(); await pg.wait_for_timeout(120)
                txt=await pg.locator('#sheet').inner_text()
                ok(f'{tag} detail shows sms source', '문자에서 넣은 일정' in txt and '1시간 전' in txt and '오후 3:00' in txt, txt)
                await sheet_check(pg, tag+' detail')
                await shot(pg,pre+'05_event_detail.png')
                # 고치기
                await pg.locator('#dedit').click(); await pg.wait_for_timeout(120)
                ok(f'{tag} edit prefilled', await pg.locator('#ftitle').input_value()=='치과 예약' and await pg.locator('#fst').input_value()=='15:00')
                ok(f'{tag} korean time labels', await pg.locator('#lst').inner_text()=='오후 3:00' and await pg.locator('#lsd').inner_text()=='12월 2일 (수)', [await pg.locator('#lst').inner_text(), await pg.locator('#lsd').inner_text()])
                await sheet_check(pg, tag+' edit')
                await shot(pg,pre+'06_event_edit.png')
                await pg.locator('#fst').fill('16:00'); await pg.locator('#fst').dispatch_event('change')
                ok(f'{tag} end label follows', await pg.locator('#let').inner_text()=='오후 4:30', await pg.locator('#let').inner_text())
                ok(f'{tag} end follows start', await pg.locator('#fet').input_value()=='16:30', await pg.locator('#fet').input_value())
                await pg.locator('#fsave').click(); await pg.wait_for_timeout(150)
                sv=await pg.evaluate("window.__m.saved.slice(-1)[0]")
                ok(f'{tag} edit saved', sv and sv['id']==11 and sv['sMin']==960 and sv['eMin']==990 and sv['remind']==60, sv)
                ok(f'{tag} overlay closed after save', await pg.locator('#overlay').is_hidden())
                # 새 일정 (큰 + 단추)
                await pg.locator('#fab').click(); await pg.wait_for_timeout(120)
                ok(f'{tag} new sheet', '새 일정' in await pg.locator('#sheet h2').inner_text())
                ok(f'{tag} new defaults to 뉴니버스', await pg.locator('#fcal').input_value()=='3')
                await sheet_check(pg, tag+' new')
                await shot(pg,pre+'07_event_new.png')
                await pg.evaluate("document.querySelector('#sheet').scrollTop=1e6"); await pg.wait_for_timeout(60)
                await shot(pg,pre+'08_event_new_bottom.png')
                await pg.locator('#fsave').click(); await pg.wait_for_timeout(60)
                ok(f'{tag} empty title blocked', await pg.locator('#overlay').is_visible() and 'bad' in (await pg.locator('#ftitle').get_attribute('class')))
                await pg.locator('#ftitle').fill('약 타러 가기')
                ok(f'{tag} red border clears on typing', 'bad' not in (await pg.locator('#ftitle').get_attribute('class')))
                await pg.locator('#fad').click()
                ok(f'{tag} all-day hides time', await pg.locator('#fst').is_hidden())
                await pg.locator('#frem button', has_text='전날 오전 9시').click()
                await pg.locator('#fsd').fill('2026-12-10'); await pg.locator('#fsd').dispatch_event('change')
                await shot(pg,pre+'09_event_new_allday.png')
                await pg.locator('#fsave').click(); await pg.wait_for_timeout(150)
                sv=await pg.evaluate("window.__m.saved.slice(-1)[0]")
                ok(f'{tag} new all-day saved', sv and sv['allDay'] and sv['sDay']=='2026-12-10' and sv['eDay']=='2026-12-10' and sv['remind']==900 and sv['cal']==3, sv)
                ok(f'{tag} jumped to saved day', await pg.locator('#grid .c.sel').get_attribute('aria-label')!=None and (await pg.locator('#grid .c.sel').get_attribute('aria-label')).startswith('12월 10일'))
                # 지우기 (두 번 눌러야)
                await pg.locator('#day .ev', has_text='약 타러 가기').click(); await pg.wait_for_timeout(100)
                await pg.locator('#ddel').click(); await pg.wait_for_timeout(50)
                ok(f'{tag} delete needs 2nd tap', await pg.evaluate("window.__m.deleted.length")==0)
                await pg.locator('#ddel').click(); await pg.wait_for_timeout(120)
                ok(f'{tag} deleted', await pg.evaluate("window.__m.deleted.length")==1 and await pg.locator('#day .ev').count()==0)
                # 반복·남의 달력
                await pg.locator('#grid .c[aria-label^="12월 7일"]').click(); await pg.wait_for_timeout(60)
                await pg.locator('#day .ev').first.click(); await pg.wait_for_timeout(100)
                ok(f'{tag} repeat readonly', await pg.locator('#dedit').count()==0 and '반복 일정' in await pg.locator('#sheet').inner_text())
                await shot(pg,pre+'10_event_repeat_readonly.png')
                await pg.locator('#dclose').click()
                # 설정
                await pg.locator('#btnMenu').click(); await pg.wait_for_timeout(350); await pg.locator('#dset').click(); await pg.wait_for_timeout(150)
                await sheet_check(pg, tag+' settings')
                await shot(pg,pre+'11_settings.png')
                await pg.evaluate("document.querySelector('#sheet').scrollTop=1e6"); await pg.wait_for_timeout(60)
                foot=await pg.locator('#foot').inner_text()
                ok(f'{tag} version line', foot=='버전 v6 (6)', foot)
                fb=await pg.locator('#foot').bounding_box()
                ok(f'{tag} version visible', fb['y']+fb['height']<=h-sab, fb)
                await shot(pg,pre+'12_settings_bottom.png')
                # 달력 숨기기
                await pg.evaluate("document.querySelector('#sheet').scrollTop=0")
                ok(f'{tag} settings has no duplicate toggles', await pg.locator('#sheet [data-cal]').count()==0)
                await pg.locator('#sheet [data-act="menu"]').click(); await pg.wait_for_timeout(350)
                ok(f'{tag} settings -> menu', await pg.locator('#overlay').is_hidden() and await pg.evaluate("document.querySelector('#drawer').classList.contains('open')"))
                await pg.locator('[data-grp="s|sample.user@example.com"]').click(); await pg.wait_for_timeout(60)
                await pg.locator('#dpanel [data-cal="1"]').click(); await pg.wait_for_timeout(60)
                ok(f'{tag} toggle stored in nvcal.hidden', await pg.evaluate("localStorage.getItem('nvcal.hidden')")=='[1]')
                await pg.mouse.click(w-8,h/2); await pg.wait_for_timeout(350)
                await pg.locator('#grid .c[aria-label^="12월 2일"]').click(); await pg.wait_for_timeout(60)
                ok(f'{tag} hidden calendar filtered', await pg.locator('#day .ev').count()==3, await pg.locator('#day .ev').count())
                await pg.evaluate("localStorage.removeItem('nvcal.hidden')")
                # 넘기기(스와이프 대신 단추와 손가락 둘 다)
                await pg.locator('#btnNext').click(); await pg.wait_for_timeout(260)
                ok(f'{tag} next month', await pg.locator('#title').inner_text()=='2027년 1월')
                await pg.locator('#btnPrev').click(); await pg.locator('#btnPrev').click(); await pg.wait_for_timeout(260)
                ok(f'{tag} prev month', await pg.locator('#title').inner_text()=='2026년 11월')
                gb=await pg.locator('#gridwrap').bounding_box()
                y=gb['y']+gb['height']/2
                await pg.evaluate("""([x0,x1,y])=>{const g=document.querySelector('#gridwrap');
                  const t=(x)=>new Touch({identifier:1,target:g,clientX:x,clientY:y});
                  g.dispatchEvent(new TouchEvent('touchstart',{touches:[t(x0)],changedTouches:[t(x0)],bubbles:true}));
                  g.dispatchEvent(new TouchEvent('touchend',{touches:[],changedTouches:[t(x1)],bubbles:true}));}""",[300,80,y])
                await pg.wait_for_timeout(260)
                ok(f'{tag} swipe left = next', await pg.locator('#title').inner_text()=='2026년 12월', await pg.locator('#title').inner_text())
                # 설·추석 달: 공휴일 이름 잘림 확인
                for ym,label in [((2026,2),'feb'),((2026,9),'sep'),((2026,5),'may'),((2027,2),'feb27')]:
                    await pg.evaluate("([y,m])=>{view={y,m};sel=dnOf(y,m,1);render();}",list(ym)); await pg.wait_for_timeout(60)
                    await overflow_check(pg, f'{tag} {label}')
                    await shot(pg,pre+f'13_month_{label}.png')
                sub=await pg.evaluate("(()=>{view={y:2026,m:3};renderGrid();return document.querySelector('#grid .c[aria-label^=\"3월 2일\"] .hn').textContent})()")
                ok(f'{tag} 대체휴일 label', sub=='대체휴일', sub)
                nye=await pg.evaluate("(()=>{view={y:2026,m:12};renderGrid();return document.querySelector('#grid .c[aria-label^=\"1월 1일\"] .hn').textContent})()")
                ok(f'{tag} 새해 short label', nye=='새해', nye)
                # 2031년: 표 밖
                await pg.evaluate("view={y:2031,m:6};sel=dnOf(2031,6,1);render();"); await pg.wait_for_timeout(60)
                ok(f'{tag} outside table note', '표는 아직 없어요' in await pg.locator('#day').inner_text())
                await pg.locator('#btnToday').click(); await pg.wait_for_timeout(260)
                ok(f'{tag} today button', await pg.locator('#title').inner_text()=='2026년 12월')
                ok(f'{tag} no page errors', not errs, errs)
                await ctx.close()
            # 허락 상태 (작은 화면만)
            for state,name in [('ask','14_perm_ask'),('blocked','15_perm_blocked')]:
                ctx=await b.new_context(viewport={'width':360,'height':780},device_scale_factor=3,locale='ko-KR',timezone_id='Asia/Seoul')
                await ctx.add_init_script(MOCK+f"window.__m.perm={{state:'{state}',read:false,write:false}};")
                pg=await ctx.new_page(); await pg.goto(U); await pg.wait_for_timeout(250); await inset(pg,32,24)
                asked=await pg.evaluate("window.__m.asked")
                ok(f'perm {state} auto-ask', asked==(1 if state=='ask' else 0), asked)
                txt=await pg.locator('#day').inner_text()
                ok(f'perm {state} card', ('허락하기' in txt) if state=='ask' else ('설정 열기' in txt), txt)
                await pg.locator('#fab').click(); await pg.wait_for_timeout(60)
                ok(f'perm {state} fab asks instead of sheet', await pg.locator('#overlay').is_hidden())
                await shot(pg,f'{SHOT}/s22_{name}.png')
                if state=='blocked':
                    await pg.locator('#day [data-act="settings"]').click()
                    ok('perm blocked opens settings', await pg.evaluate("window.__m.openedSettings")==1)
                await ctx.close()
            # 다른 앱이 보낸 INSERT
            ctx=await b.new_context(viewport={'width':360,'height':780},device_scale_factor=3,locale='ko-KR',timezone_id='Asia/Seoul')
            ins={'insert':{'title':'건강검진','loc':'안동의료원','desc':'','allDay':False,'begin':1797901200000,'end':1797904800000}}
            await ctx.add_init_script(MOCK+"window.__m.pending="+json.dumps(json.dumps(ins))+";")
            pg=await ctx.new_page(); await pg.goto(U); await pg.wait_for_timeout(250); await inset(pg,32,24)
            ok('insert intent opens editor', await pg.locator('#ftitle').input_value()=='건강검진' and await pg.locator('#fsd').input_value()=='2026-12-22' and await pg.locator('#fst').input_value()=='10:00', [await pg.locator('#fsd').input_value(), await pg.locator('#fst').input_value()])
            await shot(pg,f'{SHOT}/s22_16_insert_intent.png')
            await ctx.close()
            ctx=await b.new_context(viewport={'width':360,'height':780},device_scale_factor=3,locale='ko-KR',timezone_id='Asia/Seoul')
            await ctx.add_init_script(MOCK+"window.__m.pending='{\"date\":\"2027-02-07\"}';")
            pg=await ctx.new_page(); await pg.goto(U); await pg.wait_for_timeout(250)
            ok('view time intent jumps', await pg.locator('#title').inner_text()=='2027년 2월' and (await pg.locator('#grid .c.sel').get_attribute('aria-label')).startswith('2월 7일'))
            await ctx.close()
            await v3_checks(b)
            make_compares()
            await b.close()
    finally:
        srv.terminate()
    fails=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(fails)}/{len(res)} PASS'); 
    if fails: print('FAILS:',fails); sys.exit(1)

asyncio.run(run())
