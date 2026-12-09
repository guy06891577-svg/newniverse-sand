#!/usr/bin/env python3
"""v57-test: 도청신도시·예천 버스. 중계 서버(2026-12-07 배포)가 예천 정류장(ADB370…, TAGO 도시코드 37400)을 주고,
도착은 안동 BIS에서 받음. 런처는
 - 내 키가 없으면(중계): 그대로 중계로 정류장·도착
 - 내 키가 있어도 도청신도시·예천 좌표면 정류장은 중계 먼저(안 되면 TAGO), 예천(37400·ADB370) 정류장 도착도 중계 먼저(안 되면 TAGO)
 - 안동 시내는 내 키면 예전처럼 TAGO(바뀌지 않음)
 - 말로 묻는 버스: 예천 정류장도 네이티브 안동 BIS(bis)로 바로 조회
중계·네이티브는 전부 목업(모양은 2026-12-07 실제 중계 응답에서 따옴). 바깥 호출 0건."""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18457
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
RELAY='newniverse-bus.guy0689.workers.dev'
res={}; errs=[]; ext=[]; relay=[]
MODE={'stops':'ok','arr':'ok'}

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)

# 2026-12-07 12:08 KST 실제 중계 응답(/v1/bus/stops?lat=36.5773&lng=128.4886&r=300) 앞부분
YC_STOPS={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[
 {'id':'ADB370000025','name':'우방아이유쉘2차','no':'700025','city':'37400','lat':36.577301,'lng':128.488645,'d':4},
 {'id':'ADB370000023','name':'우방아이유쉘센트럴','no':'700023','city':'37400','lat':36.5775,'lng':128.4888,'d':17},
 {'id':'ADB370002050','name':'우방아이유쉘5차','no':'702050','city':'37040','lat':36.576818,'lng':128.490904,'d':213}],'nearest':None}
AD_STOPS={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[
 {'id':'ADB354000407','name':'안동시청앞','no':'540404','city':'37040','lat':36.56745,'lng':128.729762,'d':110}],'nearest':None}
# 2026-12-07 12:09 KST 실제 중계 응답(/v1/bus/arrivals?city=37400&node=ADB370000025)
YC_ARR={'ok':True,'mode':'bus','source':'andong-bis','city':'37400','node':'ADB370000025','stopName':'우방아이유쉘2차','live':True,'stale':False,'buses':[
 {'route':'급행1','routeId':'354300146','type':'','vehicle':'','state':'live','sec':240,'stops':4,'dir':'국립경국대','name':'급행1(도청-국립경국대)','via':'','ord':0,'next':None},
 {'route':'212','routeId':'354300022','type':'','vehicle':'','state':'live','sec':300,'stops':4,'dir':'국립경국대','name':'212(도청-국립경국대)','via':'','ord':0,'next':None},
 {'route':'쌍호','routeId':'370300088','type':'','vehicle':'','state':'live','sec':1920,'stops':23,'dir':'아이파크아파트','name':'호명,오천','via':'','ord':0,'next':None}]}
TAGO_NEAR=json.dumps({'response':{'header':{'resultCode':'00'},'body':{'items':{'item':[{'nodeid':'ADB354000407','nodenm':'안동시청앞','nodeno':'540404','citycode':37040,'gpslati':36.56745,'gpslong':128.729762}]}}}})
TAGO_ARR=json.dumps({'response':{'header':{'resultCode':'00'},'body':{'items':{'item':[{'routeno':'111','routetp':'일반버스','vehicletp':'','arrtime':0,'arrprevstationcnt':0}]}}}})
BIS_RAW=json.dumps([{'routeId':370300088,'routeNum':'쌍호','routeNm':'호명,오천','via':'예천시내버스터미널 -> 아이파크아파트','stationOrd':37,'predictTm':45.0,'remainStation':35,'govCd':'370'}])

