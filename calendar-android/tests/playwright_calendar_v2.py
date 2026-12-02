#!/usr/bin/env python3
"""뉴니버스 달력 v2: 가짜 다리(NVCal)로 웹 화면을 열어 겹침·잘림을 재고 화면을 저장해요."""
import asyncio, io, json, os, sys
from pathlib import Path
from PIL import Image
from playwright.async_api import async_playwright

PORT=18471
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U=f'http://localhost:{PORT}/www/index.html'
SHOT=os.environ.get('NV_CAL_SHOTS', '/workspace/nvtmp/calendar-v2-shots')
os.makedirs(SHOT, exist_ok=True)
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:300]) if extra is not None and not v else ''), flush=True)

MOCK=r'''
(function(){
const H=36e5, D=864e5;
function L(y,m,d,h,mi){return new Date(y,m-1,d,h||0,mi||0).getTime()}
function U(y,m,d){return Date.UTC(y,m-1,d)}
const CALS=[
  {id:3,name:'뉴니버스',account:'뉴니버스',nv:true,writable:true,visible:true,kind:'뉴니버스'},
  {id:1,name:'내 캘린더',account:'My calendar',nv:false,writable:true,visible:true,kind:'삼성'},
  {id:7,name:'대한민국의 휴일',account:'jihwan@gmail.com',nv:false,writable:false,visible:true,kind:'구글'}];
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
  appVer:()=>JSON.stringify({vn:'2-test',vc:2,label:'버전 v2 (2)'}),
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
      add('date-out', document.querySelector('#grid .c.out .n'));
      add('lunar-out', document.querySelector('#grid .c.out .lu'));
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
      add('bar-plus', document.querySelector('#grid .c.today .bars b'));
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
        c.querySelectorAll('.n,.lu,.hn,.bars').forEach(x=>{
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
                out_op=await pg.locator('#grid .c.out').first.evaluate("e=>getComputedStyle(e).opacity")
                ok(f'{tag} out-month not overall-faded', float(out_op)>=0.95, out_op)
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
                bars=await pg.locator('#grid .c.today .bars i').count()
                more=await pg.locator('#grid .c.today .bars b').inner_text()
                ok(f'{tag} today has 2 bars + remainder', bars==2 and more=='+3', (bars,more))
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
                ok(f'{tag} multi-day bar on 26', await pg.locator('#grid .c[aria-label^="12월 26일"] .bars i').count()==1)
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
                await pg.locator('#btnSet').click(); await pg.wait_for_timeout(120)
                await sheet_check(pg, tag+' settings')
                await shot(pg,pre+'11_settings.png')
                await pg.evaluate("document.querySelector('#sheet').scrollTop=1e6"); await pg.wait_for_timeout(60)
                foot=await pg.locator('#foot').inner_text()
                ok(f'{tag} version line', foot=='버전 v2 (2)', foot)
                fb=await pg.locator('#foot').bounding_box()
                ok(f'{tag} version visible', fb['y']+fb['height']<=h-sab, fb)
                await shot(pg,pre+'12_settings_bottom.png')
                # 달력 숨기기
                await pg.evaluate("document.querySelector('#sheet').scrollTop=0")
                await pg.locator('[data-cal="1"]').click(); await pg.wait_for_timeout(60)
                await pg.locator('#sclose').click(); await pg.wait_for_timeout(60)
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
                    await pg.evaluate("([y,m])=>{view={y,m};sel=dnOf(y,m,1);renderGrid();renderDay();}",list(ym)); await pg.wait_for_timeout(60)
                    await overflow_check(pg, f'{tag} {label}')
                    await shot(pg,pre+f'13_month_{label}.png')
                sub=await pg.evaluate("(()=>{view={y:2026,m:3};renderGrid();return document.querySelector('#grid .c[aria-label^=\"3월 2일\"] .hn').textContent})()")
                ok(f'{tag} 대체휴일 label', sub=='대체휴일', sub)
                nye=await pg.evaluate("(()=>{view={y:2026,m:12};renderGrid();return document.querySelector('#grid .c[aria-label^=\"1월 1일\"] .hn').textContent})()")
                ok(f'{tag} 새해 short label', nye=='새해', nye)
                # 2031년: 표 밖
                await pg.evaluate("view={y:2031,m:6};sel=dnOf(2031,6,1);renderGrid();renderDay();"); await pg.wait_for_timeout(60)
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
            await b.close()
    finally:
        srv.terminate()
    fails=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(fails)}/{len(res)} PASS'); 
    if fails: print('FAILS:',fails); sys.exit(1)

asyncio.run(run())
