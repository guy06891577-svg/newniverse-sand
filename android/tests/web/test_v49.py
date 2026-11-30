# v49-test: 버스 안정화(목업 중계 서버만 · 실제 API 호출 없음) · 한국어 읽기 · 전원 창 결과 구분 · 운전 모드 알림 접근 안내
import asyncio,json,os,re,sys
from playwright.async_api import async_playwright
MOCK=open('/workspace/nvtmp/mock30_js.txt').read()
CTL=open('/workspace/nvtmp/v41/ctlmock.js').read()
SPEECH=open('/workspace/nvtmp/v41/speechmock.js').read()
U='http://localhost:18431/index.html?lite=0&native=1'
RELAY='newniverse-bus.guy0689.workers.dev'
O='/workspace/nvtmp/v49-shots';os.makedirs(O,exist_ok=True)
res={};errs=[];ext=[]
def ok(k,v,extra=None):
    res[k]=bool(v);print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:300]),flush=True)
R={'mode':'ok','stops':0,'arr':0}
STOPS={'ok':True,'mode':'bus','source':'tago','stops':[{'id':'ADB354000408','name':'안동시청건너','no':'540405','city':'37040','lat':36.567521,'lng':128.730053,'d':30}],'nearest':None}
ARR={'ok':True,'mode':'bus','source':'andong-bis','stale':False,'buses':[{'route':'0','type':'일반버스','state':'live','sec':300,'stops':3,'dir':'안동역'},{'route':'11','type':'좌석버스','state':'soon','sec':70,'stops':1,'dir':''}]}
async def relay(route):
    url=route.request.url;kind='stops' if '/bus/stops' in url else 'arr' if '/bus/arrivals' in url else 'other'
    if kind in R:R[kind]+=1
    m=R['mode']
    if kind=='other':return await route.fulfill(status=200,content_type='application/json',body=json.dumps({'ok':False,'error':'mock'}))
    if m=='abort':return await route.abort('internetdisconnected')
    if m=='hang':   # 처리기를 막지 않게 따로 15초 뒤 답함
        async def late():
            await asyncio.sleep(15)
            try:await route.fulfill(status=200,content_type='application/json',body=json.dumps(STOPS if kind=='stops' else ARR))
            except Exception:pass
        asyncio.get_event_loop().create_task(late());return
    if m=='empty':return await route.fulfill(status=200,body='')
    if m=='html':return await route.fulfill(status=200,content_type='text/html',body='<html><body>와이파이 로그인</body></html>')
    if m=='fmt':return await route.fulfill(status=200,content_type='application/json',body=json.dumps({'ok':True,'foo':1}))
    if m=='weird':
        b=STOPS if kind=='stops' else {'ok':True,'source':'tago','buses':[None,{'route':None},{'route':'7','sec':'abc','state':'live'},{'route':'3','sec':-5,'stops':'x'}]}
        return await route.fulfill(status=200,content_type='application/json',body=json.dumps(b))
    if m=='rate':return await route.fulfill(status=429,content_type='application/json',body=json.dumps({'ok':False,'error':'rate','message':'잠시 후 다시 시도해 주세요'}))
    if m=='500':return await route.fulfill(status=500,content_type='application/json',body=json.dumps({'ok':False,'error':'server','message':'중계 서버 오류'}))
    return await route.fulfill(status=200,content_type='application/json',body=json.dumps(STOPS if kind=='stops' else ARR))
async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):return await route.continue_()
    if RELAY in u:return await relay(route)
    ext.append(u);return await route.abort()   # 실제 바깥 API(공공데이터 등)는 절대 부르지 않음
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F]')
ORANGE="""(sel)=>{const el=document.querySelector(sel);if(!el)return ['missing'];const bad=[];const all=[el,...el.querySelectorAll('*')];
 all.forEach(n=>{const cs=getComputedStyle(n);[cs.color,cs.backgroundColor,cs.borderTopColor].forEach(c=>{
  [...String(c).matchAll(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)(?:,\\s*([\\d.]+))?\\)/g)].forEach(x=>{const r=+x[1],g=+x[2],b=+x[3],a=x[4]==null?1:+x[4];if(a>.1&&r>200&&g>80&&g<215&&b<130&&r-b>90)bad.push((n.className||n.id)+':'+c)})})});return bad}"""
