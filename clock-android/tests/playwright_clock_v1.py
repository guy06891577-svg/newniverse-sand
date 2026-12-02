#!/usr/bin/env python3
"""뉴니버스 시계 화면 시험 (알람·시계·타이머·스톱워치). 실행: python3 playwright_clock_v1.py"""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18461
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U=f'http://localhost:{PORT}/www/index.html'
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
  now:()=>Date.now(),
  vibrate:()=>{},
  openPerm:()=>{},
  askNotif:()=>{},
  listAlarms:()=>JSON.stringify((window.__store.alarms||[]).map(a=>{
    const n=new Date(); n.setHours(a.hour,a.minute,0,0);
    if(n.getTime()<=Date.now()) n.setDate(n.getDate()+1);
    return Object.assign({},a,{next:a.on?n.getTime():0});
  })),
  saveAlarm:(j)=>{const a=JSON.parse(j); if(!a.id) a.id=Date.now(); a.on=true; const i=window.__store.alarms.findIndex(x=>x.id===a.id); if(i>=0) window.__store.alarms[i]=a; else window.__store.alarms.push(a); return JSON.stringify({ok:true,id:a.id,next:Date.now()+3600000,method:'setAlarmClock',exact:true});},
  deleteAlarm:(id)=>{window.__store.alarms=window.__store.alarms.filter(a=>a.id!==id); return '{"ok":true}';},
  setOn:(id,on)=>{const a=window.__store.alarms.find(x=>x.id===id); if(!a) return '{"ok":false}'; a.on=on; return '{"ok":true,"next":'+(on?Date.now()+3600000:0)+'}';},
  timerState:()=>JSON.stringify(window.__store.timer||{running:false,paused:false,remain:0}),
  startTimer:(sec,label)=>{window.__store.timer={id:Date.now(),label:label||'',durationMs:sec*1000,deadline:Date.now()+sec*1000,running:true,paused:false,remain:sec*1000}; return '{"ok":true}';},
  pauseTimer:()=>{const t=window.__store.timer; if(!t) return '{"ok":false}'; t.remain=Math.max(0,t.deadline-Date.now()); t.running=false; t.paused=true; t.deadline=0; return '{"ok":true,"remain":'+t.remain+'}';},
  resumeTimer:()=>{const t=window.__store.timer; if(!t||!t.paused) return '{"ok":false}'; t.deadline=Date.now()+t.remain; t.running=true; t.paused=false; return '{"ok":true}';},
  cancelTimer:()=>{window.__store.timer=null; return '{"ok":true}';},
  addTimer:(sec)=>{const t=window.__store.timer; if(!t) return '{"ok":false}'; const add=(sec||60)*1000; if(t.running){t.deadline+=add;t.remain=Math.max(0,t.deadline-Date.now());} else if(t.paused){t.remain+=add;} t.durationMs=(t.durationMs||0)+add; return JSON.stringify({ok:true,remain:t.remain});},
  todayInfo:(y,m,d)=>JSON.stringify({y,m,d,lunar:{y:2026,m:10,d:13,leap:false}}),
  pending:()=>window.__store.pending||'{}'
};
'''

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    errs=[]
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            ctx=await b.new_context(viewport={'width':390,'height':844}, is_mobile=True, has_touch=True)
            await ctx.add_init_script(MOCK)
            pg=await ctx.new_page()
            pg.on('pageerror', lambda e: errs.append(str(e)))
            await pg.goto(U); await pg.wait_for_timeout(500)

            ok('alarm tab default', await pg.locator('#title').inner_text()=='알람')
            ok('empty state', '아직 알람이 없어요' in await pg.inner_text('#p-alarm'))
            ok('add button', await pg.locator('#addAlarm').count()==1)

            await pg.click('#addAlarm'); await pg.wait_for_timeout(200)
            ok('editor opens', await pg.is_visible('#overlay') and '새 알람' in await pg.inner_text('#sheet'))
            await pg.click('[data-h="1"]')
            await pg.fill('#elabel', '기상')
            await pg.click('#ehol')
            await pg.click('#esave'); await pg.wait_for_timeout(250)
            txt=await pg.inner_text('#p-alarm')
            ok('saved row', '기상' in txt and await pg.locator('.arow').count()==1, txt[:200])
            ok('holiday skip note in list', '공휴일에는 안 울림' in txt)

            await pg.click('[data-tog]')
            await pg.wait_for_timeout(150)
            ok('toggle off class', 'off' in (await pg.locator('.arow').get_attribute('class') or ''))

            await pg.click('.tab[data-t="clock"]'); await pg.wait_for_timeout(300)
            ok('clock title', await pg.locator('#title').inner_text()=='시계')
            tm=await pg.inner_text('#bigtime')
            ok('big time shown', bool(re.match(r'\d{2}:\d{2}', tm)), tm)
            body=await pg.inner_text('#p-clock')
            ok('lunar line', '음력' in body, body[:200])
            ok('holiday or not line', '공휴일' in body, body[:200])

            await pg.click('.tab[data-t="timer"]'); await pg.wait_for_timeout(200)
            ok('timer presets', await pg.locator('.presets button').count()>=6)
            await pg.click('.presets button[data-p="60"]')
            await pg.click('#tstart'); await pg.wait_for_timeout(200)
            ok('timer running', await pg.locator('#tpause').count()==1 and '일시정지' in await pg.locator('#tpause').inner_text())
            await pg.click('#tcancel'); await pg.wait_for_timeout(150)
            ok('timer canceled', await pg.locator('#tstart').count()==1 and '시작' in await pg.locator('#tstart').inner_text())

            await pg.click('.tab[data-t="sw"]'); await pg.wait_for_timeout(150)
            await pg.click('#sstart'); await pg.wait_for_timeout(120)
            ok('stopwatch running', await pg.locator('#sstop').count()==1)
            await pg.click('#slap'); await pg.wait_for_timeout(80)
            ok('lap added', await pg.locator('.lap').count()>=1)
            await pg.click('#sstop'); await pg.wait_for_timeout(80)
            await pg.click('#sreset'); await pg.wait_for_timeout(80)
            ok('stopwatch reset', '00:00' in await pg.inner_text('#sbig'))

            await pg.click('#btnSet'); await pg.wait_for_timeout(200)
            ok('settings opens', '설정' in await pg.inner_text('#sheet'))
            vt=await pg.inner_text('#foot')
            ok('version line', vt.strip()=='버전 v2 (2)', vt)
            ok('visible at bottom', await pg.is_visible('#foot'))
            st=await pg.inner_text('#sheet')
            ok('no lunar anniversary in clock settings', '메모 앱' in st)
            ok('bus alarm deferred note', '111번' in st)

            html=open(os.path.join(ROOT,'www','index.html'),encoding='utf-8').read()
            ok('no yuni', not re.search('유니(?!버스)', html))
            ok('says newniverse', '뉴니버스 시계' in html)
            ok('no star char', '★' not in html and '⭐' not in html)
            ok('no emoji in markup', not re.search(r'[\U0001F300-\U0001FAFF]', html.split('<script src')[0] if '<script src' in html else html.split('<script>')[0]))

            await pg.click('#sclose'); await pg.wait_for_timeout(100)
            await pg.evaluate("window.__store.pending=JSON.stringify({tab:'alarm',editHour:6,editMinute:30,editLabel:'기상'})")
            await pg.evaluate("window.NV_pending()")
            await pg.wait_for_timeout(200)
            ok('pending edit hour', await pg.is_visible('#overlay') and await pg.inner_text('#eh')=='06')
            ok('pending edit minute', await pg.inner_text('#em')=='30')

            await b.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:3])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
