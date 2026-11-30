# v50-test: 「버스」는 버스 카드 먼저(뉴니버스 ○○ 앱이 걸리지 않게) · 검색 결과 앱 칸 누르면 실행(한글 자판이 칸을 다시 그려도) · 실행 실패 안내 · 운전 모드 진단 줄
import asyncio,json,os,re,sys
from playwright.async_api import async_playwright
MOCK=open('/workspace/nvtmp/mock30_js.txt').read()
SPEECH=open('/workspace/nvtmp/v41/speechmock.js').read()
U='http://localhost:18431/index.html?lite=0&native=1'
O='/workspace/nvtmp/v50-shots';os.makedirs(O,exist_ok=True)
res={};errs=[];ext=[]
def ok(k,v,extra=None):
    res[k]=bool(v);print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:300]),flush=True)
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F]')
NV=[['kr.newniverse.phone','뉴니버스 전화'],['kr.newniverse.sms','뉴니버스 문자'],['kr.newniverse.memo','뉴니버스 메모'],['kr.newniverse.calc','뉴니버스 계산기']]
async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):return await route.continue_()
    ext.append(u);return await route.abort()
async def mk(b):
    ctx=await b.new_context(viewport={'width':412,'height':915},device_scale_factor=2,is_mobile=True,has_touch=True,timezone_id='Asia/Seoul',locale='ko-KR')
    await ctx.route('**/*',guard)
    await ctx.add_init_script(MOCK);await ctx.add_init_script(SPEECH)
    await ctx.add_init_script("sessionStorage.setItem('MPERM','fine')")
    await ctx.add_init_script("""(()=>{const t=setInterval(()=>{if(window.NVNative&&!NVNative.__v50){NVNative.__v50=1;window.__ttsCalls=[];window.__toasts=[];
      NVNative.ttsSpeak=(t,f)=>{__ttsCalls.push({t,f});return 'ok'};NVNative.ttsStop=()=>{};NVNative.ttsState=()=>'ready';
      window.__drive=window.__drive||{phone:false,sms:true,notif:true,notifLive:true,nativeRead:true,contacts:true,nav:[],music:true,msgs:[],diag:{at:0,why:''},dnd:false};
      NVNative.driveState=()=>JSON.stringify(window.__drive);NVNative.driveMsgs=()=>JSON.stringify(window.__drive.msgs||[]);NVNative.driveMode=()=>'wait';NVNative.driveSet=()=>{};
      window.__lerr='';NVNative.launchErr=()=>window.__lerr;
      const tt=document.getElementById('toast');if(tt)new MutationObserver(()=>{if(tt.textContent)__toasts.push(tt.textContent)}).observe(tt,{childList:true,characterData:true,subtree:true});
    }},5);setTimeout(()=>clearInterval(t),6000)})();""")
    pg=await ctx.new_page();pg.on('pageerror',lambda e:errs.append(str(e)))
    await pg.goto(U)
    base=await pg.evaluate("JSON.parse(NVNative.getApps()).map(a=>[a.pkg,a.label])")
    base=[x for x in base if not x[0].startswith('kr.newniverse.')]+NV
    sj={'nh':True,'bus':True,'busDemo':True,'driveOk':1}
    await pg.evaluate(f"localStorage.clear();localStorage.setItem('MOCKAPPS',{json.dumps(json.dumps(base))});localStorage.setItem('nv_sand18',JSON.stringify({json.dumps(sj)}))")
    await pg.goto(U);await pg.wait_for_timeout(3500)
    return ctx,pg
async def typeq(pg,q,wait=500):
    await pg.evaluate("window.__nv.nh.q('')");await pg.wait_for_timeout(450)
    await pg.tap('#nhQ');await pg.fill('#nhQ','');await pg.keyboard.type(q);await pg.wait_for_timeout(wait)
    return await pg.evaluate("window.__nv.nh.tiles()")

