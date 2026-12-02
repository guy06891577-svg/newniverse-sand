#!/usr/bin/env python3
"""v55-test: 운전 화면에서 버스 카드가 「운전 중」 제목과 겹치지 않음.
사구·궤도 테마의 주황을 하늘색→보라로 바꿈. 바깥 버스 서버는 부르지 않음."""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18455
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
SHOT=os.environ.get('NV_V55_SHOTS', '/workspace/nvtmp/launcher-v55-shots')
os.makedirs(SHOT, exist_ok=True)
res={}; errs=[]; ext=[]

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:320]), flush=True)

MOCK=r'''
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'55-test-plus',vc:59}}),
  appVer:()=>JSON.stringify({vn:'55-test-plus',vc:59,label:'버전 v55 (59) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'55-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5,
  battery:()=>'{"level":80}', busPerm:()=>'none', busNet:()=>'on', pwrAvail:()=>false,
  isDefaultHome:()=>true, ttsSpeak:()=>'ok', ttsStop:()=>{}, ttsState:()=>'ready',
  driveState:()=>'{"phone":false,"sms":true,"notif":true,"notifLive":true}',
  driveMsgs:()=>'[]', driveMode:()=>'wait', driveSet:()=>{}
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''

def hex_to_rgb(h):
    h=h.lower()
    if len(h) in (3,4): h=''.join(c*2 for c in h[:3])
    if len(h)>=6: return int(h[0:2],16),int(h[2:4],16),int(h[4:6],16)
    return None

def is_orange(r,g,b):
    if r is None: return False
    if r<160 or b>=g or g<70 or r-b<40 or g>r+10: return False
    return (r>=180 and 80<=g<=230 and b<=180 and (r-b)>=50 and (g-b)>=20)

HEX_RE=re.compile(r'#([0-9a-fA-F]{3,8})\b')
RGB_RE=re.compile(r'rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)')

def overlap(a,b,pad=0.5):
    if not a or not b: return False
    return not (a['bottom']<=b['top']+pad or a['top']>=b['bottom']-pad or a['right']<=b['left']+pad or a['left']>=b['right']-pad)

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):
        return await route.continue_()
    ext.append(u)
    return await route.abort()

async def boot(b, w, h, dpr, sab, sj=None):
    ctx=await b.new_context(viewport={'width':w,'height':h}, device_scale_factor=dpr, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard)
    await ctx.add_init_script(MOCK)
    pg=await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    sj=sj or {'nh':True,'bus':True,'busDemo':True,'driveOk':1,'ui':'classic'}
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", sj)
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv", timeout=20000)
    await pg.evaluate("()=>{window.__nhNow=new Date('2026-12-02T08:15:00+09:00'); if(window.NH) NH.busUntil=Date.now()+10*60e3;}")
    await pg.wait_for_timeout(600)
    await inset(pg, sab)
    return ctx, pg

async def inset(pg, sab, sat=32):
    await pg.evaluate("""([sat,sab])=>{
      const st=document.getElementById('nv-v55-inset')||Object.assign(document.createElement('style'),{id:'nv-v55-inset'});
      st.textContent=':root{--nv-sat:'+sat+'px;--nv-sab:'+sab+'px}#nhDrive{padding-top:calc(28px + '+sat+'px)!important;padding-bottom:calc(24px + '+sab+'px)!important}';
      document.documentElement.appendChild(st);
      const safe=document.getElementById('safe'); if(safe) safe.style.paddingBottom=sab+'px';
    }""", [sat, sab])
    await pg.wait_for_timeout(40)

async def show_bus(pg, expand=False):
    await pg.evaluate("""exp=>{
      const list=[
        {routeno:'111',arrtime:180,dir:'옥동',routetp:'',arrprevstationcnt:3},
        {routeno:'113',arrtime:420,dir:'터미널',routetp:''},
        {routeno:'급행3',arrtime:90,dir:'도산',routetp:'급행'}
      ];
      const stop={nodenm:'안동시청앞',d:42,nodeid:'ADB354000407'};
      window.__nhNow=new Date('2026-12-02T08:15:00+09:00');
      if(window.NH) NH.busUntil=Date.now()+10*60e3;
      window.__nv.bus.inject(list, stop);
      window.__nv.bus._set({mode:'demo', kind:'stop', expand:!!exp, old:false, paused:false, shown:false});
      if(typeof busShow==='function') busShow();
      const el=document.getElementById('bus');
      if(el){ el.style.display='block'; el.classList.add('on'); el.classList.remove('out'); }
      if(typeof busRender==='function') busRender();
      if(typeof busPlace==='function') busPlace();
    }""", expand)
    await pg.wait_for_function("""()=>{const el=document.getElementById('bus'); if(!el) return false; const r=el.getBoundingClientRect(); return getComputedStyle(el).display!=='none' && r.height>20;}""", timeout=5000)
    await pg.wait_for_timeout(80)

async def start_drive(pg):
    await pg.evaluate("()=>window.__nv.nh.drive.start()")
    await pg.wait_for_timeout(400)
    await show_bus(pg)

async def boxes(pg):
    return await pg.evaluate("""()=>{
      const q=s=>{const e=document.querySelector(s); if(!e||e.offsetParent===null&&s!=='#bus') return null; const r=e.getBoundingClientRect(); if(!r.width||!r.height) return null; return {x:r.x,y:r.y,width:r.width,height:r.height,top:r.top,bottom:r.bottom,left:r.left,right:r.right};};
      const bus=document.getElementById('bus');
      const busOn=!!(bus && getComputedStyle(bus).display!=='none' && bus.getBoundingClientRect().height>0);
      return {
        bus: busOn?bus.getBoundingClientRect().toJSON():null,
        title: q('#nhDrive .drv-hd b'),
        line: q('#nhDrive .drv-line'),
        hd: q('#nhDrive .drv-hd'),
        grid: q('#nhDrive .drv-grid'),
        foot: q('#nhDrive .drv-foot'),
        off: q('#nhDrive .drv-off'),
        mic: q('#nhDrive .drv-mic'),
        drvOn: !!(document.getElementById('nhDrive')&&document.getElementById('nhDrive').classList.contains('on')),
        titleText: (document.querySelector('#nhDrive .drv-hd b')||{}).textContent||'',
        top: bus&&bus.style.top, maxH: bus&&bus.style.maxHeight,
        vp: {w: document.getElementById('phone').clientWidth, h: document.getElementById('phone').clientHeight}
      };
    }""")

async def check_layout(pg, tag, sab):
    g=await boxes(pg)
    ok(f'{tag} drive on', g['drvOn'] and '운전 중' in g['titleText'], g)
    ok(f'{tag} bus shown', bool(g['bus']), g)
    ok(f'{tag} title shown', bool(g['title']), g)
    if g['bus'] and g['title']:
        ok(f'{tag} no overlap title', not overlap(g['bus'], g['title']), g)
        ok(f'{tag} bus below title', g['bus']['top']>=g['title']['bottom']-0.5, g)
    if g['bus'] and g['hd']:
        ok(f'{tag} no overlap header', not overlap(g['bus'], g['hd']), g)
        ok(f'{tag} gap after header >=8', g['bus']['top']-g['hd']['bottom']>=8, g)
    if g['bus'] and g['line']:
        ok(f'{tag} no overlap line', not overlap(g['bus'], g['line']), g)
        ok(f'{tag} bus below line', g['bus']['top']>=g['line']['bottom']-0.5, g)
    if g['bus'] and g.get('grid'):
        ok(f'{tag} no overlap grid', not overlap(g['bus'], g['grid']), g)
    if g['bus'] and g['foot']:
        ok(f'{tag} no overlap footer', not overlap(g['bus'], g['foot']), g)
        ok(f'{tag} bus above footer', g['bus']['bottom']<=g['foot']['top']+0.5, g)
    if g['foot']:
        ok(f'{tag} footer above gesture', g['foot']['bottom']<=g['vp']['h']-sab+2, g)
    if g['title']:
        ok(f'{tag} title readable', g['title']['height']>=20 and g['title']['width']>=80, g)

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    try:
        async with async_playwright() as p:
            browser=await p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--headless=new','--no-sandbox','--disable-gpu'])

            # S22+ 1080x2340 @3x = 360x780
            views=[('s22',360,780,3,24),('wide',412,915,2,32),('short',360,640,2,48)]
            for name,w,h,dpr,sab in views:
                ctx,pg=await boot(browser,w,h,dpr,sab)
                await start_drive(pg)
                await inset(pg,sab)
                await pg.evaluate("()=>{if(typeof busPlace==='function')busPlace()}")
                await pg.wait_for_timeout(120)
                await check_layout(pg, f'{name} compact', sab)
                if name=='s22':
                    await pg.screenshot(path=os.path.join(SHOT,'01_drive_bus_after.png'))
                    print('SHOT', os.path.join(SHOT,'01_drive_bus_after.png'), flush=True)
                # expanded card (taller) still no overlap
                await show_bus(pg, True)
                await inset(pg,sab)
                await pg.evaluate("()=>{if(typeof busPlace==='function')busPlace()}")
                await pg.wait_for_timeout(120)
                await check_layout(pg, f'{name} expand', sab)
                if name=='s22':
                    await pg.screenshot(path=os.path.join(SHOT,'02_drive_bus_expanded.png'))
                await pg.evaluate("()=>window.__nv.nh.drive.off()")
                await pg.wait_for_timeout(200)
                await ctx.close()

            # leave drive: bus may sit on home again; no need to overlap-check title
            # theme orange: dune / orbit scopes only
            html=open(os.path.join(ROOT,'index.html'),encoding='utf-8').read()
            lines=html.splitlines()
            hits=[]
            def note(kind,i,col,src):
                hits.append(f'{src} L{i} {col}')
            # CSS rules that mention data-ui=dune / orbit
            for i,l in enumerate(lines,1):
                if 'data-ui=dune' in l or 'data-ui=orbit' in l:
                    for m in HEX_RE.finditer(l):
                        rgb=hex_to_rgb(m.group(1))
                        if rgb and is_orange(*rgb): note('hex',i,m.group(0),'css')
                    for m in RGB_RE.finditer(l):
                        r,g,b=map(int,m.groups())
                        if is_orange(r,g,b): note('rgb',i,m.group(0),'css')
            # UIM.dune / UIM.orbit function bodies only (stop at next UIM. or BOJ palette)
            for name,stop in (('UIM.orbit=','UIM.dune='),('UIM.dune=','const BOJ=')):
                s=html.find(name)
                e=html.find(stop, s+5) if s>=0 else -1
                if s<0 or e<0: continue
                chunk=html[s:e]
                base=html[:s].count('\n')+1
                for j,l in enumerate(chunk.splitlines(), base):
                    for m in HEX_RE.finditer(l):
                        rgb=hex_to_rgb(m.group(1))
                        if rgb and is_orange(*rgb): note('hex',j,m.group(0),name)
                    for m in RGB_RE.finditer(l):
                        r,g,b=map(int,m.groups())
                        if is_orange(r,g,b): note('rgb',j,m.group(0),name)
            ok('no orange in dune/orbit themes', not hits, hits)
            # banned examples gone
            for tok in ('#e6a04a','#c9783a','#f3c27a','#ffe3a1','#ffd27a'):
                ok('gone '+tok, tok.lower() not in html.lower())

            # theme still distinct: dune keeps pebble/sand wording & shape, orbit keeps radial/star
            ok('dune character kept', '사구' in html and '0 0 50% 50%/0 0 28px 28px' in html)
            ok('orbit character kept', '궤도' in html and 'radial-gradient(circle at 35% 30%' in html)
            ok('sky-violet accents present', '#9ae8ff' in html and '#8f6bff' in html and '#6fd3ff' in html)

            # settings still shows a version line function (v53 kept)
            ok('ver helper kept', 'function verName' in html or 'verLabel' in html or '버전 v' in html)

            # clock intent helpers still present (v54)
            ok('clock intents kept', 'SET_ALARM' in html or 'setAlarm' in html)

            await browser.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:4])
    ok('no real bus-server calls', not any('data.go.kr' in u or 'bis.' in u or 'tago' in u.lower() or 'workers.dev' in u for u in ext), ext[:5])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