async def mk(b,pre=None,sess=None,keep=False):
    ctx=await b.new_context(viewport={'width':412,'height':915},device_scale_factor=2,is_mobile=True,has_touch=True,timezone_id='Asia/Seoul',locale='ko-KR')
    await ctx.route('**/*',guard)
    await ctx.add_init_script(MOCK);await ctx.add_init_script(SPEECH);await ctx.add_init_script(CTL)
    ss={'MPERM':'fine'};ss.update(sess or {})
    await ctx.add_init_script("(()=>{const o="+json.dumps(ss)+";for(const k in o){if(o[k]===null)sessionStorage.removeItem(k);else if(sessionStorage.getItem('__fixed_'+k)==null)sessionStorage.setItem(k,o[k])}})();")
    await ctx.add_init_script("""(()=>{const t=setInterval(()=>{if(window.NVNative&&!NVNative.__v49){NVNative.__v49=1;window.__ttsCalls=[];window.__opened=window.__opened||[];
      NVNative.ttsSpeak=(t,f)=>{__ttsCalls.push({t,f});return 'ok'};NVNative.ttsStop=()=>{};NVNative.ttsState=()=>'ready';
      NVNative.appInfo=p=>{window.__info=p;__opened.push('appInfo:'+p)};
      NVNative.busNet=()=>window.__net||'on';
      window.__drive=window.__drive||{phone:false,sms:true,notif:false,contacts:true,nav:['kakao'],music:true,msgs:[]};
      NVNative.driveState=()=>JSON.stringify(window.__drive);NVNative.driveMsgs=()=>JSON.stringify(window.__drive.msgs||[]);NVNative.driveMode=()=>'wait';
      NVNative.notifOpenAccess=()=>{__opened.push('notifAccess')};
      window.__pwr=window.__pwr||{avail:true,enabled:true,open:'refused'};
      NVNative.pwrAvail=()=>!!__pwr.avail;NVNative.pwrEnabled=()=>!!__pwr.enabled;NVNative.pwrOpen=()=>{__opened.push('pwrOpen:'+__pwr.open);return __pwr.open};NVNative.pwrSettings=()=>{__opened.push('pwrSettings')};
    }},5);setTimeout(()=>clearInterval(t),6000)})();""")
    pg=await ctx.new_page();pg.on('pageerror',lambda e:errs.append(str(e)))
    await pg.goto(U)
    base=await pg.evaluate("JSON.parse(NVNative.getApps()).map(a=>[a.pkg,a.label])")
    sj={'nh':True,'bus':True,'busDemo':False,'driveOk':1,'pwr':True}
    if pre:sj.update(pre)
    await pg.evaluate(f"localStorage.clear();localStorage.setItem('MOCKAPPS',{json.dumps(json.dumps(base))});localStorage.setItem('nv_sand18',JSON.stringify({json.dumps(sj)}))")
    await pg.goto(U);await pg.wait_for_timeout(3500)
    return ctx,pg
async def cyc(pg,force=True,wait=900):
    await pg.evaluate(f"window.__nv.bus._set({{lastTry:0}});window.__nv.bus.cycle({'true' if force else ''});0");await pg.wait_for_timeout(wait)
async def st(pg):return await pg.evaluate("window.__nv.bus.st()")