async def search_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate;W=pg.wait_for_timeout
    # 1. 버스 의도 > 앱 검색 (뉴니버스 머리말 빼고 맞춤)
    for q in ['버스','버스 언제 와','버스 정류장','버스 몇 분']:
        m=await ev("q=>window.__nv.nh.match(q)",q)
        nv=[t for t in m['tiles'] if t.startswith('kr.newniverse.')]
        ok(f'「{q}」: 버스 도착 보기가 첫 칸',m['tiles'][:1]==['act:버스 도착 보기'],m)
        ok(f'「{q}」: 뉴니버스 ○○ 앱이 걸리지 않음',not nv,nv)
    m=await ev("window.__nv.nh.match('뉴니버스')")
    ok('「뉴니버스」라고 치면 뉴니버스 앱 4개가 뜸',sorted(t for t in m['tiles'] if t.startswith('kr.newniverse.'))==sorted(x[0] for x in NV),m)
    ok('「뉴니버스」를 글자로 치면 버스 단추는 안 뜸','act:버스 도착 보기' not in m['tiles'],m)
    m=await ev("window.__nv.nh.match('뉴니')");ok('「뉴니」(앞부분)도 뉴니버스 앱',any(t.startswith('kr.newniverse.') for t in m['tiles']),m)
    m=await ev("window.__nv.nh.match('뉴니버스 전화')");ok('「뉴니버스 전화」 → 뉴니버스 전화가 첫 칸',m['tiles'][:1]==['kr.newniverse.phone'],m)
    m=await ev("window.__nv.nh.match('계산기')");ok('「계산기」 → 뉴니버스 계산기도 그대로 찾음','kr.newniverse.calc' in m['tiles'],m)
    m=await ev("window.__nv.nh.match('문자')");ok('「문자」 → 뉴니버스 문자','kr.newniverse.sms' in m['tiles'],m)
    m=await ev("window.__nv.nh.match('ㄴㄴㅂㅅ')");ok('초성 ㄴㄴㅂㅅ → 뉴니버스 앱',any(t.startswith('kr.newniverse.') for t in m['tiles']),m)
    # 2. 글자로 「버스」 치고 멈추면 버스 카드를 바로
    await ev("window.__nv.bus._set&&window.__nv.bus._set({lastTry:0})")
    b0=await ev("window.__nv.nh.state().busUntil")
    t=await typeq(pg,'버스',1500)
    s=await ev("window.__nv.nh.state()")
    ok('글자 「버스」 → 잠깐 뒤 버스 카드를 바로 띄움(검색창 비움)',s['busUntil']>b0 and s['q']=='',s)
    await W(600)
    # 「버스킹」처럼 버스만 뜻하지 않으면 저절로 열지 않음
    b0=await ev("window.__nv.nh.state().busUntil");await typeq(pg,'버스킹',1300);s=await ev("window.__nv.nh.state()")
    ok('「버스킹」은 저절로 버스 카드를 열지 않음',s['busUntil']==b0 and s['q']=='버스킹',s)
    # 3. 말: 버스 / 뉴니버스로 잘못 들음
    for cands,want,auto in [(['버스'],'bus',True),(['뉴니버스 언제 와'],'bus',True),(['뉴니버스 정류장'],'bus',True),(['뉴니버스','버스'],'bus',True),(['뉴니버스'],'mixed',False),(['뉴니버스 전화'],'phone',True)]:
        await ev("window.__nv.nh.q('')");await W(450)
        b0=await ev("window.__nv.nh.state().busUntil");L0=await ev("window.__launched.length")
        await ev("c=>window.__nv.nh.drive.heardAuto(c)",cands);await W(1300)
        s=await ev("window.__nv.nh.state()");L=await ev("window.__launched.slice(arguments[0]||0)") if False else await ev(f"window.__launched.slice({L0})")
        if want=='bus': ok(f'말 {cands} → 버스 카드 바로',s['busUntil']>b0,s)
        elif want=='phone': ok(f'말 {cands} → 뉴니버스 전화 실행',L==['kr.newniverse.phone'] and s['busUntil']==b0,{'L':L,'s':s})
        else:
            tl=await ev("window.__nv.nh.tiles()")
            ok('말 「뉴니버스」만 → 버스 단추를 앞에 두고 앱도 보여 줌(저절로 열지 않음)',tl[:1]==['act:버스 도착 보기'] and any(x.startswith('kr.newniverse.') for x in tl) and s['busUntil']==b0 and not L,{'tl':tl,'L':L})
    await ev("window.__nv.nh.q('')");await W(450)
    await ctx.close()

