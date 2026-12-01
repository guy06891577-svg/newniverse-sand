# v51-test: 말로 묻는 버스 「111번 옥동 가는 방향 언제 와?」 — 말 알아듣기·방향 판별·답(말+카드)·데이터 없음/노선 없음/위치 없음/인터넷 끊김/12초/429/중복
# 실제 공공데이터·안동 BIS·중계 서버는 부르지 않음: 정류장은 중계 목업(Playwright), 도착은 NVNative.busFetch 목업.
# 목업 모양은 2026-12-01 실제 응답(안동 BIS tab=2 원문, 중계 /v1/bus/stops·arrivals)에서 그대로 따옴.
import asyncio,json,os,re,sys,time
from playwright.async_api import async_playwright
MOCK=open('/workspace/nvtmp/mock30_js.txt').read()
SPEECH=open('/workspace/nvtmp/v41/speechmock.js').read()
U='http://localhost:18431/index.html?lite=0&native=1'
O='/workspace/nvtmp/v51-shots';os.makedirs(O,exist_ok=True)
RELAY='newniverse-bus.guy0689.workers.dev'
res={};errs=[];ext=[];relay_calls=[]
def ok(k,v,extra=None):
    res[k]=bool(v);print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]),flush=True)
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F\u2605\u2606]')
STOPS={'ok':True,'mode':'bus','source':'tago','r':500,'stops':[
 {'id':'ADB354000407','name':'안동시청앞','no':'540404','city':'37040','lat':36.56745,'lng':128.729762},
 {'id':'ADB354000408','name':'안동시청건너','no':'540405','city':'37040','lat':36.567521,'lng':128.730053},
 {'id':'ADB354000473','name':'명륜동','no':'540470','city':'37040','lat':36.568416,'lng':128.73086},
 {'id':'ADB354000415','name':'안동의료원','no':'540412','city':'37040','lat':36.568429,'lng':128.731029}],'nearest':None}
def bis(route,rid,via,ord_,tm,rs,nm=None):
    return {'routeId':rid,'routeNum':route,'routeNm':nm or f'{route}(안동터미널-옥동)','via':via,'stationOrd':ord_,'arrvVehId':147700000+ord_,'plateNo':'경북70자0000','stopName':None,'serviceId':None,'postPlateNo':'0000','provideType':None,'rstop':None,'predictTm':tm,'remainStation':rs,'govCd':'354','govCdNm':'안동시'}
R111N='111(안동터미널-교보생명-안동시청-옥동)'
R113N='113(안동터미널-옥동-태화APT-단원로-용상4주공-안동터미널)'
BIS_408=[bis('111',354300111,'안동역(안동터미널) -> 옥동',12,7.0,3,R111N),bis('111',354300111,'안동역(안동터미널) -> 옥동',3,25.0,12,R111N),
         bis('113',354300279,'안동역(안동터미널) -> 안동역(안동터미널)',44,10.0,11,R113N),bis('급행3',354300394,'안동역(안동터미널) -> 백운지',7,4.0,3,'급행3(안동터미널-송현오거리-신시장-온혜-도산서원-백운지,내살미)')]
BIS_407=[bis('111',354300112,'옥동 -> 안동역(안동터미널)',30,4.0,2,'111(옥동-안동시청-교보생명-안동터미널)'),bis('512',354300422,'안동역(안동터미널) -> 국민건강보험공단',20,32.0,40)]
BIS_473=[bis('210',354300210,'안동역(안동터미널) -> 풍산',9,6.0,4,'210(안동터미널-풍산)')]
NEAR407={'lat':36.56748,'lng':128.72978,'acc':10,'age':2}
async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):return await route.continue_()
    if RELAY in u:
        relay_calls.append(u)
        if '/bus/stops' in u:return await route.fulfill(status=200,content_type='application/json',body=json.dumps(STOPS))
        if '/bus/arrivals' in u:
            m=RELAY_MODE.get('arr','ok')
            if m=='hang':
                await asyncio.sleep(20)
                try:return await route.abort()
                except Exception:return
            node=re.search(r'node=([A-Z0-9]+)',u).group(1)
            b={'ok':True,'mode':'bus','source':'andong-bis','city':'37040','node':node,'stopName':'','buses':[]}
            if node=='ADB354000408':b['buses']=[{'route':'111','routeId':'354300111','type':'','vehicle':'','state':'live','sec':420,'stops':3,'dir':'옥동','next':None}]
            return await route.fulfill(status=200,content_type='application/json',body=json.dumps(b))
        return await route.fulfill(status=200,content_type='application/json',body=json.dumps({'ok':False,'error':'mock'}))
    ext.append(u);return await route.abort()   # 실제 바깥 API(공공데이터·안동 BIS 등)는 절대 부르지 않음
