#!/usr/bin/env python3
"""v58-test: 풍산처럼 가장 가까운 정류장이 멀 때. 카드 반경 200→500m · 멀면 「가장 가까운 정류장 ○○ · 약 N m」 · 누르면 그 정류장 도착 ·
내 키가 있어도 안동 전체(37040)·예천(37400)은 중계 먼저(실패하면 TAGO) · 설정 버전 줄 v58 (62).
중계·네이티브는 전부 목업. 바깥 호출 0건."""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18458
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
RELAY='newniverse-bus.guy0689.workers.dev'
res={}; errs=[]; ext=[]; relay=[]
ST={'stops':None,'empty':set()}
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:500]), flush=True)

def stop(i,nm,lat,lng,city='37040'): return {'id':i,'name':nm,'no':'1','city':city,'lat':lat,'lng':lng}
# 풍산 예: 2026-12-07 안동 BIS 정류장 목록의 실제 좌표 (갓뒤 495m · 오미1리 600m)
NEAR495={'ok':True,'mode':'bus','source':'tago+andong-bis','r':500,'stops':[stop('ADB354000559','갓뒤',36.591483,128.535229)],'nearest':None}
FAR={'ok':True,'mode':'bus','source':'tago+andong-bis','r':500,'stops':[],'nearest':stop('ADB354000600','괴정.풍산김치공장',36.5909,128.5394)}
FAR2={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[],'nearest':stop('ADB354000999','먼정류장',36.6010,128.5400)}
ARR={'ok':True,'mode':'bus','source':'andong-bis','city':'37040','node':'x','stopName':'x','live':True,'stale':False,'buses':[
 {'route':'급행1','routeId':'1','type':'','vehicle':'','state':'live','sec':420,'stops':5,'dir':'국립경국대','name':'','via':'','ord':0,'next':None},
 {'route':'77','routeId':'2','type':'','vehicle':'','state':'live','sec':900,'stops':9,'dir':'경북도청','name':'','via':'','ord':0,'next':None}]}
TAGO_NEAR=json.dumps({'response':{'header':{'resultCode':'00'},'body':{'items':{'item':[{'nodeid':'ADB354000407','nodenm':'안동시청앞','nodeno':'540404','citycode':37040,'gpslati':36.56745,'gpslong':128.729762}]}}}})
TAGO_ARR=json.dumps({'response':{'header':{'resultCode':'00'},'body':{'items':{'item':[{'routeno':'111','routetp':'일반버스','vehicletp':'','arrtime':0,'arrprevstationcnt':0}]}}}})