async def tap_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate;W=pg.wait_for_timeout
    # 4. 검색 결과 앱 칸 탭 → 실행
    for q,pkg in [('전화','kr.newniverse.phone'),('뉴니버스 문자','kr.newniverse.sms'),('계산기','kr.newniverse.calc')]:
        await typeq(pg,q,600);await ev("window.__launched.length=0")
        await pg.tap(f'#nhRes .nht[data-k^="{pkg}/"]');await W(900)
        L=await ev("window.__launched");ok(f'「{q}」 결과의 {pkg} 칸 탭 → 실행(한 번만)',L==[pkg],L)
    # 한글 자판: 누르는 사이 글자 마무리(input) → 칸이 다시 그려져도 실행
    await typeq(pg,'뉴니버스',600);await ev("window.__launched.length=0")
    box=await ev("(()=>{const b=document.querySelector('#nhRes .nht[data-k^=\"kr.newniverse.memo/\"]');const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()")
    same=await ev("""([x,y])=>{const g=document.querySelector('#nhRes .grid');const b0=document.elementFromPoint(x,y).closest('.nht');
      const o={bubbles:true,cancelable:true,clientX:x,clientY:y,pointerId:7,pointerType:'touch',isPrimary:true};
      b0.dispatchEvent(new PointerEvent('pointerdown',o));
      const q=document.getElementById('nhQ');q.dispatchEvent(new InputEvent('input',{bubbles:true,inputType:'insertCompositionText'}));   // 한글 마무리
      const b1=document.elementFromPoint(x,y).closest('.nht');b1.dispatchEvent(new PointerEvent('pointerup',o));b1.dispatchEvent(new MouseEvent('click',{bubbles:true,cancelable:true,clientX:x,clientY:y}));
      return b0===b1}""",box)
    await W(900);L=await ev("window.__launched")
    ok('누르는 사이 한글 마무리(input)가 와도 칸을 다시 만들지 않음',same)
    ok('…그리고 그 앱을 한 번만 실행',L==['kr.newniverse.memo'],L)
    # 칸이 정말 바뀌어도(다른 결과) pointerup만으로 실행
    await typeq(pg,'뉴니버스',600);await ev("window.__launched.length=0")
    await ev("""([x,y])=>{const g=document.querySelector('#nhRes .grid');const b0=document.elementFromPoint(x,y).closest('.nht');
      const o={bubbles:true,cancelable:true,clientX:x,clientY:y,pointerId:8,pointerType:'touch',isPrimary:true};
      b0.dispatchEvent(new PointerEvent('pointerdown',o));const k=b0.dataset.k;b0.remove();   // 칸이 사라져도
      const nb=document.createElement('button');nb.className='nht';nb.dataset.k=k;g.appendChild(nb);g.dispatchEvent(new PointerEvent('pointerup',o));}""",box)
    await W(900);L=await ev("window.__launched");ok('누른 칸이 바뀌어도 pointerup의 key로 실행',L==['kr.newniverse.memo'],L)
    # 5. 실행 실패 안내
    await typeq(pg,'계산기',600)
    await ev("window.__toasts.length=0;window.__lerr='gone';window.__launchOrig=NVNative.launch;NVNative.launch=()=>false")
    await pg.tap('#nhRes .nht[data-k^="kr.newniverse.calc/"]');await W(900)
    T=await ev("window.__toasts");ok('실행 실패(지워진 앱) → 「앱이 지워졌어요」',any('지워졌어요' in x for x in T),T)
    await typeq(pg,'계산기',600);await ev("window.__toasts.length=0;window.__lerr='act'")
    await pg.tap('#nhRes .nht[data-k^="kr.newniverse.calc/"]');await W(900)
    T=await ev("window.__toasts");ok('실행 실패(그 밖) → 「열 수 없어요 · 다시 눌러 보세요」',any('열 수 없어요' in x for x in T),T)
    await ev("NVNative.launch=window.__launchOrig;window.__lerr=''")
    await typeq(pg,'계산기',600);await ev("window.__toasts.length=0")
    await pg.tap('#nhRes .nht[data-k^="kr.newniverse.calc/"]');await W(2600)
    T=await ev("window.__toasts");ok('실행했다는데 앱이 안 뜨면(런처가 그대로) 「열리지 않았어요」',any('열리지 않았어요' in x for x in T),T)
    await typeq(pg,'계산기',600);await ev("window.__toasts.length=0")
    await pg.tap('#nhRes .nht[data-k^="kr.newniverse.calc/"]');await W(500);await ev("window.NV_onPause()");await W(2200);await ev("window.NV_onResume&&NV_onResume()")
    T=await ev("window.__toasts");ok('앱이 뜨면(런처 멈춤) 안내 없음',not any('열리지 않았어요' in x for x in T),T)
    await ctx.close()