async def bus_tests(b):
    R['mode']='ok'
    ctx,pg=await mk(b);ev=pg.evaluate;W=pg.wait_for_timeout
    s=await st(pg);ok('정상: 가까운 정류장 + 도착 2개',s['st']=='near' and s['stop']=='안동시청건너' and len(s['arr'])==2,s)
    ok('정상: 지난 정보 아님',not s['old'] and s['err']=='')
    c=await ev("JSON.parse(localStorage.getItem('nv_bus')||'null')");ok('마지막 성공 정보 저장',c and c.get('last') and c['last']['stop']['nodeid']=='ADB354000408')
    await ev("window.__nv.nh.busAsk()");await W(1200)
    s=await st(pg);ok('「버스」 하면 카드가 보임',s['shown'] and '실시간' in s['html'],s.get('html','')[:200])
    await pg.screenshot(path=f'{O}/bus_live.png')
    # 네트워크 끊김
    R['mode']='abort';await cyc(pg)
    s=await st(pg);ok('끊김: 앱 안 멈추고 마지막 정보 유지',s['st']=='near' and len(s['arr'])==2 and s['old'],s)
    ok('끊김: 쉬운 안내',('인터넷' in s['err']),s['err'])
    ok('끊김: 「지난 정보」 + 몇 초/분 전 표시 + 다시 확인 단추','지난 정보' in s['html'] and 'class="rt"' in s['html'] and re.search('(방금|초 전|분 전)',s['html']),s['html'][:400])
    ok('끊김: 20초 뒤 다시 시도 예약',s['tm'] and s['nextMs']==20000 and s['fail']==1,s)
    await pg.screenshot(path=f'{O}/bus_offline_last.png')
    # 시간 초과 (중계가 15초 동안 답 없음 → 12초에 끊음)
    R['mode']='hang';await cyc(pg,wait=500)
    s=await st(pg);ok('시간 초과: 기다리는 동안 조회 중',s['busy'])
    await W(13000);s=await st(pg)
    ok('시간 초과: 12초에 끊고 멈추지 않음',not s['busy'] and s['code']=='timeout' and s['old'],s)
    ok('시간 초과: 다음은 40초 뒤(점점 길게)',s['nextMs']==40000,s['nextMs'])
    for m,code,word in [('empty','fmt','와이파이'),('html','fmt','와이파이'),('fmt','fmt','읽지 못했어요'),('500','server','중계 서버'),('rate','rate','잠시 후')]:
        R['mode']=m;await cyc(pg);s=await st(pg)
        ok(f'{m}: 멈추지 않고 안내({code})',s['code']==code and word in s['err'] and not s['busy'] and s['tm'],{k:s[k] for k in('code','err','busy','tm','nextMs')})
    s=await st(pg);ok('한도(429): 2분 넘게 쉬었다 다시',s['nextMs']>=120000,s['nextMs'])
    R['mode']='weird';await cyc(pg);s=await st(pg)
    ok('이상한 항목: 버리고 7·3번은 「정보 없음」으로',s['st']=='near' and not s['err'] and any(x.startswith('7:') for x in s['arr']) and all('NaN' not in x and 'undefined' not in x for x in s['arr']),s['arr'])
    # 성공하면 실패 횟수 초기화
    R['mode']='ok';await cyc(pg);s=await st(pg)
    ok('다시 성공: 실패 횟수 0 · 30초 주기',s['fail']==0 and s['nextMs']==30000 and not s['old'],s)
    # 중복 요청 방지
    a0=R['arr'];await ev("window.__nv.bus._set({lastTry:0});for(let i=0;i<5;i++)window.__nv.bus.cycle();window.__nv.bus.cycle(true);window.__nv.bus.cycle(true)");await W(1500)
    ok('겹친 조회 7번 → 실제 요청 1번',R['arr']-a0==1,R['arr']-a0)
    a0=R['arr'];await ev("window.__nv.bus.cycle()");await W(800)
    ok('15초 안에 다시 부르면 요청 안 함',R['arr']-a0==0)
    # 멈춘 조회 되살리기
    a0=R['arr'];await ev("window.__nv.bus._set({busy:true,busyAt:Date.now()-60000,lastTry:0});window.__nv.bus.cycle(true)");await W(900)
    s=await st(pg);ok('45초 넘게 멈춘 조회는 버리고 새로',R['arr']-a0==1 and not s['busy'])
    # 예외
    await ev("window.__nv.bus._set({_throw:true})");await cyc(pg);s=await st(pg)
    ok('코드 오류가 나도 다음 조회 예약',s['code']=='bug' and s['tm'] and not s['busy'],s)
    # 다시 확인 단추
    R['mode']='abort';await cyc(pg);R['mode']='ok';await ev("window.__nv.bus._set({lastTry:0});window.__nv.nh.busAsk()");await W(1200)
    await ev("window.__nv.bus._set({lastTry:0});document.querySelector('#bus .rt')&&document.querySelector('#bus .rt').click()");await W(1200)
    s=await st(pg);ok('「다시 확인」 단추 → 새 정보',not s['old'] and s['err']=='' and s['st']=='near',s)
    # 오프라인 → 다시 연결되면 바로
    R['mode']='abort';await ctx.set_offline(True);await ev("window.__net='off'");await cyc(pg);s=await st(pg)   # 끊긴 동안은 요청이 실패함(실제와 같게)
    ok('오프라인: 「인터넷 연결이 없어요」',('인터넷 연결이 없어요' in s['err']) and s['old'],s['err'])
    a0=R['arr'];R['mode']='ok';await ev("window.__net='on'");await ctx.set_offline(False);await W(5000);s=await st(pg)
    ok('다시 연결되면 바로 다시 확인',R['arr']>a0 and not s['old'] and s['err']=='',{'d':R['arr']-a0,'s':s['err']})
    # 지나간 버스 빼기 · 지난 정보로는 알림 안 함
    await ev("window.__nv.bus.setFav('11')");await ev("window.__nv.bus._set({lastNote:''});window.__nv.bus._set({old:true});window.__nv.bus.inject([{routeno:'11',routetp:'좌석버스',arrtime:120,arrprevstationcnt:1,nodata:false}])")
    s=await st(pg);ok('지난 정보로는 「곧 와요」 알림 안 함',s['note']=='',s['note'])
    await ev("window.__nv.bus._set({old:false,at:Date.now()-5*60e3,html:''})");await W(1100);s=await st(pg)
    ok('5분 전 정보에서 이미 지나간 버스는 숨김','11' not in s['shownArr'],s['shownArr'])
    await ev("window.__nv.bus.setFav('')")
    # 백그라운드 → 10분 넘게 지나 돌아옴
    await ev("window.NV_onPause()");s=await st(pg);ok('백그라운드: 조회 멈춤',not s['tm'])
    await ev("window.__nv.bus._set({at:Date.now()-11*60e3,lastTry:0,arr:[{routeno:'0',arrtime:300,nodata:false}]})");R['mode']='abort'
    await ev("window.NV_onResume()");await W(200);s=await st(pg)
    ok('돌아오면 10분 넘은 정보는 바로 지움',len(s['arr'])==0,s['arr'])
    R['mode']='ok';await ev("window.__nv.bus._set({lastTry:0})");await W(25000);s=await st(pg)
    ok('돌아온 뒤 다시 시도해서 새 정보',s['st']=='near' and len(s['arr'])==2 and not s['old'],s)
    o=await ev(ORANGE,'#bus');ok('버스 카드 주황 없음',not o,o)
    html=await ev("document.getElementById('bus').innerText");ok('버스 카드 이모지 없음',not EMOJI.search(html),html)
    ok('제품 문구 뉴니버스만(유니 없음)','유니' not in await ev("document.body.innerText"))
    await ev("window.__nv.bus.enable(false)");await W(300)
    ok('끄면 저장한 정류장·도착 정보 지움',await ev("localStorage.getItem('nv_bus')") is None)
    await ctx.close()
    # 다시 켰을 때(앱 재시작) 저장된 정보로 복구
    R['mode']='ok';ctx,pg=await mk(b);ev=pg.evaluate
    R['mode']='abort';saved=await ev("localStorage.getItem('nv_bus')")
    await pg.reload();await pg.wait_for_timeout(4000);s=await st(pg)
    ok('앱을 다시 열었는데 인터넷이 없어도 마지막 정보(지난 정보) 보임',saved and s['st']=='near' and s['stop']=='안동시청건너' and s['old'],s)
    await ctx.close()
    # 권한 없음: 몰래 끄지 않고 안내 → 누르면 다시 물음
    R['mode']='ok';ctx,pg=await mk(b,sess={'MPERM':'none'});ev=pg.evaluate;W=pg.wait_for_timeout
    s=await st(pg);sb=await ev("JSON.parse(localStorage.getItem('nv_sand18')).bus")
    ok('권한 없음: 기능을 몰래 끄지 않음',sb is True and s['st']=='perm',{'bus':sb,'st':s['st']})
    await ev("window.__nv.nh.busAsk()");await W(900);s=await st(pg)
    ok('권한 없음: 「위치 허락이 필요해요 · 누르면 다시 물어봐요」','위치 허락이 필요해요' in s['html'] and '다시 물어봐요' in s['html'],s['html'][:300])
    await ev("document.getElementById('bus').click()");await W(3500);s=await st(pg)
    ok('누르면 다시 묻고, 허락하면 바로 정류장',s['st']=='near',s['st'])
    await ctx.close()
    ctx,pg=await mk(b,sess={'MPERM':'none'});ev=pg.evaluate;W=pg.wait_for_timeout
    await ev("NVNative.busAskPerm=()=>window.NV_onBusPerm('none');window.__nv.nh.busAsk()");await W(900)
    s=await st(pg);ok('권한 없음(다시 묻지 않음 상태): 카드는 권한 안내',s['st']=='perm',s['st'])
    await ev("document.getElementById('bus').click()");await W(300)
    ok('「다시 묻지 않음」이면 앱 정보(권한) 화면',await ev("window.__info")=='kr.newniverse.launcher')
    await ctx.close()
    # GPS 꺼짐 / 오래된 위치
    ctx,pg=await mk(b,sess={'MLOC':json.dumps({'err':'off'})});ev=pg.evaluate;W=pg.wait_for_timeout
    await ev("window.__nv.nh.busAsk()");await W(900);s=await st(pg)
    ok('GPS 꺼짐: 안내 + 누르면 위치 설정',s['st']=='loc' and s['locErr']=='off' and '위치 설정' in s['html'],s)
    await ev("document.getElementById('bus').click()");await W(300)
    ok('GPS 꺼짐: 위치 설정 열기',await ev("(window.__sys||[]).includes('loc')"))
    await ev("sessionStorage.setItem('MLOC',JSON.stringify({lat:36.5677,lng:128.7304,acc:10,age:3600}))");await cyc(pg);s=await st(pg)
    ok('1시간 지난 위치는 쓰지 않음(엉뚱한 정류장 방지)',s['st']=='loc' and s['locErr']=='old',s)
    await ctx.close()