MOCK=r'''
window.__m={key:'',calls:[],loc:{lat:36.59,lng:128.53,acc:10,age:2}};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'58-test-plus',vc:62}}),
  appVer:()=>JSON.stringify({vn:'58-test-plus',vc:62,label:'버전 v58 (62) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'58-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true,
  busKeyInfo:()=>window.__m.key,
  busFetch:(id,kind,a,b)=>{window.__m.calls.push([kind,a,b]);const body=kind==='near'?__TN:kind==='arr'?__TA:'[]';setTimeout(()=>window.NV_onBusData(id,200,body),30)},
  busLocate:(id)=>setTimeout(()=>window.NV_onBusLoc(id,window.__m.loc),30)
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''.replace('__TN',json.dumps(TAGO_NEAR)).replace('__TA',json.dumps(TAGO_ARR))

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):
        return await route.continue_()
    if RELAY in u:
        relay.append(u)
        if '/bus/stops' in u: return await route.fulfill(status=200,content_type='application/json',body=json.dumps(ST['stops']))
        if '/bus/arrivals' in u:
            if any(n in u for n in ST['empty']): return await route.fulfill(status=200,content_type='application/json',body=json.dumps(dict(ARR,buses=[],live=False)))
            return await route.fulfill(status=200,content_type='application/json',body=json.dumps(ARR))
        return await route.fulfill(status=200,content_type='application/json',body=json.dumps({'ok':False,'error':'not_found'}))
    ext.append(u); return await route.abort()

async def boot(b, key=''):
    ctx=await b.new_context(viewport={'width':360,'height':780}, device_scale_factor=2, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard)
    await ctx.add_init_script(MOCK)
    pg=await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", {'nh':False,'bus':True,'ui':'classic','busPos':'top'})
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv&&!!window.__nv.bus&&!!window.__nv.bus._near", timeout=20000)
    if key: await pg.evaluate("k=>{window.__m.key=k}", key)
    await pg.wait_for_timeout(400)
    return ctx, pg

async def settle(pg, ms=1800):
    try: await pg.wait_for_function("()=>window.__nv.bus.st().st!=='off'", timeout=5000)   # 버스 알림이 시작될 때까지(시험 환경 타이밍)
    except Exception: pass
    await pg.evaluate("()=>window.__nv.bus.cycle(true)"); await pg.wait_for_timeout(ms)

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch()
            # 1) 495m 정류장: 예전(200m)에는 못 봤지만 이제 카드로 뜸
            ST['stops']=NEAR495
            ctx,pg=await boot(b); ev=pg.evaluate
            await settle(pg)
            s=await ev("window.__nv.bus.st()")
            ok('495m 정류장은 카드가 뜸(반경 500m): 갓뒤', s['st']=='near' and s['stop']=='갓뒤', {k:s[k] for k in ('st','stop','err')})
            ok('도착 버스가 나옴(급행1·77, 중계)', any(x.startswith('급행1') for x in s['arr']), s['arr'])
            ok('출처는 안동 BIS · 중계', s['dsrc']=='andong-bis' and s['src']=='relay')
            await ctx.close()

            # 2) 멀리(약 1.2km): 「가장 가까운 정류장 ○○ · 약 N m」, 누르면 도착
            ST['stops']=FAR; relay.clear()
            ctx,pg=await boot(b); ev=pg.evaluate
            await settle(pg)
            s=await ev("window.__nv.bus.st()")
            txt=await ev("document.getElementById('bus').innerText")
            ok('멀면 far 상태 · 정류장은 안 고름', s['st']=='far' and not s['stop'], {k:s[k] for k in ('st','stop')})
            ok('카드 문구: 「가장 가까운 정류장 괴정.풍산김치공장 · 약 N m」', '가장 가까운 정류장 괴정.풍산김치공장 · 약 ' in txt and re.search(r'약 \d+m',txt), txt)
            ok('카드 문구: 「눌러 보기」 · 옛 「가까운 정류장이 없어요」는 아님', '눌러 보기' in txt and '가까운 정류장이 없어요' not in txt, txt)
            os.makedirs('/workspace/nvtmp/launcher-v58-shots',exist_ok=True)
            await pg.screenshot(path='/workspace/nvtmp/launcher-v58-shots/01_far_card.png')
            await ev("document.getElementById('bus').click()"); await pg.wait_for_timeout(1800)
            await pg.screenshot(path='/workspace/nvtmp/launcher-v58-shots/02_far_picked.png')
            s=await ev("window.__nv.bus.st()"); txt=await ev("document.getElementById('bus').innerText")
            ok('누르면 그 정류장 도착을 보여 줌(급행1·77)', s['st']=='near' and s['stop']=='괴정.풍산김치공장' and any(x.startswith('급행1') for x in s['arr']), {k:s[k] for k in ('st','stop','arr')})
            ok('멀리 고른 정류장은 거리를 「약 N m」로 표시', re.search(r'약 \d+m',txt) and s['stop']=='괴정.풍산김치공장', txt)
            ok('도착 조회는 중계로(그 정류장 ID)', any('/bus/arrivals' in u and 'ADB354000600' in u for u in relay), relay[-2:])
            ok('디자인: 이모지·★ 없음', not EMOJI.search(txt), txt)
            await ctx.close()

            # 3) 키 없음이 아닌 경우 — 내 키 + 풍산: 중계 먼저(안동 전체)
            ST['stops']=FAR2; relay.clear()
            ctx,pg=await boot(b,key='K'); ev=pg.evaluate
            await settle(pg)
            calls=await ev("window.__m.calls")
            ok('내 키 + 풍산: 정류장은 중계 먼저(TAGO 안 부름)', any('/bus/stops' in u for u in relay) and not any(c[0]=='near' for c in calls), [relay,calls])
            ok('내 키 + 풍산(멀리): 문구도 같음', '가장 가까운 정류장 먼정류장' in await ev("document.getElementById('bus').innerText"))
            await ctx.close()

            # 4) 가까이(100m)는 예전처럼 바로 카드
            ST['stops']={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[stop('ADB354000670','풍산읍행정복지센터',36.5797,128.5718)],'nearest':None}
            ctx,pg=await boot(b); ev=pg.evaluate
            await ev("window.__m.loc={lat:36.5798,lng:128.5720,acc:8,age:1}")
            await settle(pg)
            s=await ev("window.__nv.bus.st()"); txt=await ev("document.getElementById('bus').innerText")
            ok('가까이(약 20m)는 바로 카드 · 「약 N m」·「눌러 보기」 표시 없음', s['st']=='near' and s['stop']=='풍산읍행정복지센터' and '눌러 보기' not in txt and not re.search(r'약 \d+m',txt), txt)
            await ctx.close()
            # 4b) 가장 가까운 두 정류장에 버스가 없으면 반경 안 다음 정류장을 봄 (풍산 예: 수박골 314·327m 뒤 절뒤 458m 모양)
            ST['stops']={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[stop('ADB370000005','수박골',36.6040,128.5360,'37400'),stop('ADB370000006','수박골',36.6041,128.5362,'37400'),stop('ADB354000667','절뒤',36.6009,128.5330)],'nearest':None}
            ST['empty']={'ADB370000005','ADB370000006'}
            ctx,pg=await boot(b); ev=pg.evaluate
            await ev("window.__m.loc={lat:36.6045,lng:128.5325,acc:8,age:1}")
            await settle(pg, 3000)
            s=await ev("window.__nv.bus.st()")
            ok('앞 두 정류장에 버스가 없으면 반경 안 다음 정류장(절뒤)을 보여 줌', s['st']=='near' and s['stop']=='절뒤' and len(s['arr'])>0, {k:s[k] for k in ('st','stop','arr')})
            ST['empty']=set()
            # 5) 설정 버전 줄
            await ev("()=>{try{window.__nv.settings.open()}catch(_){}}"); await pg.wait_for_timeout(700)
            ok('설정 아래 버전 줄: 「버전 v58 (62) · 추가판」', 'v58 (62)' in await ev("document.body.innerText"))
            await ctx.close(); await b.close()
    finally:
        srv.terminate()
    ok('페이지 오류 없음', not errs, errs[:3])
    ok('바깥 호출 0건(중계는 목업)', not ext, ext[:5])
    n=sum(1 for v in res.values() if v); print(f'\n{n}/{len(res)} 통과')
    raise SystemExit(0 if n==len(res) else 1)

asyncio.run(main())