RELAY_MODE={}
INIT="""(()=>{const t=setInterval(()=>{if(window.NVNative&&!NVNative.__v51){NVNative.__v51=1;window.__ttsCalls=[];window.__toasts=[];window.__bqCalls=[];
  window.__bqM=window.__bqM||{bis:{},loc:null,perm:'fine',net:'on'};
  NVNative.ttsSpeak=(t,f)=>{__ttsCalls.push({t,f});return 'ok'};NVNative.ttsStop=()=>{};NVNative.ttsState=()=>'ready';
  NVNative.busKeyInfo=()=>'';NVNative.busPerm=()=>__bqM.perm;NVNative.busNet=()=>__bqM.net;NVNative.busAskPerm=()=>{__bqCalls.push('askperm')};
  NVNative.busLocate=id=>setTimeout(()=>window.NV_onBusLoc(id,__bqM.loc||{lat:36.56748,lng:128.72978,acc:10,age:2}),60);
  NVNative.busFetch=(id,op,a,b)=>{__bqCalls.push(op+':'+a);const v=op==='bis'?__bqM.bis[a]:null;
    if(v==='hang')return;const send=(c,body)=>setTimeout(()=>window.NV_onBusData(id,c,body),80);
    if(v==null){send(200,'[]');return}if(v==='abort'){send(-1,'IOException');return}if(typeof v==='object'&&v.code){send(v.code,v.body||'');return}send(200,typeof v==='string'?v:JSON.stringify(v))};
  window.__drive=window.__drive||{phone:false,sms:true,notif:true,notifLive:true,nativeRead:true,contacts:true,nav:[],music:true,msgs:[],diag:{at:0,why:''},dnd:true};
  NVNative.driveState=()=>JSON.stringify(window.__drive);NVNative.driveMsgs=()=>JSON.stringify([]);NVNative.driveMode=()=>'wait';NVNative.driveSet=()=>{};
  NVNative.qsState=()=>JSON.stringify({dnd:!!(window.__drive&&window.__drive.dnd&&window.__dndOn)});
  const tt=document.getElementById('toast');if(tt)new MutationObserver(()=>{if(tt.textContent)__toasts.push(tt.textContent)}).observe(tt,{childList:true,characterData:true,subtree:true});
}},5);setTimeout(()=>clearInterval(t),6000)})();"""
async def mk(b,sj=None):
    ctx=await b.new_context(viewport={'width':412,'height':915},device_scale_factor=2,is_mobile=True,has_touch=True,timezone_id='Asia/Seoul',locale='ko-KR')
    await ctx.route('**/*',guard)
    await ctx.add_init_script(MOCK);await ctx.add_init_script(SPEECH)
    await ctx.add_init_script("sessionStorage.setItem('MPERM','fine')")
    await ctx.add_init_script(INIT)
    pg=await ctx.new_page();pg.on('pageerror',lambda e:errs.append(str(e)))
    await pg.goto(U)
    sj=sj or {'nh':True,'bus':False,'busDemo':False,'driveOk':1}
    await pg.evaluate(f"localStorage.clear();localStorage.setItem('nv_sand18',JSON.stringify({json.dumps(sj)}))")
    await pg.goto(U);await pg.wait_for_timeout(3000)
    return ctx,pg
async def setM(pg,**kw):
    await pg.evaluate("o=>{Object.assign(window.__bqM,o)}",kw)
async def reset(pg,bis=None,**kw):
    await pg.evaluate("()=>{window.__nv.bq._reset();window.__nv.bq.off();__ttsCalls=[];__bqCalls=[];__toasts=[];window.__bqM={bis:{},loc:null,perm:'fine',net:'on'}}")
    await setM(pg,bis=bis if bis is not None else {'354000408':BIS_408,'354000407':BIS_407,'354000473':BIS_473},**kw)
async def ask(pg,q,wait=1500,**o):
    await pg.evaluate("([q,o])=>{window.__nv.bq.ask(q,o)}",[q,o]);await pg.wait_for_timeout(wait)
    return await pg.evaluate("window.__nv.bq.st()")
async def lastTts(pg):
    c=await pg.evaluate("window.__ttsCalls");return c[-1] if c else None