async def misc_tests(b):
    ctx,pg=await mk(b,pre={'bus':False});ev=pg.evaluate;W=pg.wait_for_timeout
    E=[('음 8.15','음력 팔월 십오일'),('북서풍 3m/s','북서풍 초속 삼 미터'),('2027-09-14(화)','이천이십칠년 구월 십사일 화요일'),('9월 14일(화)~16일(목)','구월 십사일 화요일부터 십육일 목요일까지'),
       ('추석은 내년 9월 15일 수요일이에요. 음력으로 8월 15일이에요.','추석은 내년 구월 십오일 수요일이에요. 음력으로 팔월 십오일이에요.'),
       ('동지는 12월 22일(화) 5시 50분이에요','동지는 십이월 이십이일 화요일 다섯 시 오십분이에요'),('6월 10일','유월 십일'),('오늘 입금은 35만 원, 3건이에요','오늘 입금은 삼십오만 원, 세 건이에요'),
       ('113번이 곧 와요 · 약 5분 · 3정류장 전','백십삼번이 곧 와요, 약 오분, 세 정류장 전'),('인증번호 048213','인증번호 공 사 팔 이 일 삼')]
    bad=[]
    for a,w in E:
        g=await ev("t=>window.__nv.sayKo(t)",a)
        if g!=w:bad.append((a,g,w))
    ok('읽기 문장: 숫자·날짜·기호를 한국어로',not bad,bad)
    await pg.click('#nhQ');await W(150);await pg.keyboard.type('추석 언제야');await W(700);await pg.keyboard.press('Enter');await W(1900)
    card=await ev("(()=>{const e=document.getElementById('nhSm');return e?e.innerText:''})()");calls=await ev("window.__ttsCalls")
    ok('추석: 카드는 숫자 그대로(2027년 9월 15일)','2027년 9월 15일' in card,card[:200])
    ok('추석: 읽기는 한 번에 한국어로(구월 십오일, 괄호·기호 없음)',any('구월 십오일' in c['t'] and not re.search(r'[()~·\d]',c['t']) for c in calls),calls)
    # 전원 창 결과 구분
    for r,word in [('refused','이 폰에서 전원 창을 열 수 없었어요'),('err','전원 창을 여는 중 문제가 생겼어요'),('ok','전원 창을 열었어요')]:
        await ev(f"window.__pwr.open='{r}';window.__nv.nh.pwrDo({{kind:'off',label:'전원 창 열기'}})");await W(700)
        t=await ev("(()=>{const e=document.getElementById('nhPwr');return e?e.innerText:''})()")
        ok(f'전원 창 결과 {r}: 「{word}」',word in t,t)
    await ev("window.__pwr.open='wait';window.__pwr.enabled=true;window.__nv.nh.pwrDo({kind:'off',label:'전원 창 열기'})");await W(3200)
    t=await ev("(()=>{const e=document.getElementById('nhPwr');return e?e.innerText:''})()");ok('전원 창 미연결(wait) → 껐다 켜기 안내',"아직 열지 못했어요" in t,t)
    # 운전 모드: 알림 접근 없음 → 안내 카드 + 열기 단추 + 제한된 설정 안내
    await ev("window.__drive.notif=false;window.__opened=[];window.__ttsCalls=[];window.__nv.nh.drive.start()");await W(700)
    a=await ev("(()=>{const e=document.getElementById('drvAcc');return e?{on:e.classList.contains('on'),t:e.innerText}:null})()")
    ok('운전 모드 켤 때 알림 접근 없으면 안내 카드',a and a['on'] and '알림 접근' in a['t'],a)
    ok('안내 카드: 「제한된 설정 허용」 안내 포함',a and '제한된 설정 허용' in a['t'])
    ok('설정을 몰래 열지 않음',not any(x=='notifAccess' for x in await ev("window.__opened")))
    ok('말로도 안내',any('알림 접근' in c['t'] for c in await ev("window.__ttsCalls")))
    await pg.screenshot(path=f'{O}/drive_notif.png')
    await ev("document.querySelector('#drvAcc [data-a=acc]').click()");await W(200)
    ok('「알림 접근 열기」 → 알림 접근 설정',await ev("window.__opened.includes('notifAccess')"))
    await ev("window.__ttsCalls=[];window.NV_onResume()");await W(700)
    a=await ev("(()=>{const e=document.getElementById('drvAcc');return {on:e.classList.contains('on'),warn:e.classList.contains('warn')}})()")
    ok('돌아왔는데 아직 꺼져 있으면 제한된 설정 안내를 강조',a['on'] and a['warn'] and any('제한된 설정' in c['t'] for c in await ev("window.__ttsCalls")),a)
    await ev("document.querySelector('#drvAcc [data-a=appinfo]').click()");await W(100)
    ok('「앱 정보 열기」 → 뉴니버스 앱 정보',await ev("window.__info")=='kr.newniverse.launcher')
    await ev("window.__drive.notif=true;window.__ttsCalls=[];window.NV_onResume()");await W(700)
    a=await ev("document.getElementById('drvAcc').classList.contains('on')")
    ok('허용하고 돌아오면 카드 사라지고 「이제 읽어 드릴 수 있어요」',not a and any('이제 문자를' in c['t'] for c in await ev("window.__ttsCalls")))
    o=await ev(ORANGE,'#nhDrive');ok('운전 화면 주황 없음',not o,o)
    ok('운전 화면 이모지 없음',not EMOJI.search(await ev("document.getElementById('nhDrive').innerText")))
    await ev("window.__nv.nh.drive.off()");await W(300)
    await ev("window.__drive.notif=true;window.__nv.nh.drive.start()");await W(500)
    ok('알림 접근이 있으면 카드 없음',not await ev("document.getElementById('drvAcc').classList.contains('on')"))
    # 운전 모드 켜짐을 앱(알림 서비스)에 알림 · 앱이 직접 읽으면 화면 쪽은 두 번 읽지 않음
    await ev("window.__nv.nh.drive.off();window.__dset=[];NVNative.driveSet=v=>{__dset.push(v)}");await W(300)
    await ev("window.__nv.nh.drive.start()");await W(500)
    ok('운전 모드 켜면 driveSet(true)',await ev("__dset.includes(true)"),await ev("__dset"))
    await ev("window.__drive.nativeRead=true;window.__drive.msgs=[{key:'m1',pkg:'com.kakao.talk',who:'김민수',text:'지금 출발해',at:5}];window.__ttsCalls=[];window.NV_onNotif&&NV_onNotif()");await W(500)
    t=await ev("__ttsCalls.map(x=>x.t).join('|')")
    ok('앱이 직접 읽으면 화면은 다시 읽지 않음',('출발' not in t),t)
    await ev("window.__drive.nativeRead=false;window.__drive.msgs=[{key:'m2',pkg:'kr.newniverse.sms',who:'엄마',text:'언제 와',at:6}];window.__ttsCalls=[];window.NV_onNotif&&NV_onNotif()");await W(500)
    t=await ev("__ttsCalls.map(x=>x.t).join('|')")
    ok('예전 앱(직접 읽기 없음)이면 화면이 읽음',('언제 와' in t),t)
    await ev("window.__dset=[];window.__nv.nh.drive.off()");await W(300)
    ok('운전 모드 끄면 driveSet(false)',await ev("__dset.includes(false)"),await ev("__dset"))
    await ctx.close()

async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--headless=new','--no-sandbox','--disable-gpu'])
        try:
            await bus_tests(b);await misc_tests(b)
        finally:await b.close()
    real=[e for e in errs if 'favicon' not in e]
    ok('페이지 오류 없음',not real,real[:5])
    ok('바깥 API 호출 0건(공공데이터 포함)',not ext,ext[:5])
    bad=[k for k,v in res.items() if not v];print('RESULT',sum(res.values()),'/',len(res),'fail',bad);return 0 if not bad else 1
if __name__=='__main__':raise SystemExit(asyncio.run(main()))