async def drive_tests(b):
    ctx,pg=await mk(b);ev=pg.evaluate;W=pg.wait_for_timeout
    await ev("window.__drive.diag={at:0,why:''};window.__drive.dnd=true;window.__nv.nh.drive.start()");await W(700)
    d=await ev("document.getElementById('drvDiag').innerText")
    ok('진단 줄: 아직 문자 없음 + 방해 금지 켜짐(읽기는 돼요)',d=='아직 받은 문자 없음 · 방해 금지 켜짐(읽기는 돼요)',d)
    at=await ev("new Date(2026,10,30,19,12).getTime()")
    for why,want in [('ok','마지막 문자 19:12 · 읽음 · 방해 금지 중'),('same','마지막 문자 19:12 · 건너뜀 · 2분 안 같은 내용 · 방해 금지 중'),('tts','마지막 문자 19:12 · 못 읽음 · 음성 엔진 오류 · 방해 금지 중')]:
        await ev(f"window.__drive.diag={{at:{at},why:'{why}',dnd:true}};window.__drive.msgs=[{{key:'k{why}',pkg:'kr.newniverse.sms',who:'엄마',text:'언제 와',at:{at}}}];window.NV_onNotif&&NV_onNotif()");await W(400)
        d=await ev("document.getElementById('drvDiag').innerText");ok(f'진단 줄 {why}: 「{want}」',d==want,d)
        line=await ev("document.getElementById('drvLine').innerText")
        if why=='ok':ok('읽었을 때만 「읽어 드렸어요」',('읽어 드렸어요' in line),line)
        else:ok(f'{why}일 땐 「읽어 드렸어요」라고 하지 않음',('엄마님 문자를 읽어 드렸어요' not in line) or why=='same' and False,line)
        if why=='ok':await ev("window.__nv.nh.drive.state()")
        await ev("document.getElementById('drvLine').textContent=''")
    await ev("window.__drive.notifLive=false");await W(3300)
    d=await ev("document.getElementById('drvDiag').innerText");ok('진단 줄: 알림 연결 끊김(3초마다 다시 봄)',d.startswith('알림 연결 끊김'),d)
    await ev("window.__drive.notifLive=true;window.__drive.notif=false");await W(3300)
    d=await ev("document.getElementById('drvDiag').innerText");ok('진단 줄: 알림 접근 꺼짐',d.startswith('알림 접근 꺼짐'),d)
    await ev("window.__drive.notif=true;window.__drive.diag={at:%d,why:'ok',dnd:true}"%at);await W(3300)
    await pg.screenshot(path=f'{O}/drive_diag.png')
    ORANGE="""(sel)=>{const el=document.querySelector(sel);if(!el)return ['missing'];const bad=[];[el,...el.querySelectorAll('*')].forEach(n=>{const cs=getComputedStyle(n);[cs.color,cs.backgroundColor,cs.borderTopColor].forEach(c=>{[...String(c).matchAll(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)(?:,\\s*([\\d.]+))?\\)/g)].forEach(x=>{const r=+x[1],g=+x[2],b=+x[3],a=x[4]==null?1:+x[4];if(a>.1&&r>200&&g>80&&g<215&&b<130&&r-b>90)bad.push(n.className||n.id)})})});return bad}"""
    o=await ev(ORANGE,'#nhDrive');ok('운전 화면 주황 없음',not o,o)
    ok('운전 화면 이모지 없음',not EMOJI.search(await ev("document.getElementById('nhDrive').innerText")))
    ok('제품 문구 「유니」 없음','유니' not in (await ev("document.body.innerText")).replace('뉴니버스',''))
    await ev("window.__nv.nh.drive.off()");await W(300)
    ok('운전 모드 끄면 진단 줄 비움',await ev("document.getElementById('drvDiag').innerText")=='')
    await ctx.close()

async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--headless=new','--no-sandbox','--disable-gpu'])
        try:
            await search_tests(b);await tap_tests(b);await drive_tests(b)
        finally:await b.close()
    real=[e for e in errs if 'favicon' not in e]
    ok('페이지 오류 없음',not real,real[:5])
    ok('바깥 호출은 모두 막힘(공공데이터 0건 · 중계도 실제로 안 나감)',all('data.go.kr' not in u for u in ext),ext[:5])
    bad=[k for k,v in res.items() if not v];print('RESULT',sum(res.values()),'/',len(res),'fail',bad);return 0 if not bad else 1
if __name__=='__main__':raise SystemExit(asyncio.run(main()))