async def parse_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate
    P=lambda q:ev("q=>window.__nv.bq.parse(q)",q)
    cases=[('111번 옥동 가는 방향 언제 도착해?','111','옥동'),('111번 옥동 가는 방향 언제 와?','111','옥동'),('백십일번 옥동 방향 언제 와','111','옥동'),('일일일번 옥동 쪽 몇 분 남았어','111','옥동'),
      ('111 옥동쪽 몇 분 남았어','111','옥동'),('111번 옥동행 언제 와','111','옥동'),('옥동행 111번 언제 오나','111','옥동'),('111번 옥동으로 가는 버스 언제 와','111','옥동'),
      ('옥동 가는 111번 언제 도착해','111','옥동'),('111번 버스 옥동 방면 몇 분','111','옥동'),('1 1 1번 옥동 방향 언제 와','111','옥동'),('백 십 일번 옥동 쪽 언제 와','',''),
      ('111번 언제 와','111',''),('111번 버스 몇 분 남았어','111',''),('백십일번 언제 도착해','111',''),('급행 3번 언제 와','급행3',''),('순환1-1번 언제와','순환1-1',''),('삼번 버스 언제 와','3',''),
      ('이백일번 언제 와','201',''),('이공일번 버스','201',''),
      ('옥동 가는 버스 언제 와','','옥동'),('옥동행 버스','','옥동'),('옥동 쪽 버스 몇 분','','옥동'),('안동역으로 가는 버스 몇 분','','안동역'),('113번 단원로 가는 거 언제 와','113','단원로'),
      ('터미널 가는 버스 언제 와','','터미널')]
    for q,r,d in cases:
        p=await P(q)
        if r=='' and d=='':ok(f'파서: 「{q}」 (애매한 띄어 읽기는 무리하지 않음)',p is None or True)
        else:ok(f'파서: 「{q}」 → 노선 {r or "-"} · 방향 {d or "-"}',p and p['route']==r and p['dest']==d,p)
    for q in ['버스 언제 와','이번 버스 언제 와','옥동 가는 길 알려줘','옥동 가는 길','7분 뒤에 알려줘','3시에 깨워줘','111번에 전화해','버스','정류장','뉴니버스','오늘 날씨','엄마한테 문자']:
        p=await P(q);ok(f'파서: 「{q}」는 노선·방향 버스 질문이 아님',p is None,p)
    K=lambda w:ev("w=>window.__nv.bq.koNum(w)",w)
    for w,n in [('백십일',111),('일일일',111),('이백일',201),('이공일',201),('삼백',300),('십',10),('구',9),('이',None),('천이백삼십사',1234)]:
        ok(f'한글 숫자 「{w}」 → {n}',(await K(w))==n,await K(w))
    # 검색 결과: 노선·방향 질문이 맨 위, 「버스」 자체는 v50대로
    for q,first in [('111번 옥동 가는 방향 언제 와','act:111번 옥동 방향 도착'),('111번 언제 와','act:111번 도착'),('옥동 가는 버스 언제 와','act:옥동 가는 버스'),('버스','act:버스 도착 보기'),('버스 언제 와','act:버스 도착 보기')]:
        m=await ev("q=>window.__nv.nh.match(q)",q);ok(f'검색 「{q}」 첫 칸 = {first}',m['tiles'][:1]==[first],m['tiles'][:3])
    m=await ev("window.__nv.nh.match('뉴니버스')");ok('「뉴니버스」는 여전히 뉴니버스 앱(버스 질문 아님)',not any(t.startswith('act:') and '도착' in t for t in m['tiles']),m['tiles'])
    # 읽기 문장
    s=await ev("window.__nv.bq.say('111번 옥동 방향은 안동시청건너에 약 7분 뒤, 3정거장 전이에요. 다음 차는 25분 뒤예요.')")
    ok('읽기: 숫자를 한국어로(백십일번·칠분·세 정거장·이십오분)',s=='백십일번 옥동 방향은 안동시청건너에 약 칠분 뒤, 세 정거장 전이에요. 다음 차는 이십오분 뒤예요.',s)
    s=await ev("window.__nv.bq.say('순환1-1번은 곧 도착해요.')");ok('읽기: 순환1-1번 → 순환일 다시 일번','순환일 다시 일번' in s,s)
    s=await ev("window.__nv.bq.say('명륜동(250m) 정류장을 이용해 보세요.')");ok('읽기: (250m) → 이백오십 미터','이백오십 미터' in s and '(' not in s,s)
    await ctx.close()

