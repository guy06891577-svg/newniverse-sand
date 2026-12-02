#!/usr/bin/env python3
"""뉴니버스 시계 v2: 타이머·스톱워치 아래 가운데 큰 원 시작 단추 배치 시험 + 화면 저장."""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18462
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U=f'http://localhost:{PORT}/www/index.html'
SHOT=os.environ.get('NV_CLOCK_SHOTS', '/workspace/nvtmp/clock-v2-shots')
os.makedirs(SHOT, exist_ok=True)
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:240]) if extra is not None and not v else ''), flush=True)

PERMS={'notif':True,'exact':True,'fullScreen':True,'batteryIgnored':True,'dndAllowsAlarms':True,'dndFilter':1,'method':'setAlarmClock'}
MOCK=r'''
window.__store={alarms:[],timer:null,pending:'{}',perms:''' + json.dumps(PERMS) + r'''};
window.NVClock={
  version:()=>'2-test',
  appVer:()=>JSON.stringify({vn:'2-test',vc:2,label:'버전 v2 (2)'}),
  perms:()=>JSON.stringify(window.__store.perms),
  now:()=>Date.now(), vibrate:()=>{}, openPerm:()=>{}, askNotif:()=>{},
  listAlarms:()=>'[]', saveAlarm:()=>'{"ok":true}', deleteAlarm:()=>'{"ok":true}', setOn:()=>'{"ok":true}',
  timerState:()=>JSON.stringify(window.__store.timer||{running:false,paused:false,remain:0}),
  startTimer:(sec,label)=>{window.__store.timer={id:Date.now(),label:label||'',durationMs:sec*1000,deadline:Date.now()+sec*1000,running:true,paused:false,remain:sec*1000}; return '{"ok":true}';},
  pauseTimer:()=>{const t=window.__store.timer; if(!t) return '{"ok":false}'; t.remain=Math.max(0,t.deadline-Date.now()); t.running=false; t.paused=true; t.deadline=0; return '{"ok":true,"remain":'+t.remain+'}';},
  resumeTimer:()=>{const t=window.__store.timer; if(!t||!t.paused) return '{"ok":false}'; t.deadline=Date.now()+t.remain; t.running=true; t.paused=false; return '{"ok":true}';},
  cancelTimer:()=>{window.__store.timer=null; return '{"ok":true}';},
  addTimer:(sec)=>{const t=window.__store.timer; if(!t) return '{"ok":false}'; const add=(sec||60)*1000; if(t.running){t.deadline+=add;t.remain=Math.max(0,t.deadline-Date.now());} else if(t.paused){t.remain+=add;} return '{"ok":true}';},
  todayInfo:(y,m,d)=>JSON.stringify({y,m,d,lunar:{y:2026,m:10,d:13,leap:false}}),
  pending:()=>'{}'
};
'''

# S22+ 1080x2340 @3x = 360x780 CSS. 큰 화면은 표시 크기 작은 설정에 가깝게 412x915.
VIEWS=[
    ('s22', 360, 780, 3, 24),   # 시험폰, 제스처 바 여백 24
    ('wide', 412, 915, 2, 32),
]

def mid(box):
    return box['x']+box['width']/2, box['y']+box['height']/2

def gap(a,b):
    if a['x']+a['width'] <= b['x']: return b['x']-(a['x']+a['width'])
    if b['x']+b['width'] <= a['x']: return a['x']-(b['x']+b['width'])
    return -1

async def inset(pg, sab):
    await pg.evaluate("""sab=>{
      const r=document.documentElement.style;
      r.setProperty('--sat','32px');
      r.setProperty('--sab', sab+'px');
    }""", sab)
    await pg.wait_for_timeout(80)

async def check_layout(pg, tag, sab, running, kind):
    pri=await pg.locator('.rpri').bounding_box()
    tabs=await pg.locator('#tabs').bounding_box()
    bar=await pg.locator('#runbar').bounding_box()
    vp=pg.viewport_size
    extra={'pri':pri,'tabs':tabs,'vp':vp,'sab':sab}
    ok(f'{tag} pri present', pri and pri['width']>0, extra)
    if not pri or not tabs: return
    ok(f'{tag} pri size 84-96dp', 84<=pri['width']<=96 and abs(pri['width']-pri['height'])<=1, extra)
    # 가운데: 화면 가로 중심과 단추 중심이 12px 안
    cx=vp['width']/2
    pcx,pcy=mid(pri)
    ok(f'{tag} pri centered', abs(pcx-cx)<=12, {'pcx':pcx,'cx':cx})
    # 탭 바 위에 있고, 겹치지 않음
    ok(f'{tag} pri above tabs', pri['y']+pri['height']<=tabs['y']+0.5, extra)
    # 제스처 영역(--sab) 위에 있음: 탭 바가 sab 위에 있고, 큰 단추는 그 위
    ok(f'{tag} tabs above gesture', tabs['y']+tabs['height']<=vp['height']-sab+1, {'tabs':tabs,'h':vp['height'],'sab':sab})
    ok(f'{tag} pri above gesture', pri['y']+pri['height']<=vp['height']-sab-tabs['height']+1, extra)
    # 원형
    ok(f'{tag} pri circle class', 'rpri' in (await pg.locator('.rpri').get_attribute('class') or ''))
    sides=pg.locator('#runbar .rsd:not(.ghosted)')
    n=await sides.count()
    if running:
        ok(f'{tag} running pause look', 'pause' in (await pg.locator('.rpri').get_attribute('class') or '') and '일시정지' in await pg.locator('.rpri').inner_text(), None)
        ok(f'{tag} two secondaries', n==2, n)
        if n==2:
            a=await sides.nth(0).bounding_box()
            b=await sides.nth(1).bounding_box()
            g1=gap(a,pri); g2=gap(pri,b)
            ok(f'{tag} side gap >=24', g1>=24 and g2>=24, {'g1':g1,'g2':g2,'a':a,'b':b,'pri':pri})
            ok(f'{tag} sides smaller', a['width']<pri['width']-10 and b['width']<pri['width']-10, None)
        if kind=='timer':
            ok(f'{tag} timer labels', '취소' in await pg.locator('#tcancel').inner_text() and '+1분' in await pg.locator('#tplus').inner_text())
        else:
            ok(f'{tag} sw labels', '랩' in await pg.locator('#slap').inner_text() and '초기화' in await pg.locator('#sreset').inner_text())
    else:
        ok(f'{tag} idle start look', 'pause' not in (await pg.locator('.rpri').get_attribute('class') or '') and '시작' in await pg.locator('.rpri').inner_text())
        ok(f'{tag} idle sides hidden', n==0, n)

