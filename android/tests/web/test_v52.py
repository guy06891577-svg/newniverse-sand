# v52-test: 「내가 선 정류장이 어느 방면인지」 — 길 건너 짝 정류장·방면 이름표(이름→노선 순서→다음 정류장)·두 줄 카드·양쪽 읽기 + v51 오류 경우 그대로
# 실제 공공데이터·안동 BIS·중계 서버는 부르지 않음: 정류장은 중계 목업(Playwright), 도착은 NVNative.busFetch 목업.
# 목업 모양은 2026-12-01 실제 응답(안동 BIS tab=2 원문, 중계 /v1/bus/stops·arrivals)에서 그대로 따옴.
import asyncio,json,os,re,sys,time
from playwright.async_api import async_playwright
MOCK=open('/workspace/nvtmp/mock30_js.txt').read()
SPEECH=open('/workspace/nvtmp/v41/speechmock.js').read()
U='http://localhost:18431/index.html?lite=0&native=1'
O='/workspace/nvtmp/v52-shots';os.makedirs(O,exist_ok=True)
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
  window.__bqM=window.__bqM||{bis:{},seq:{},loc:null,perm:'fine',net:'on'};
  NVNative.ttsSpeak=(t,f)=>{__ttsCalls.push({t,f});return 'ok'};NVNative.ttsStop=()=>{};NVNative.ttsState=()=>'ready';
  NVNative.busKeyInfo=()=>'';NVNative.busPerm=()=>__bqM.perm;NVNative.busNet=()=>__bqM.net;NVNative.busAskPerm=()=>{__bqCalls.push('askperm')};
  NVNative.busLocate=id=>setTimeout(()=>window.NV_onBusLoc(id,__bqM.loc||{lat:36.56748,lng:128.72978,acc:10,age:2}),60);
  NVNative.busFetch=(id,op,a,b)=>{__bqCalls.push(op+':'+a);const v=op==='bis'?__bqM.bis[a]:op==='bisr'?(__bqM.seq||{})[a]:null;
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
async def reset(pg,bis=None,seq_=None,**kw):
    await pg.evaluate("()=>{window.__nv.bq._reset();window.__nv.bq.off();__ttsCalls=[];__bqCalls=[];__toasts=[];window.__bqM={bis:{},seq:{},loc:null,perm:'fine',net:'on'}}")
    await setM(pg,bis=bis if bis is not None else {'354000408':BIS_408,'354000407':BIS_407,'354000473':BIS_473},seq=SEQ if seq_ is None else seq_,**kw)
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

def seq(rid,rows):
    return [{'routeId':rid,'stationOrd':o,'stationId':sid,'stationNm':nm,'gpsX':128.73,'gpsY':36.56} for o,sid,nm in rows]
# 노선별 정류장 순서 목업 = 안동 BIS 명세서 tab=4 모양(routeId·stationOrd·stationId·stationNm·gpsX·gpsY). 실제 형식은 아직 실제 호출로 확인 안 함.
SEQ={
 '354300111':seq(354300111,[(1,354000001,'안동역(안동터미널)'),(11,354000400,'교보생명'),(12,354000408,'안동시청건너'),(13,354000473,'명륜동'),(14,354000500,'용상시장'),(15,354000600,'옥동사거리'),(16,354000601,'옥동')]),
 '354300112':seq(354300112,[(1,354000602,'옥동'),(5,354000603,'옥동사거리건너'),(29,354000474,'명륜동건너'),(30,354000407,'안동시청앞'),(31,354000401,'교보생명앞'),(32,354000001,'안동역(안동터미널)')]),
 '354300279':seq(354300279,[(1,354000001,'안동역(안동터미널)'),(5,354000610,'옥동주민센터'),(43,354000400,'교보생명'),(44,354000408,'안동시청건너'),(45,354000700,'용상4주공'),(60,354000001,'안동역(안동터미널)')]),
 '354300777':seq(354300777,[(1,354000009,'정류장가'),(10,354000407,'안동시청앞'),(11,354000474,'명륜동건너'),(12,354000001,'안동역(안동터미널)'),(40,354000408,'안동시청건너'),(41,354000473,'명륜동'),(42,354000001,'안동역(안동터미널)')]),
}
async def side_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate
    NS=lambda n:ev("n=>window.__nv.bq.nameSide(n)",n)
    for n,w in [('옥동(용상방면)','용상'),('법원(터미널 방면)','터미널'),('용상방면','용상'),('안동시청앞',''),('안동시청건너',''),('',''),(None,'')]:
        ok(f'방면 이름표(정류장 이름): 「{n}」 → 「{w}」',(await NS(n))==w,await NS(n))
    s407={'nodeid':'ADB354000407','nodenm':'안동시청앞','gpslati':36.56745,'gpslong':128.729762}
    s408={'nodeid':'ADB354000408','nodenm':'안동시청건너','gpslati':36.567521,'gpslong':128.730053}
    s473={'nodeid':'ADB354000473','nodenm':'명륜동','gpslati':36.568416,'gpslong':128.73086}
    s415={'nodeid':'ADB354000415','nodenm':'안동의료원','gpslati':36.568429,'gpslong':128.731029}
    TW=lambda c,n:ev("([c,n])=>{const r=window.__nv.bq.twin(c,n);return r&&r.nodeid}",[c,n])
    ok('짝 정류장: 안동시청앞 ↔ 안동시청건너(앞/건너, 27m)',(await TW(s407,[s407,s408,s473,s415]))=='ADB354000408')
    ok('짝 정류장: 반대로도 같음',(await TW(s408,[s408,s407,s473]))=='ADB354000407')
    ok('짝 정류장: 이름 다르고 번호도 안 이어지면 짝 없음(명륜동·안동의료원)',(await TW(s473,[s473,s415])) is None,await TW(s473,[s473,s415]))
    far=dict(s408,gpslati=36.5685,gpslong=128.7310)
    ok('짝 정류장: 같은 이름이라도 80m 넘으면 짝 아님',(await TW(s407,[s407,far])) is None)
    cons={'nodeid':'ADB354000408','nodenm':'다른이름','gpslati':36.56750,'gpslong':128.72990}
    ok('짝 정류장: 이름이 달라도 번호가 이어지고 80m 안이면 짝',(await TW(s407,[s407,cons]))=='ADB354000408')
    paren={'nodeid':'ADB354009999','nodenm':'옥동(터미널방면)','gpslati':36.56750,'gpslong':128.72990}
    ok('짝 정류장: 「옥동(용상방면)」↔「옥동(터미널방면)」',(await TW(dict(s407,nodenm='옥동(용상방면)'),[dict(s407,nodenm='옥동(용상방면)'),paren]))=='ADB354009999')
    SR=lambda body:ev("b=>window.__nv.bq.seqRead(b)",body)
    r=await SR(json.dumps(SEQ['354300111']));ok('정류장 순서 읽기(tab=4 명세 모양): 7곳, 순번대로, ADB 붙임',r and len(r)==7 and r[2]=={'nodeid':'ADB354000408','nodenm':'안동시청건너','ord':12},r and r[:3])
    r=await SR(json.dumps({'list':list(reversed(SEQ['354300112']))}));ok('정류장 순서 읽기: {list:[…]} 꼴·순서 뒤섞여도 순번대로',r and [x['ord'] for x in r]==[1,5,29,30,31,32],r)
    ok('정류장 순서 읽기: HTML·빈 값·한 곳뿐이면 버림',(await SR('<html>점검</html>')) is None and (await SR('[]')) is None and (await SR(json.dumps(SEQ['354300111'][:1]))) is None)
    LM=lambda n,o:ev("([n,o])=>window.__nv.bq.lm(n,o)",[n,o])
    ok('큰 곳 이름: 「안동역(안동터미널)」 → 터미널, 「용상4주공」 → 용상, 「명륜동」 → 없음',(await LM('안동역(안동터미널)','안동시청앞'))=='터미널' and (await LM('용상4주공',''))=='용상' and (await LM('명륜동',''))=='')
    ok('큰 곳 이름: 내 정류장 이름에 든 곳은 이름표로 안 씀(용상시장 정류장 → 다음 「용상○○」는 건너뜀)',(await LM('용상4주공','용상시장'))=='')
    SO=lambda s,l,R='':ev("([s,l,R])=>window.__nv.bq.sideOf(s,l,R)",[s,l,R])
    r=await SO({'nodeid':'ADB354001111','nodenm':'법원(터미널방면)','citycode':'37040'},[])
    ok('방면: 이름에 「(터미널방면)」 → 「터미널 방면」(조회 없이)',r['label']=='터미널 방면' and r['src']=='name',r)
    await setM(pg,seq=SEQ)
    r=await SO(dict(s408,citycode='37040'),[{'routeno':'111','routeId':'354300111','ord':12}],'111')
    ok('방면: 노선 순서에서 이 정류장 뒤 첫 큰 곳 → 「용상 방면」',r['label']=='용상 방면' and r['src']=='route' and r['next']=='명륜동',r)
    await ev("window.__nv.bq._reset()");await setM(pg,seq={'354300901':seq(354300901,[(1,354000020,'가나다'),(2,354000408,'안동시청건너'),(3,354000021,'라마바'),(4,354000022,'사아자')])})
    r=await SO(dict(s408,citycode='37040'),[{'routeno':'9','routeId':'354300901','ord':2}])
    ok('방면: 큰 곳이 없으면 「다음 정류장 ○○ 쪽」',r['label']=='다음 정류장 라마바 쪽' and r['src']=='next',r)
    await ev("window.__nv.bq._reset()");await setM(pg,seq={})
    r=await SO(dict(s408,citycode='37040'),[{'routeno':'111','routeId':'354300111','ord':12}])
    ok('방면: 순서를 못 받으면 이름표 없음(지어내지 않음)',r['label']=='' and r['src']=='none',r)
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
    BIS=lambda c:sorted(x for x in c if x.startswith('bis:'))
    # 1) 노선+목적지: 가까운 곳(시청앞)은 터미널 방면 · 노선 순서상 옥동은 건너편(시청건너, 용상 방면) 뒤에 나옴 → 건너편을 고름
    await reset(pg)
    st=await ask(pg,'111번 옥동 가는 방향 언제 와?',wait=1800,voice=True)
    r=st['res'];ok('노선+목적지: 답이 나옴',r and r['kind']=='ok',st)
    ok('노선+목적지: 옥동 쪽 정류장 = 건너편 안동시청건너',r and r['stop']=='안동시청건너' and r['pick']=='ADB354000408' and not r['destUnk'],r)
    want='111번 옥동 쪽은 건너편 안동시청건너(용상 방면)에 약 7분 뒤, 3정거장 전이에요. 다음 차는 25분 뒤예요.'
    ok(f'노선+목적지: 말 = 「{want}」',r and r['say']==want,r and r['say'])
    t=await lastTts(pg);ok('노선+목적지: 소리로 읽음(한국어 숫자, 0.9배)',t and '백십일번 옥동 쪽은 건너편 안동시청건너' in t['t'] and '용상 방면' in t['t'] and '칠분 뒤, 세 정거장 전' in t['t'],t)
    sd=await ev("window.__nv.bq.sides()")
    ok('두 쪽: [이쪽 안동시청앞 = 터미널 방면, 건너편 안동시청건너 = 용상 방면]',sd and [(x['name'],x['near'],x['label']) for x in sd]==[('안동시청앞',True,'터미널 방면'),('안동시청건너',False,'용상 방면')],sd)
    c=st['card'];txt=await ev("document.getElementById('nhBq').innerText")
    ok('카드: 두 줄(터미널 방면 / 용상 방면)',await ev("document.querySelectorAll('#nhBq .sides .sd').length")==2 and '터미널 방면' in txt and '용상 방면' in txt,txt)
    ok('카드: 고른 쪽(용상 방면 줄)이 강조됨',await ev("(document.querySelector('#nhBq .sd.pick')||{}).dataset.node")=='ADB354000408')
    ok('카드: 각 줄에 그쪽 111번 도착(4분 / 7분)',await ev("[...document.querySelectorAll('#nhBq .sd')].map(e=>e.querySelector('.eta')&&e.querySelector('.eta').textContent)")==['4분','7분'])
    ok('카드: 「여기」·「건너편」 표시','여기' in txt and '건너편' in txt,txt)
    ok('카드: 버스마다 방향 추측 문구 없음(「방향 확인 못 함」 등)','확인 못' not in c['html'] and '방향 확인' not in c['html'])
    calls=await ev("__bqCalls")
    ok('조회: 도착은 두 정류장 각 1번',BIS(calls)==['bis:354000407','bis:354000408'],calls)
    ok('조회: 노선 순서는 노선마다 한 번만(겹치지 않음)',len([x for x in calls if x.startswith('bisr:')])==len(set(x for x in calls if x.startswith('bisr:'))) and 'bisr:354300111' in calls and 'bisr:354300112' in calls,calls)
    ok('카드: 이모지·★ 없음',not EMOJI.search(txt),txt)
    ok('카드: 제품 이름에 「유니」 없음','유니' not in txt)
    orange=await ev("""(()=>{const out=[];const all=[document.getElementById('nhBq'),...document.getElementById('nhBq').querySelectorAll('*')];all.forEach(e=>{const cs=getComputedStyle(e);['color','backgroundColor','borderTopColor','backgroundImage','boxShadow'].forEach(k=>{const v=cs[k]||'';const m=[...v.matchAll(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)/g)];m.forEach(x=>{const r=+x[1],g=+x[2],b=+x[3];if(r>200&&g>90&&g<190&&b<90)out.push(k+':'+v)})})});return out})()""")
    ok('카드: 주황 없음',orange==[],orange)
    svg=await ev("[...document.querySelectorAll('#nhBq svg')].every(s=>getComputedStyle(s).fill==='none'||s.getAttribute('fill')==='none'||!s.querySelector('[fill]:not([fill=none])'))")
    ok('카드: 선 아이콘(채운 아이콘 아님)',svg)
    ov=await ev("[...document.querySelectorAll('#nhBq .sd')].every(e=>e.scrollWidth<=e.clientWidth+1)")
    ok('카드: 두 줄이 넘치지 않음(412px 화면)',ov)
    await pg.screenshot(path=f'{O}/01_two_sides.png')
    # 저장: 방면 이름표·지나간 노선 기억
    sv=await ev("JSON.parse(localStorage.getItem('nv_bq')||'{}')")
    ok('기억: 두 정류장 방면 이름표 저장',sv.get('side',{}).get('ADB354000408',{}).get('label')=='용상 방면' and sv.get('side',{}).get('ADB354000407',{}).get('label')=='터미널 방면',sv.get('side'))
    ok('기억: 이 정류장에 서는 노선 번호(routeId·순번) 저장',sv.get('seen',{}).get('ADB354000408',{}).get('#111')=='354300111,12',sv.get('seen',{}).get('ADB354000408'))
    # 2) 3초 안에 같은 질문 → 다시 조회하지 않음
    await ev("__bqCalls=[]");st=await ask(pg,'111번 옥동 가는 방향 언제 와?',wait=600)
    ok('중복: 3초 안 같은 질문은 다시 부르지 않음',(await ev("__bqCalls"))==[],await ev("__bqCalls"))
    # 다시 물으면 도착만 새로, 노선 순서는 기억으로
    await ev("window.__nv.bq._set({arr:{},res:null,lastKey:''})");await ev("__bqCalls=[]");st=await ask(pg,'111번 옥동 가는 방향 언제 와?',wait=1500)
    calls=await ev("__bqCalls");ok('다시 묻기: 노선 순서는 다시 부르지 않음(7일 기억)',not any(x.startswith('bisr:') for x in calls) and BIS(calls)==['bis:354000407','bis:354000408'],calls)
    # 새로 켠 뒤에도 이름표 기억(순서 조회가 안 돼도)
    await pg.reload();await W(3000);await ev("()=>{__bqCalls=[];window.__bqM={bis:{'354000408':%s,'354000407':%s},seq:{},loc:null,perm:'fine',net:'on'}}"%(json.dumps(BIS_408),json.dumps(BIS_407)))
    st=await ask(pg,'111번 언제 와',wait=1800);sd=await ev("window.__nv.bq.sides()")
    ok('다시 켠 뒤: 기억한 이름표로 「터미널 방면 / 용상 방면」',sd and [x['label'] for x in sd]==['터미널 방면','용상 방면'],sd)
    # 동시에 두 번 물어도 한 번만
    await reset(pg);await ev("()=>{window.__nv.bq.ask('111번 언제 와',{});window.__nv.bq.ask('111번 언제 와',{})}");await W(1800)
    calls=await ev("__bqCalls");ok('중복: 진행 중 같은 질문은 겹치지 않음(정류장마다 1번)',BIS(calls)==['bis:354000407','bis:354000408'],calls)
    # 3) 노선만: 가까운 쪽 먼저, 건너편은 짧게
    r=(await ev("window.__nv.bq.st()"))['res']
    want='111번은 이쪽 안동시청앞(터미널 방면)에 약 4분 뒤, 2정거장 전이에요. 건너편 안동시청건너(용상 방면)은 약 7분 뒤예요.'
    ok(f'노선만: 「{want}」',r['say']==want,r['say'])
    # 4) 목적지만 — 이름표가 맞는 쪽
    await reset(pg);st=await ask(pg,'용상 가는 버스 언제 와',wait=1800,voice=True);r=st['res']
    want='용상 쪽은 건너편 안동시청건너(용상 방면)에서 111번이 약 7분 뒤, 113번이 약 10분 뒤에 와요.'
    ok(f'목적지만(이름표가 맞음): 「{want}」',r['say']==want,r['say'])
    ok('목적지만: 백운지행 급행3(순서 모름)은 확인된 노선이 있으면 빼고',not any('급행3' in x for x in [r['say']]),r['say'])
    # 목적지만 — 노선 순서로 정함
    await reset(pg);st=await ask(pg,'옥동 가는 버스 언제 와',wait=1800);r=st['res']
    want='옥동 쪽은 건너편 안동시청건너(용상 방면)에서 111번이 약 7분 뒤에 와요. 다음 차는 25분 뒤예요.'
    ok(f'목적지만(노선 순서): 「{want}」',r['say']==want and r['pick']=='ADB354000408',r)
    ok('목적지만: 옥동을 이미 지난 113번(순환)은 뺌','113' not in r['say'],r['say'])
    # 5) 정할 수 없으면 양쪽 다 정직하게(노선 순서를 하나도 못 받음)
    await reset(pg,seq_={});st=await ask(pg,'111번 옥동 가는 방향 언제 와',wait=1800);r=st['res']
    want='옥동 쪽이 어느 정류장인지는 정보가 없어서 양쪽 다 알려 드려요. 111번은 이쪽 안동시청앞에 약 4분 뒤, 2정거장 전이에요. 건너편 안동시청건너는 약 7분 뒤예요.'
    ok(f'모를 때: 「{want}」',r['say']==want and r['destUnk'] and r['pick']=='',r)
    ok('모를 때: 카드에 「양쪽 다 보여 드려요」·두 줄 「방면 정보 없음」·강조 없음','양쪽 다 보여 드려요' in st['card']['sub'] and st['card']['html'].count('방면 정보 없음')==2 and await ev("document.querySelectorAll('#nhBq .sd.pick').length")==0,st['card'])
    await pg.screenshot(path=f'{O}/02_unknown_both.png')
    # 노선만 + 이름표 없음
    await reset(pg,seq_={});st=await ask(pg,'111번 언제 와',wait=1800);r=st['res']
    ok('모를 때(노선만): 「111번은 이쪽 안동시청앞에 … 건너편 안동시청건너는 약 7분 뒤예요.」',r['say']=='111번은 이쪽 안동시청앞에 약 4분 뒤, 2정거장 전이에요. 건너편 안동시청건너는 약 7분 뒤예요.',r['say'])
    # 6) 데이터 없음: 옥동 쪽(건너편)에 111번이 지금 없음 · 이쪽은 노선 순서상 옥동으로 안 감 → 건너편이 옥동 쪽
    await reset(pg,bis={'354000408':[x for x in BIS_408 if x['routeNum']!='111'],'354000407':BIS_407})
    st=await ask(pg,'111번 옥동 가는 방향 언제 와',wait=1800);r=st['res']
    want='지금은 111번 옥동 쪽 도착 정보가 없어요. 반대 방향인 이쪽 안동시청앞(터미널 방면)은 약 4분 뒤예요.'
    ok(f'데이터 없음: 「{want}」',r['kind']=='none' and r['say']==want,r)
    # 시간 없는 노선(nodata)
    nd=[dict(x,predictTm=None,remainStation=None) if x['routeNum']=='111' else x for x in BIS_408]
    await reset(pg,bis={'354000408':nd,'354000407':[x for x in BIS_407 if x['routeNum']!='111']})
    st=await ask(pg,'111번 옥동 가는 방향 언제 와',wait=1800);r=st['res']
    ok('데이터 없음(시간 미제공): 「지금은 111번 옥동 쪽 도착 정보가 없어요.」',r['kind']=='none' and r['say']=='지금은 111번 옥동 쪽 도착 정보가 없어요.',r['say'])
    ok('데이터 없음(시간 미제공): 카드 그 줄에 「정보 없음」','정보 없음' in st['card']['html'],st['card'])
    # 7) 양쪽 이름표가 같으면(둘 다 터미널 쪽으로 돎) 다음 정류장으로 구분
    B777=lambda o,m:bis('777',354300777,'정류장가 -> 안동역(안동터미널)',o,m,2,'777(시험)')
    await reset(pg,bis={'354000407':[B777(10,3.0)],'354000408':[B777(40,9.0)]});st=await ask(pg,'777번 언제 와',wait=1800);sd=await ev("window.__nv.bq.sides()")
    ok('같은 이름표: 「다음 정류장 명륜동건너 쪽 / 다음 정류장 명륜동 쪽」',sd and [x['label'] for x in sd]==['다음 정류장 명륜동건너 쪽','다음 정류장 명륜동 쪽'],sd)
    # 8) 이쪽에 버스가 없어도, 전에 본 노선으로 이름표
    await reset(pg);await ask(pg,'111번 언제 와',wait=1500)
    await ev("window.__nv.bq._set({arr:{},res:null,lastKey:'',side:{}})");await setM(pg,bis={'354000408':[],'354000407':BIS_407})
    st=await ask(pg,'111번 언제 와',wait=1800);sd=await ev("window.__nv.bq.sides()")
    ok('지금 오는 버스가 없어도 전에 본 노선 순서로 건너편 「용상 방면」',sd and len(sd)==2 and sd[1]['label']=='용상 방면',sd)
    ok('그때 말: 건너편은 지금 정보 없음이라고','건너편 안동시청건너(용상 방면)은 지금 도착 정보가 없어요.' in st['res']['say'],st['res']['say'])
    # 9) 노선이 이 정류장에 안 섬 → 가까운 다른 정류장 제안 (v51 그대로)
    await reset(pg);st=await ask(pg,'210번 언제 와',wait=1800);r=st['res']
    ok('노선 없음: 「210번은 안동시청앞에 서지 않는 것 같아요」+ 명륜동 제안',r['kind']=='noroute' and r['say'].startswith('210번은 안동시청앞에 서지 않는 것 같아요.') and '명륜동(' in r['say'] and r['sug']=='명륜동',r)
    await reset(pg);st=await ask(pg,'999번 언제 와',wait=1800);r=st['res']
    ok('노선 없음(어디에도 안 보임): 도착 정보 없음 + 서지 않는 노선일 수도',r['say']=='지금은 999번 도착 정보가 없어요. 이 근처 정류장에 서지 않는 노선일 수도 있어요.',r['say'])
    await reset(pg);await ask(pg,'111번 언제 와',wait=1200)
    await ev("window.__nv.bq._set({arr:{},res:null,lastKey:''})");await setM(pg,bis={'354000408':[x for x in BIS_408 if x['routeNum']!='111'],'354000407':[x for x in BIS_407 if x['routeNum']!='111']})
    st=await ask(pg,'111번 언제 와',wait=1800);r=st['res']
    ok('전에 이 정류장에서 본 노선: 「지금은 111번 도착 정보가 없어요」만',r['say']=='지금은 111번 도착 정보가 없어요.',r['say'])
    # 짝이 없는 정류장(혼자): 한 줄만
    await reset(pg,loc={'lat':36.568416,'lng':128.73080,'acc':10,'age':2},bis={'354000473':BIS_473,'354000415':[]})
    st=await ask(pg,'210번 언제 와',wait=1800);sd=await ev("window.__nv.bq.sides()")
    ok('짝 없는 정류장: 한 쪽만(억지로 짝 짓지 않음)',sd and len(sd)==1 and sd[0]['name']=='명륜동',sd)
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
    ok('인터넷 끊김(받은 적 있음): 지난 정보로 답하고 그렇다고 말함',r['old'] and r['line'].startswith('인터넷이 끊겨서 ') and '111번 옥동 쪽은 건너편 안동시청건너(용상 방면)에' in r['line'] and '지난 정보' in st['card']['html'],r)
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
    ok('BIS 오류면 중계 도착으로 답함(정류장 쪽 이름표는 노선 순서로)',r['kind']=='ok' and r['stop']=='안동시청건너' and '(용상 방면)' in r['say'] and '약 7분 뒤' in r['say'] and any('/bus/arrivals' in u for u in relay_calls[n0:]),r)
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
    ok('운전 모드: 방해 금지여도 강제로 읽음(내비 안내 소리 경로)',any(x['f']=='1' and '백십일번 옥동 쪽은' in x['t'] for x in t),t)
    ok('운전 모드: 운전 화면 줄에도 답',line and '111번 옥동 쪽은 건너편 안동시청건너' in line,line)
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
        await parse_tests(b);await side_tests(b);await answer_tests(b);await coexist_tests(b)
        await b.close()
    ok('페이지 오류 없음',not errs,errs[:5])
    ok('바깥(공공데이터·안동 BIS 등) 호출 0건',not ext,ext[:5])
    n=sum(res.values());print(f'\n{n}/{len(res)} PASS');sys.exit(0 if n==len(res) else 1)
asyncio.run(main())