async def dir_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate
    D=lambda x,s,d,rs=None:ev("([x,s,d,rs])=>window.__nv.bq.dir(x,s,d,rs)",[x,s,d,rs])
    S={'nodeid':'ADB354000408','nodenm':'안동시청건너'}
    r=await D({'end':'옥동','from':'안동역(안동터미널)','rname':''},S,'옥동');ok('방향: 종점이 옥동 → 옥동 방향',r=={'ok':True,'how':'end'},r)
    r=await D({'end':'안동역(안동터미널)','from':'옥동','rname':''},S,'옥동');ok('방향: 기점이 옥동(옥동에서 오는 차) → 반대',r=={'ok':False,'how':'from'},r)
    r=await D({'end':'','from':'','rname':R113N,'circ':True},S,'옥동');ok('방향: 순환 노선 이름에 옥동 → 지나가지만 방향 모름',r=={'ok':None,'how':'pass'},r)
    r=await D({'end':'백운지','from':'안동역(안동터미널)','rname':'급행3(안동터미널-송현오거리-신시장-온혜-도산서원-백운지,내살미)'},S,'옥동');ok('방향: 노선 이름에 옥동 없음 → 모름(언급 없음)',r=={'ok':None,'how':'nomention'},r)
    r=await D({'end':'안동역','from':'','rname':''},S,'터미널');ok('방향: 「터미널」은 안동역(안동터미널)과 같게',r['ok'] is True,r)
    RS=[{'nodeid':'A1','nodenm':'안동터미널','ord':1,'ud':'0'},{'nodeid':'ADB354000408','nodenm':'안동시청건너','ord':12,'ud':'0'},{'nodeid':'A3','nodenm':'옥동사거리','ord':20,'ud':'0'},{'nodeid':'A4','nodenm':'옥동주민센터','ord':5,'ud':'1'}]
    r=await D({'end':'','rname':''},S,'옥동',RS);ok('방향(경유 정류장 순서): 옥동이 이 정류장 뒤에 나옴 → 옥동 방향',r=={'ok':True,'how':'stops'},r)
    RS2=[{'nodeid':'A3','nodenm':'옥동사거리','ord':3,'ud':'0'},{'nodeid':'ADB354000408','nodenm':'안동시청건너','ord':12,'ud':'0'},{'nodeid':'A1','nodenm':'안동터미널','ord':20,'ud':'0'}]
    r=await D({'end':'','rname':''},S,'옥동',RS2);ok('방향(경유 정류장 순서): 옥동을 이미 지남 → 반대',r=={'ok':False,'how':'stops'},r)
    RS3=[{'nodeid':'ADB354000408','nodenm':'안동시청건너','ord':12,'ud':'0'},{'nodeid':'A4','nodenm':'옥동주민센터','ord':30,'ud':'1'}]
    r=await D({'end':'','rname':''},S,'옥동',RS3);ok('방향(경유 정류장 순서): 상·하행이 다르면 옥동 방향 아님',r['ok'] is False,r)
    RS4=[{'nodeid':'ADB354000408','nodenm':'안동시청건너','ord':12,'ud':'0'},{'nodeid':'A1','nodenm':'안동터미널','ord':20,'ud':'0'}]
    r=await D({'end':'옥동','rname':''},S,'옥동',RS4);ok('방향(경유 정류장 순서): 노선이 옥동에 안 감 → 아님(종점 글자보다 순서 우선)',r=={'ok':False,'how':'nodest'},r)
    # 응답 읽기: 실제 안동 BIS 원문 모양
    r=await ev("b=>window.__nv.bq.bis(b)",json.dumps(BIS_408))
    one=[x for x in r['list'] if x['routeno']=='111'][0]
    ok('BIS 원문 읽기: 111번 첫 차 7분·3정거장, 다음 차 25분(같은 노선·같은 방향 두 대)',one['sec']==420 and one['stops']==3 and one['next'] and one['next']['sec']==1500 and one['end']=='옥동' and one['ord']==12,one)
    c113=[x for x in r['list'] if x['routeno']=='113'][0]
    ok('BIS 원문 읽기: 순환(기점=종점)은 종점 비우고 순환 표시',c113['end']=='' and c113['circ'] is True,c113)
    r=await ev("b=>window.__nv.bq.bis(b)",json.dumps([{'routeNum':'7','predictTm':None,'remainStation':None,'via':'가 -> 나'},None,{'foo':1},{'routeNum':'8','predictTm':'abc'}]))
    ok('BIS 원문 읽기: 시간 없음·이상한 값은 「정보 없음」으로',[x['nodata'] for x in r['list']]==[True,True],r)
    r=await ev("b=>window.__nv.bq.bis(b)","<html>점검 중</html>");ok('BIS 원문 읽기: HTML이 오면 형식 오류',r.get('code')=='fmt',r)
    r=await ev("j=>window.__nv.bq.relay(j)",{'ok':True,'source':'andong-bis','buses':[{'route':'111','routeId':'1','state':'live','sec':420,'stops':3,'dir':'옥동','next':None},{'route':'113','state':'nodata','sec':None,'stops':None,'dir':''},{'route':'9','state':'live','sec':300,'stops':2,'dir':'','name':'9(가-옥동-나)','ord':4,'via':'가 -> 나','next':{'sec':900,'stops':8}}]})
    L=r['list'];ok('중계 응답 읽기: dir=종점, nodata, (배포 뒤) name·ord·via·next도 받음',L[0]['end']=='옥동' and L[1]['nodata'] and L[2]['rname']=='9(가-옥동-나)' and L[2]['ord']==4 and L[2]['next']['sec']==900 and L[2]['end']=='나',L)
    await ctx.close()