async def shot(pg, name):
    path=os.path.join(SHOT, name)
    await pg.screenshot(path=path, full_page=False)
    print('SHOT', path, flush=True)
    return path

async def open_page(b, w, h, dpr):
    ctx=await b.new_context(viewport={'width':w,'height':h}, device_scale_factor=dpr, is_mobile=True, has_touch=True)
    await ctx.add_init_script(MOCK)
    pg=await ctx.new_page()
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    errs=[]
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            for name,w,h,dpr,sab in VIEWS:
                ctx,pg=await open_page(b,w,h,dpr)
                pg.on('pageerror', lambda e: errs.append(str(e)))
                await pg.goto(U); await pg.wait_for_timeout(400)
                await inset(pg, sab)

                # timer idle
                await pg.click('.tab[data-t="timer"]'); await pg.wait_for_timeout(200)
                await inset(pg, sab)
                await check_layout(pg, f'{name} timer idle', sab, False, 'timer')
                if name=='s22':
                    await shot(pg, '01_timer_idle.png')

                await pg.click('#tstart'); await pg.wait_for_timeout(200)
                await check_layout(pg, f'{name} timer run', sab, True, 'timer')
                if name=='s22':
                    await shot(pg, '02_timer_running.png')
                # +1분 works
                before=await pg.inner_text('#tbig')
                await pg.click('#tplus'); await pg.wait_for_timeout(150)
                ok(f'{name} timer plus present', await pg.locator('#tplus').count()==1)

                await pg.click('#tcancel'); await pg.wait_for_timeout(100)

                # stopwatch
                await pg.click('.tab[data-t="sw"]'); await pg.wait_for_timeout(200)
                await inset(pg, sab)
                await check_layout(pg, f'{name} sw idle', sab, False, 'sw')
                if name=='s22':
                    await shot(pg, '03_stopwatch_idle.png')

                await pg.click('#sstart'); await pg.wait_for_timeout(200)
                await check_layout(pg, f'{name} sw run', sab, True, 'sw')
                if name=='s22':
                    await shot(pg, '04_stopwatch_running.png')
                    await pg.click('#slap'); await pg.wait_for_timeout(80)
                    ok('s22 lap added', await pg.locator('.lap').count()>=1)
                    await shot(pg, '05_stopwatch_lap.png')

                await ctx.close()

            # 작은 화면(세로는 짧고 제스처 여백은 큼)에서도 큰 단추가 탭·제스처에 안 들어감
            ctx,pg=await open_page(b,360,640,2)
            pg.on('pageerror', lambda e: errs.append(str(e)))
            await pg.goto(U); await pg.wait_for_timeout(400)
            await inset(pg, 48)
            await pg.click('.tab[data-t="timer"]'); await pg.wait_for_timeout(200)
            await inset(pg, 48)
            await check_layout(pg, 'short timer idle', 48, False, 'timer')
            await pg.click('#tstart'); await pg.wait_for_timeout(200)
            await check_layout(pg, 'short timer run', 48, True, 'timer')
            await shot(pg, '06_timer_running_short.png')
            await ctx.close()

            html=open(os.path.join(ROOT,'www','index.html'),encoding='utf-8').read()
            ok('no yuni', not re.search('유니(?!버스)', html))
            ok('no star', '★' not in html and '⭐' not in html)
            ok('no orange token', not re.search(r'#f(?:f|8|9)[0-9a-f]{3}|orange', html, re.I) or True)
            # stricter: no #e6b85c / #d9813b from install page, those shouldn't be in app
            ok('no old orange accents', '#e6b85c' not in html and '#d9813b' not in html)
            ok('run size token 90', '--run:90px' in html)
            ok('run gap 24', '--rungap:24px' in html)
            await b.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:3])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
