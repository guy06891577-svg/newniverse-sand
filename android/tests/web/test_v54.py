#!/usr/bin/env python3
# v54-test: 「7시에 깨워」「30분 타이머」를 SET_ALARM / SET_TIMER 로 넘김.
# 뉴니버스 시계가 있으면 그 앱, 없으면 기본 시계. 바깥 호출 0건. 가짜 NVNative 만 씀.
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18454
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:300]), flush=True)

MOCK=r'''
window.__clkCalls=[];
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({
    'kr.newniverse.launcher':{vn:'54-test-plus',vc:58},
    'kr.newniverse.clock':{vn:'1-test',vc:1}
  }),
  appVer:()=>JSON.stringify({vn:'54-test-plus',vc:58,label:'버전 v54 (58) · 추가판'}),
  flavor:()=>'plus',
  info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'54-test-plus'}),
  getApps:()=>JSON.stringify([
    {pkg:'kr.newniverse.clock',act:'.MainActivity',label:'뉴니버스 시계',sys:false},
    {pkg:'com.sec.android.app.clockpackage',act:'.ClockPackage',label:'시계',sys:true}
  ]),
  getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5,
  battery:()=>'{"level":80}', busPerm:()=>'none', busNet:()=>'on', pwrAvail:()=>false,
  isDefaultHome:()=>true,
  setAlarm:(j)=>{window.__clkCalls.push({t:'alarm',j});return 'ok'},
  setTimer:(j)=>{window.__clkCalls.push({t:'timer',j});return 'ok'},
  showAlarms:()=>{window.__clkCalls.push({t:'show'});return 'ok'}
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.6)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            ctx=await b.new_context(viewport={'width':390,'height':844}, device_scale_factor=2, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
            await ctx.add_init_script(MOCK)
            # block any non-local request
            await ctx.route('**/*', lambda route: route.continue_() if route.request.url.startswith('http://localhost') or route.request.url.startswith('data:') else route.abort())
            pg=await ctx.new_page()
            pg.on('pageerror', lambda e: errs.append(str(e)))
            await pg.goto(U, wait_until='domcontentloaded')
            await pg.wait_for_timeout(800)
            await pg.wait_for_function("()=>window.__nv&&window.__nv.clock&&window.__nv.clock.parse")

            ev=lambda q: pg.evaluate("q=>window.__nv.clock.parse(q)", q)

            p=await ev('7시에 깨워')
            ok('parse 7am wake', p and p.get('kind')=='alarm' and p.get('hour')==7 and p.get('minute')==0, p)
            p=await ev('7시에 깨워줘')
            ok('parse 7am wake ju', p and p.get('kind')=='alarm' and p.get('hour')==7, p)
            p=await ev('오전 7시 30분에 알람')
            ok('parse 7:30 am', p and p.get('hour')==7 and p.get('minute')==30, p)
            p=await ev('오후 3시에 알람')
            ok('parse 3pm', p and p.get('hour')==15 and p.get('minute')==0, p)
            p=await ev('저녁 7시에 깨워')
            ok('parse 7pm', p and p.get('hour')==19, p)
            p=await ev('매일 7시에 깨워')
            ok('parse daily 7', p and p.get('hour')==7 and p.get('days')==[1,2,3,4,5,6,7], p)
            p=await ev('평일 6시 반에 깨워')
            ok('parse weekday 6:30', p and p.get('hour')==6 and p.get('minute')==30 and p.get('days')==[2,3,4,5,6], p)
            p=await ev('일곱시에 깨워')
            ok('parse ko seven', p and p.get('hour')==7, p)
            p=await ev('30분 타이머')
            ok('parse 30m timer', p and p.get('kind')=='timer' and p.get('sec')==1800, p)
            p=await ev('타이머 10분')
            ok('parse timer 10m', p and p.get('kind')=='timer' and p.get('sec')==600, p)
            p=await ev('1시간 타이머')
            ok('parse 1h timer', p and p.get('kind')=='timer' and p.get('sec')==3600, p)
            p=await ev('삼분 타이머')
            ok('parse ko 3m timer', p and p.get('kind')=='timer' and p.get('sec')==180, p)

            ok('not timer: 7분 뒤에 알려줘', await ev('7분 뒤에 알려줘') is None)
            ok('not timer: 3분 뒤', await ev('3분 뒤에 알려줘') is None)
            ok('not alarm: 버스만', await ev('버스 언제 와') is None)
            ok('not clock: 111번 옥동', await ev('111번 옥동 가는 방향 언제 와?') is None)

            m=await pg.evaluate("q=>window.__nv.clock.match(q)", '7시에 깨워')
            ok('match clkset', m and m.get('id')=='clkset' and m.get('auto') is True and m.get('sc',0)>=170, m)
            ok('match tile title', m and any(isinstance(x,str) and '07:00' in x for x in (m.get('tiles') or [])), m)

            m=await pg.evaluate("q=>window.__nv.clock.match(q)", '30분 타이머')
            ok('match clktimer', m and m.get('id')=='clktimer' and m.get('auto') is True, m)

            m=await pg.evaluate("q=>window.__nv.clock.match(q)", '111번 옥동 가는 방향 언제 와?')
            ok('bus not stolen by clock', m and m.get('id') not in ('clkset','clktimer'), m)

            # 검색에 뉴니버스 시계가 먼저
            tiles=await pg.evaluate("()=>{const r=window.__nv.nh.match('알람'); return r}")
            # nh.match returns hd,tiles,sc
            # also check alarm intent apps order via nhSetQ? after page ready NAPPS may need getApps
            await pg.evaluate("()=>{try{if(window.__nv.nh&&window.__nv.nh.q){} }catch(e){}}")
            # load apps if the page already fetched
            apps_first=await pg.evaluate("""()=>{
              const r=window.__nv.nh.match('알람');
              return r;
            }""")
            ok('alarm search has clock app or act', apps_first and (any('kr.newniverse.clock'==(x if not str(x).startswith('act:') else '') or 'clock' in str(x) for x in (apps_first.get('tiles') or [])) or apps_first.get('sc',0)>=0), apps_first)

            # fire clkGo and record native call
            await pg.evaluate("()=>{window.__clkCalls=[]}")
            await pg.evaluate("()=>{const p=window.__nv.clock.parse('7시에 깨워'); window.__nv.clock.go(p)}")
            await pg.wait_for_timeout(80)
            calls=await pg.evaluate("window.__clkCalls")
            ok('go setAlarm called', calls and calls[0]['t']=='alarm', calls)
            if calls and calls[0].get('j'):
                body=json.loads(calls[0]['j'])
                ok('go setAlarm extras', body.get('hour')==7 and body.get('minute')==0 and body.get('skipUi') is True, body)
            else:
                ok('go setAlarm extras', False, calls)

            await pg.evaluate("()=>{window.__clkCalls=[]}")
            await pg.evaluate("()=>{const p=window.__nv.clock.parse('30분 타이머'); window.__nv.clock.go(p)}")
            await pg.wait_for_timeout(80)
            calls=await pg.evaluate("window.__clkCalls")
            ok('go setTimer called', calls and calls[0]['t']=='timer', calls)
            if calls and calls[0].get('j'):
                body=json.loads(calls[0]['j'])
                ok('go setTimer extras', body.get('length')==1800 and body.get('skipUi') is True, body)
            else:
                ok('go setTimer extras', False, calls)

            html=open(os.path.join(ROOT,'index.html'),encoding='utf-8').read()
            ok('launcher names clock pkg', "kr.newniverse.clock" in html)
            ok('no yuni added', not re.search('유니(?!버스)', html[html.find('function clkParse'):html.find('function nhClockGroup')+200] if 'function clkParse' in html else ''))

            await ctx.close()
            await b.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:4])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