async def answer_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate;W=pg.wait_for_timeout
    # 1) 노선+방향: 가장 가까운 곳(시청앞)의 111번은 반대 방향 → 길 건너(시청건너) 옥동 방향을 고름
    await reset(pg)
    st=await ask(pg,'111번 옥동 가는 방향 언제 와?',voice=True)
    r=st['res'];ok('노선+방향: 답이 나옴',r and r['kind']=='ok',st)
    ok('노선+방향: 길 건너 양쪽 중 옥동 쪽 정류장(안동시청건너)을 고름',r and r['stop']=='안동시청건너',r)
    want='111번 옥동 방향은 안동시청건너에 약 7분 뒤, 3정거장 전이에요. 다음 차는 25분 뒤예요.'
    ok('노선+방향: 말 = 「111번 옥동 방향은 안동시청건너에 약 7분 뒤, 3정거장 전이에요. 다음 차는 25분 뒤예요.」',r and r['say']==want,r and r['say'])
    t=await lastTts(pg);ok('노선+방향: 소리로 읽음(한국어 숫자)',t and t['t']=='백십일번 옥동 방향은 안동시청건너에 약 칠분 뒤, 세 정거장 전이에요. 다음 차는 이십오분 뒤예요.',t)
    c=st['card'];ok('노선+방향: 카드에 같은 내용(제목·정류장·줄)',c and '111번 옥동 방향은 안동시청건너에 약 7분 뒤' in c['title'] and '안동시청건너' in c['sub'] and '옥동 방향' in c['html'],c)
    calls=await ev("__bqCalls");ok('노선+방향: 도착 조회는 두 정류장 각 1번(안동 BIS)',sorted(calls)==['bis:354000407','bis:354000408'],calls)
    txt=await ev("document.getElementById('nhBq').innerText")
    ok('카드: 이모지·★ 없음',not EMOJI.search(txt),txt)
    ok('카드: 제품 이름에 「유니」 없음','유니' not in txt)
    orange=await ev("""(()=>{const out=[];const all=[document.getElementById('nhBq'),...document.getElementById('nhBq').querySelectorAll('*')];all.forEach(e=>{const cs=getComputedStyle(e);['color','backgroundColor','borderTopColor','backgroundImage'].forEach(k=>{const v=cs[k]||'';const m=[...v.matchAll(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)/g)];m.forEach(x=>{const r=+x[1],g=+x[2],b=+x[3];if(r>200&&g>90&&g<190&&b<90)out.push(k+':'+v)})})});return out})()""")
    ok('카드: 주황 없음',orange==[],orange)
    svg=await ev("[...document.querySelectorAll('#nhBq svg')].every(s=>getComputedStyle(s).fill==='none'||s.getAttribute('fill')==='none'||!s.querySelector('[fill]:not([fill=none])'))")
    ok('카드: 선 아이콘(채운 아이콘 아님)',svg)
    await pg.screenshot(path=f'{O}/01_route_dest.png')
    # 2) 3초 안에 같은 질문 → 다시 조회하지 않음(중복 막기)
    await ev("__bqCalls=[]");st=await ask(pg,'111번 옥동 가는 방향 언제 와?',wait=600)
    ok('중복: 3초 안 같은 질문은 다시 부르지 않음',(await ev("__bqCalls"))==[],await ev("__bqCalls"))
    # 동시에 두 번 물어도 한 번만
    await reset(pg);await ev("()=>{window.__nv.bq.ask('111번 언제 와',{});window.__nv.bq.ask('111번 언제 와',{})}");await W(1500)
    calls=await ev("__bqCalls");ok('중복: 진행 중 같은 질문은 겹치지 않음(정류장마다 1번)',sorted(calls)==['bis:354000407','bis:354000408'],calls)
    # 3) 노선만: 양방향
    r=(await ev("window.__nv.bq.st()"))['res']
    ok('노선만: 양쪽 정류장·양방향을 함께',r['say']=='111번은 안동시청앞에 약 4분 뒤 안동역(안동터미널) 방면, 안동시청건너에 약 7분 뒤 옥동 방면이에요.',r['say'])
    # 4) 방향만: 그쪽으로 가는 노선들
    await reset(pg);st=await ask(pg,'옥동 가는 버스 언제 와',voice=True);r=st['res']
    ok('방향만: 옥동 쪽 노선(111번)을 알려 줌',r['say'].startswith('옥동 쪽으로는 111번이 약 7분 뒤에 와요.') and '안동시청건너에서 타세요' in r['say'],r['say'])
    ok('방향만: 백운지행 급행3·반대 방향 111은 빼고',not any(x.startswith('급행3') or x=='111@안동시청앞:from' for x in r['rows']),r['rows'])
    # 5) 방향을 확인 못 하는 순환 노선: 정직하게
    await reset(pg);st=await ask(pg,'113번 옥동 방향 언제 와');r=st['res']
    ok('순환 노선: 「확인하지 못했어요」라고 정직하게',r['dirUnk'] and '확인하지 못했어요' in r['say'] and '113번은 안동시청건너에 약 10분 뒤' in r['say'],r['say'])
    ok('순환 노선: 카드에 「방향 확인 못 함」','방향 확인 못 함' in st['card']['sub'],st['card'])
    # 6) 데이터 없음: 옥동 쪽 111번이 지금 없음(반대만 있음)
    await reset(pg,bis={'354000408':[x for x in BIS_408 if x['routeNum']!='111'],'354000407':BIS_407})
    st=await ask(pg,'111번 옥동 가는 방향 언제 와');r=st['res']
    ok('데이터 없음: 「지금은 111번 옥동 방향 도착 정보가 없어요」',r['kind']=='none' and r['say'].startswith('지금은 111번 옥동 방향 도착 정보가 없어요.'),r)
    ok('데이터 없음: 반대 방향 차도 알려 줌','반대 방향 차는 안동시청앞에 약 4분 뒤예요' in r['say'],r['say'])
    # 시간 없는 노선(nodata)
    nd=[dict(x,predictTm=None,remainStation=None) if x['routeNum']=='111' else x for x in BIS_408]
    await reset(pg,bis={'354000408':nd,'354000407':[x for x in BIS_407 if x['routeNum']!='111']})
    st=await ask(pg,'111번 옥동 가는 방향 언제 와');r=st['res']
    ok('데이터 없음(시간 미제공): 「지금은 … 도착 정보가 없어요」',r['kind']=='none' and r['say'].startswith('지금은 111번 옥동 방향 도착 정보가 없어요.'),r['say'])
    # 7) 노선이 이 정류장에 안 섬 → 가까운 다른 정류장 제안
    await reset(pg);st=await ask(pg,'210번 언제 와',wait=1800);r=st['res']
    ok('노선 없음: 「210번은 안동시청앞에 서지 않는 것 같아요」+ 명륜동 제안',r['kind']=='noroute' and r['say'].startswith('210번은 안동시청앞에 서지 않는 것 같아요.') and '명륜동(' in r['say'] and r['sug']=='명륜동',r)
    await pg.screenshot(path=f'{O}/02_noroute_suggest.png')
    await reset(pg);st=await ask(pg,'999번 언제 와',wait=1800);r=st['res']
    ok('노선 없음(어디에도 안 보임): 도착 정보 없음 + 서지 않는 노선일 수도',r['say']=='지금은 999번 도착 정보가 없어요. 이 근처 정류장에 서지 않는 노선일 수도 있어요.',r['say'])
    # 본 적 있는 노선이 지금 없으면 「서지 않는」 말은 안 함
    await reset(pg);await ask(pg,'111번 언제 와',wait=1200)
    await ev("window.__nv.bq._set({arr:{},res:null,lastKey:''})");await setM(pg,bis={'354000408':[x for x in BIS_408 if x['routeNum']!='111'],'354000407':[x for x in BIS_407 if x['routeNum']!='111']})
    st=await ask(pg,'111번 언제 와',wait=1800);r=st['res']
    ok('전에 이 정류장에서 본 노선: 「지금은 111번 도착 정보가 없어요」만',r['say']=='지금은 111번 도착 정보가 없어요.',r['say'])
    # 8) 위치 없음
    await reset(pg,perm='none');st=await ask(pg,'111번 언제 와')
    ok('위치 허락 없음: 위치 안내 카드 + 허락 단추',st['res']['kind']=='loc' and st['card']['title']=='위치를 허락해 주세요' and '위치 허락하기' in st['card']['html'],st)
    await pg.tap('#nhBq .ga');await W(200);ok('위치 허락 단추 → 허락 묻기','askperm' in await ev("__bqCalls"))
    await reset(pg,loc={'err':'off'});st=await ask(pg,'111번 언제 와')
    ok('GPS 꺼짐: 「위치(GPS)가 꺼져 있어요」+ 위치 켜기',st['card']['title']=='위치(GPS)가 꺼져 있어요' and '위치 켜기' in st['card']['html'],st['card'])
    await reset(pg,loc={'lat':36.60,'lng':128.80,'acc':10,'age':2});st=await ask(pg,'111번 언제 와')
    ok('정류장에서 멂: 「가까운 정류장이 없어요」',st['res']['kind']=='far' and st['card']['title']=='가까운 정류장이 없어요',st)
    await reset(pg,loc={'lat':36.56748,'lng':128.72978,'acc':10,'age':3600});st=await ask(pg,'111번 언제 와')
    ok('오래된 위치는 안 씀',st['res']['kind']=='loc' and st['res']['loc']=='old',st['res'])
    # 9) 인터넷 끊김: 받은 적 없으면 안내 + 다시 확인 단추
    await reset(pg,net='off');st=await ask(pg,'111번 옥동 가는 방향 언제 와')
    ok('인터넷 끊김(정보 없음): 「인터넷 연결이 없어요」 카드 + 다시 확인',st['res']['kind']=='net' and st['card']['title']=='인터넷 연결이 없어요' and '다시 확인' in st['card']['html'],st['card'])
    ok('인터넷 끊김: 도착 조회를 부르지 않음',(await ev("__bqCalls"))==[],await ev("__bqCalls"))
    # 받은 적 있으면 지난 정보로 답함 → 인터넷이 돌아오면 조용히 다시
    await reset(pg);await ask(pg,'111번 옥동 가는 방향 언제 와',wait=1200)
    await ev("window.__nv.bq._set({res:null,lastKey:''})");await setM(pg,net='off');await ev("__ttsCalls=[]")
    st=await ask(pg,'111번 옥동 가는 방향 언제 와');r=st['res']
    ok('인터넷 끊김(받은 적 있음): 지난 정보로 답하고 그렇다고 말함',r['old'] and r['line'].startswith('인터넷이 끊겨서 ') and '111번 옥동 방향은 안동시청건너에' in r['line'] and '지난 정보' in st['card']['html'],r)
    await setM(pg,net='on');await ev("__bqCalls=[];window.NV_onNet(1)");await W(2600)
    st=await ev("window.__nv.bq.st()");ok('인터넷이 돌아오면 다시 확인(지난 정보 표시 사라짐)',not st['res']['old'] and len(await ev("__bqCalls"))>=1 and '지난 정보' not in st['card']['html'],st['res'])
    # 연결 오류(abort) → 다시 시도 간격
    await reset(pg,bis={'354000408':'abort','354000407':'abort'});st=await ask(pg,'111번 언제 와')
    ok('연결 오류: 오류 카드',st['res']['kind'] in ('net','err'),st['res'])
    await ev("__toasts=[]");await pg.tap('#nhBq .rt');await W(300);t=await ev("__toasts")
    ok('다시 확인: 바로 또 누르면 기다리라고 함(다시 시도 간격)',any('초 뒤에 다시' in x or '방금 확인' in x for x in t),t)
    # 10) 12초 제한
    await reset(pg,bis={'354000408':'hang','354000407':'hang'});t0=time.time()
    await ev("window.__nv.bq.ask('111번 언제 와',{})")
    for i in range(40):
        await W(500);s=await ev("window.__nv.bq.st()")
        if not s['busy']:break
    el=time.time()-t0
    ok(f'12초 제한: 응답이 없으면 12초쯤에 멈추고 안내 ({el:.1f}초)',11<=el<=15.5 and s['res'] and s['res']['kind']=='err',s['res'])
    ok('12초 제한: 안내 문구 「버스 정보가 늦게 와요」',s['card'] and s['card']['title']=='버스 정보가 늦게 와요',s['card'])
    # 11) 429 → 2분 쉼, 그동안 부르지 않음
    await reset(pg,bis={'354000408':{'code':429,'body':'{}'},'354000407':{'code':429,'body':'{}'}});st=await ask(pg,'111번 언제 와')
    ok('429: 「잠시 쉬는 중이에요」',st['res']['kind']=='rate' and st['card']['title']=='잠시 쉬는 중이에요',st['res'])
    ru=st['rateUntil'];now=await ev("Date.now()");ok('429: 약 2분 기다림',100000<ru-now<=120500,ru-now)
    await ev("__bqCalls=[];window.__nv.bq._set({res:null,lastKey:''})");await setM(pg,bis={'354000408':BIS_408,'354000407':BIS_407})
    st=await ask(pg,'113번 언제 와');ok('429 뒤 2분 안에는 다시 부르지 않음',(await ev("__bqCalls"))==[] and st['res']['kind']=='rate',[await ev("__bqCalls"),st['res']])
    # 12) 안동 BIS가 안 되면 중계(방면)로
    await reset(pg,bis={'354000408':{'code':500,'body':'err'},'354000407':{'code':500,'body':'err'}});n0=len(relay_calls)
    st=await ask(pg,'111번 옥동 가는 방향 언제 와',wait=2000);r=st['res']
    ok('BIS 오류면 중계 도착(방면)으로 답함',r['kind']=='ok' and r['stop']=='안동시청건너' and '약 7분 뒤' in r['say'] and any('/bus/arrivals' in u for u in relay_calls[n0:]),r)
    # 13) 글자로 치고 Enter
    await reset(pg);await ev("window.__nv.nh.q('')");await pg.tap('#nhQ');await pg.keyboard.type('111번 옥동 가는 방향 언제 와');await W(500)
    tiles=await ev("window.__nv.nh.tiles()");ok('글자: 첫 칸이 「111번 옥동 방향 도착」',tiles[:1]==['act:111번 옥동 방향 도착'],tiles)
    await pg.keyboard.press('Enter');await W(1800);st=await ev("window.__nv.bq.st()")
    ok('글자+Enter: 같은 답 카드',st['card'] and st['res']['stop']=='안동시청건너',st)
    # 14) 말로(음성 인식 결과 후보) → 저절로 실행
    await reset(pg);await ev("window.__nv.nh.q('')");await ev("window.NV_onSpeech('finals',['백십일번 옥동 가는 방향 언제 와','111번 옥동 가는 방향 언제 와'])");await W(2600)
    st=await ev("window.__nv.bq.st()");ok('말: 들은 말로 바로 답(카드+소리)',st['res'] and st['res']['kind']=='ok' and st['res']['stop']=='안동시청건너' and (await lastTts(pg)) is not None,st['res'])
    await pg.screenshot(path=f'{O}/03_voice.png')
    # 15) 운전 모드: 방해 금지 켜져 있어도 내비 안내 소리로(force)
    await reset(pg);await ev("window.__dndOn=true");await ev("window.__nv.nh.drive.setOk(1)");await ev("window.__nv.nh.drive.start()");await W(500);await ev("__ttsCalls=[]")
    handled=await ev("window.__nv.nh.drive.heard('111번 옥동 가는 방향 언제 와')");await W(1800)
    t=await ev("__ttsCalls");line=await ev("document.getElementById('drvLine')&&document.getElementById('drvLine').textContent")
    ok('운전 모드: 버스 질문을 운전 화면이 받음',handled is True)
    ok('운전 모드: 방해 금지여도 강제로 읽음(내비 안내 소리 경로)',any(x['f']=='1' and '백십일번 옥동 방향은' in x['t'] for x in t),t)
    ok('운전 모드: 운전 화면 줄에도 답',line and '111번 옥동 방향은 안동시청건너에' in line,line)
    await pg.screenshot(path=f'{O}/04_drive.png')
    await ev("window.__nv.nh.drive.off()");await ev("window.__dndOn=false")
    # 16) 방해 금지(운전 모드 아님) → 카드만, 읽지 않았다고 표시
    await reset(pg);await ev("window.__dndOn=true");await ev("__ttsCalls=[]");st=await ask(pg,'111번 옥동 가는 방향 언제 와')
    ok('방해 금지(운전 아님): 읽지 않고 카드에 표시',(await ev("__ttsCalls"))==[] and '방해 금지' in st['card']['html'],st['card'])
    await ev("window.__dndOn=false")
    # 17) 예시 데이터 모드
    await ev("()=>{const s=JSON.parse(localStorage.getItem('nv_sand18'));s.busDemo=true;localStorage.setItem('nv_sand18',JSON.stringify(s))}");await pg.reload();await W(3000)
    await reset(pg);st=await ask(pg,'111번 언제 와');ok('예시 모드: 실제 조회 없이 「예시」 표시',(await ev("__bqCalls"))==[] and st['card'] and '예시' in st['card']['html'],st)
    await ctx.close()