MOCK=r'''
window.__m={key:'',calls:[]};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'57-test-plus',vc:61}}),
  appVer:()=>JSON.stringify({vn:'57-test-plus',vc:61,label:'버전 v57 (61) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'57-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true,
  busKeyInfo:()=>window.__m.key,
  busFetch:(id,kind,a,b)=>{window.__m.calls.push([kind,a,b]);const body=kind==='near'?__TN:kind==='arr'?__TA:kind==='bis'?__BR:'[]';setTimeout(()=>window.NV_onBusData(id,200,body),30)},
  busLocate:(id)=>setTimeout(()=>window.NV_onBusLoc(id,{lat:36.5773,lng:128.4886,acc:10,age:2}),30)
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''.replace('__TN',json.dumps(TAGO_NEAR)).replace('__TA',json.dumps(TAGO_ARR)).replace('__BR',json.dumps(BIS_RAW))

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):
        return await route.continue_()
    if RELAY in u:
        relay.append(u)
        if '/bus/stops' in u:
            if MODE['stops']=='err': return await route.fulfill(status=502,content_type='application/json',body=json.dumps({'ok':False,'error':'upstream','message':'공공데이터 서버 오류'}))
            lat=float(re.search(r'lat=([\d.]+)',u).group(1))
            return await route.fulfill(status=200,content_type='application/json',body=json.dumps(YC_STOPS if lat<36.572 or lat>36.574 else AD_STOPS) if False else json.dumps(YC_STOPS if abs(lat-36.5773)<0.01 else AD_STOPS))
        if '/bus/arrivals' in u:
            if MODE['arr']=='err': return await route.fulfill(status=502,content_type='application/json',body=json.dumps({'ok':False,'error':'upstream','message':'공공데이터 서버 오류'}))
            return await route.fulfill(status=200,content_type='application/json',body=json.dumps(YC_ARR))
        return await route.fulfill(status=200,content_type='application/json',body=json.dumps({'ok':False,'error':'not_found'}))
    ext.append(u); return await route.abort()

async def boot(b):
    ctx=await b.new_context(viewport={'width':360,'height':780}, device_scale_factor=2, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard)
    await ctx.add_init_script(MOCK)
    pg=await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", {'nh':True,'bus':False,'ui':'classic'})
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv&&!!window.__nv.bus&&!!window.__nv.bus._near", timeout=20000)
    await pg.wait_for_timeout(300)
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch()
            ctx,pg=await boot(b); ev=pg.evaluate
            reset=lambda: (relay.clear(), MODE.update({'stops':'ok','arr':'ok'}))
            # 범위·판별
            ok('범위: 도청신도시(우방아이유쉘2차)는 예천 범위', await ev("window.__nv.bus.yc.area(36.5773,128.4886)"))
            ok('범위: 예천읍 터미널도 예천 범위', await ev("window.__nv.bus.yc.area(36.6636,128.4612)"))
            ok('범위(v58에서 넓어짐): 안동시청도 중계 먼저 범위, 서울은 밖', await ev("window.__nv.bus.yc.area(36.5684,128.7294)") and not await ev("window.__nv.bus.yc.area(37.5665,126.978)"))
            ok('판별: 37400 + ADB370… = 예천 정류장', await ev("window.__nv.bus.yc.stop('37400','ADB370000025')"))
            ok('판별(v58): 안동(37040) ADB 정류장도 중계 먼저 대상, 그 밖(영주 등)은 아님', await ev("window.__nv.bus.yc.stop('37040','ADB354000593')") and not await ev("window.__nv.bus.yc.stop('37010','ADB354000593')"))
            ok('판별: 안동 BIS 도시는 37040·37400', await ev("window.__nv.bus.yc.city('37040')&&window.__nv.bus.yc.city(37400)&&!window.__nv.bus.yc.city('37010')"))

            # 1) 키 없음(중계) — 예전과 같이 중계
            reset(); await ev("window.__m.key='';window.__m.calls=[]")
            r=await ev("window.__nv.bus._near(36.5773,128.4886)")
            ok('키 없음: 도청신도시 정류장은 중계에서 · 예천 정류장 나옴', r.get('list') and r['list'][0]['nodeid']=='ADB370000025' and r['list'][0]['citycode']=='37400' and any('/bus/stops' in u for u in relay), r)
            a=await ev("window.__nv.bus._arr('37400','ADB370000025')")
            ok('키 없음: 예천 정류장 도착은 중계(안동 BIS) — 급행1 4분·쌍호 32분', a.get('list') and a['list'][0]['routeno']=='급행1' and a['list'][0]['arrtime']==240 and any(x['routeno']=='쌍호' and x['arrtime']==1920 for x in a['list']), a)
            ok('키 없음: 출처는 안동 BIS', await ev("window.__nv.bus.st().dsrc")=='andong-bis')
            ok('키 없음: 네이티브 TAGO 안 부름', await ev("window.__m.calls.length")==0, await ev("window.__m.calls"))

            # 2) 내 키 있음 + 도청신도시 → 정류장 중계 먼저
            reset(); await ev("window.__m.key='K';window.__m.calls=[]")
            r=await ev("window.__nv.bus._near(36.5773,128.4886)")
            ok('내 키 + 도청신도시: 정류장은 중계 먼저(예천 정류장 포함)', r.get('list') and r['list'][0]['nodeid']=='ADB370000025' and len(relay)==1, [r,relay])
            ok('내 키 + 도청신도시: TAGO 정류장 조회 안 함', not any(c[0]=='near' for c in await ev("window.__m.calls")))
            # 2b) 중계 실패 → TAGO
            reset(); MODE['stops']='err'; await ev("window.__m.calls=[]")
            r=await ev("window.__nv.bus._near(36.5773,128.4886)")
            ok('내 키 + 도청신도시 + 중계 실패: TAGO로 돌아감', r.get('list') and any(c[0]=='near' for c in await ev("window.__m.calls")), r)
            # 3) 내 키 + 안동 시내 → 예전처럼 TAGO만
            reset(); await ev("window.__m.calls=[]")
            r=await ev("window.__nv.bus._near(36.5684,128.7294)")
            ok('내 키 + 안동 시내(v58): 중계 먼저', r.get('list') and len(relay)==1 and not any(c[0]=='near' for c in await ev("window.__m.calls")), [r,relay])
            # 4) 내 키 + 예천 정류장 도착 → 중계 먼저
            reset(); await ev("window.__m.calls=[]")
            a=await ev("window.__nv.bus._arr('37400','ADB370000025')")
            ok('내 키 + 예천 정류장 도착: 중계(안동 BIS) 먼저 · 분 단위 나옴', a.get('list') and a['list'][0]['arrtime']==240 and not any(c[0]=='arr' for c in await ev("window.__m.calls")), a)
            ok('내 키 + 예천: 출처 줄은 안동 BIS · 뉴니버스 중계', await ev("window.__nv.bus.st().dsrc")=='andong-bis')
            # 4b) 중계 실패 → TAGO
            reset(); MODE['arr']='err'; await ev("window.__m.calls=[]")
            a=await ev("window.__nv.bus._arr('37400','ADB370000025')")
            ok('내 키 + 예천 + 중계 실패: TAGO로 돌아감', a.get('list') is not None and any(c[0]=='arr' for c in await ev("window.__m.calls")), a)
            ok('내 키 + TAGO 도착이면 출처는 TAGO', await ev("window.__nv.bus.st().dsrc")=='tago')
            # 5) 내 키 + 안동 정류장 도착 → 예전처럼 TAGO
            reset(); await ev("window.__m.calls=[]")
            a=await ev("window.__nv.bus._arr('37040','ADB354000407')")
            ok('내 키 + 안동 정류장 도착(v58): 중계(안동 BIS) 먼저', len(relay)==1 and not any(c[0]=='arr' for c in await ev("window.__m.calls")), [a,relay])
            # 6) 말로 묻는 버스의 정류장 도착: 예천도 네이티브 안동 BIS
            reset(); await ev("window.__m.key='';window.__m.calls=[]")
            await ev("()=>window.__nv.bq.ask('212번 언제 와',{}).catch(()=>null)")
            await pg.wait_for_timeout(1500)
            calls=await ev("window.__m.calls")
            ok('말로 묻는 버스: 예천 정류장도 네이티브 안동 BIS(bis 370000025)로 조회', any(c[0]=='bis' and c[1]=='370000025' for c in calls), calls)
            # 7) 방면 큰 곳에 도청·예천
            ok('방면 이름표: 「경북도청」→ 도청, 「예천시내버스터미널」→ 예천', await ev("window.__nv.bq.lm('경북도청','우방아이유쉘2차')")=='도청' and await ev("window.__nv.bq.lm('예천시내버스터미널','우방아이유쉘2차')")=='예천')
            ok('방면 이름표: 안동 쪽은 그대로(용상)', await ev("window.__nv.bq.lm('용상시장','안동시청건너')")=='용상')
            # 8) 설정 버전 줄
            await ev("()=>{try{window.__nv.settings.open()}catch(_){}}"); await pg.wait_for_timeout(700)
            txt=await ev("document.body.innerText")
            ok('설정 아래 버전 줄: 「버전 v57 (61) · 추가판」', 'v57 (61)' in txt, re.findall(r'버전[^\n]{0,30}',txt)[:3])
            await ctx.close(); await b.close()
    finally:
        srv.terminate()
    ok('페이지 오류 없음', not errs, errs[:3])
    ok('바깥 호출 0건(중계는 목업)', not ext, ext[:5])
    n=sum(1 for v in res.values() if v); print(f'\n{n}/{len(res)} 통과'); 
    raise SystemExit(0 if n==len(res) else 1)

asyncio.run(main())