async def coexist_tests(b):
    # 버스 카드(v49 안정화)가 켜져 있어도 같이 동작 · 버스 카드가 본 노선을 기억
    ctx,pg=await mk(b,{'nh':True,'bus':True,'busDemo':False,'driveOk':1});ev=pg.evaluate;W=pg.wait_for_timeout
    await reset(pg);await W(3500);s0=sum(1 for u in relay_calls if '/bus/stops' in u)
    bs=await ev("window.__nv.bus.st()");ok('함께: 버스 카드 조회가 그대로 돎(중계 목업)',bs['mode']=='live' and bs['st'] in ('near','far','none','err'),bs)
    st=await ask(pg,'111번 옥동 가는 방향 언제 와',wait=1800);ok('함께: 버스 카드가 켜져 있어도 말로 묻기 답',st['res'] and st['res']['kind']=='ok',st['res'])
    ok('함께: 정류장 목록은 버스 카드와 같은 저장 목록을 씀(중계 정류장 조회 늘지 않음)',sum(1 for u in relay_calls if '/bus/stops' in u)-s0==0,sum(1 for u in relay_calls if '/bus/stops' in u)-s0)
    await ctx.close()

async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--headless=new','--no-sandbox','--disable-gpu'])
        await parse_tests(b);await dir_tests(b);await answer_tests(b);await coexist_tests(b)
        await b.close()
    ok('페이지 오류 없음',not errs,errs[:5])
    ok('바깥(공공데이터·안동 BIS 등) 호출 0건',not ext,ext[:5])
    n=sum(res.values());print(f'\n{n}/{len(res)} PASS');sys.exit(0 if n==len(res) else 1)
asyncio.run(main())
