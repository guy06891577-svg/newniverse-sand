#!/usr/bin/env python3
"""v56-test: 런처 회의 모드. 실제 일은 뉴니버스 전화(상황 모드)가 하므로 전화 쪽은 가짜 NVNative(상태 기계)로 대신함.
말 알아듣기 · 켜는 단추(검색 결과 단추·설정 줄) · 위쪽 「회의 중 · 남은 시간」 표시 · 끄기/늘리기 · 운전 모드와 안 겹침 ·
전화 앱 없음/옛 버전 안내 · 방해 금지 허용 없음 · 디자인 규칙(이모지·주황·★·유니 없음) · 바깥 호출 0건 · 운전 모드 그대로."""
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18456
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
SHOT=os.environ.get('NV_V56_SHOTS', '/workspace/nvtmp/launcher-v56-shots')
os.makedirs(SHOT, exist_ok=True)
res={}; errs=[]; ext=[]

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:360]), flush=True)

MOCK=r'''
window.__ph={phone:'ok',id:'',start:0,end:0,calls:[],drv:[],needDnd:false,sent:0,now:0,urls:[]};
window.__phReply=(a,min)=>{
  const P=window.__ph; const now=Date.now(); let r={act:a,got:true,ok:true,mode:'meeting',end:0,need:'',other:'',was:false};
  if(a==='on'){
    if(P.id==='drive'){r.ok=false;r.other='drive'}
    else if(P.needDnd){r.ok=false;r.need='dnd'}
    else{P.id='meeting';P.start=now;P.end=min>0?now+min*60000:0;r.end=P.end}
  } else if(a==='extend'){
    if(P.id==='meeting'){P.end=Math.max(P.end,now)+min*60000;r.end=P.end}else r.ok=false;
  } else if(a==='off'){ r.was=P.id==='meeting'; P.id=''; P.end=0; P.start=0 }
  setTimeout(()=>window.NV_onMeet&&window.NV_onMeet(r),25);
};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'56-test-plus',vc:60}}),
  appVer:()=>JSON.stringify({vn:'56-test-plus',vc:60,label:'버전 v56 (60) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'56-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5,
  battery:()=>'{"level":80}', busPerm:()=>'none', busNet:()=>'on', pwrAvail:()=>false,
  isDefaultHome:()=>true, ttsSpeak:()=>'ok', ttsStop:()=>{}, ttsState:()=>'ready',
  driveState:()=>JSON.stringify({phone:window.__ph.phone==='ok',sms:true,notif:true,notifLive:true}),
  driveMsgs:()=>'[]', driveSet:()=>{},
  driveMode:(a)=>{window.__ph.drv.push(a); window.__ph.id=(a==='on')?'drive':''; return 'wait'},
  meetState:()=>JSON.stringify({phone:window.__ph.phone,api:window.__ph.phone==='ok',id:window.__ph.id,start:window.__ph.start,end:window.__ph.end,now:Date.now()+(window.__ph.now||0),dnd:true,sent:window.__ph.sent,ver:11}),
  meetMode:(a,min)=>{window.__ph.calls.push([a,min]); if(window.__ph.phone!=='ok')return window.__ph.phone; window.__phReply(a,min); return 'wait'},
  openUrl:(u)=>{window.__ph.urls.push(u); return true}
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
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\u2B06\u2B07\u2194-\u21AA\u231A-\u23FF\uFE0F]')

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'):
        return await route.continue_()
    ext.append(u); return await route.abort()

async def boot(b, w=360, h=780, dpr=2, state=None, sj=None):
    ctx=await b.new_context(viewport={'width':w,'height':h}, device_scale_factor=dpr, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard)
    await ctx.add_init_script(MOCK)
    pg=await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    sj=sj or {'nh':True,'bus':False,'driveOk':1,'ui':'classic'}
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", sj)
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv&&!!window.__nv.nh&&!!window.__nv.nh.meet", timeout=20000)
    if state: await pg.evaluate("s=>Object.assign(window.__ph,s)", state)
    await pg.wait_for_timeout(500)
    return ctx, pg

async def M(pg): return await pg.evaluate("()=>window.__nv.nh.meet.state()")
async def PH(pg): return await pg.evaluate("()=>JSON.parse(JSON.stringify(window.__ph))")
async def toast(pg): return await pg.evaluate("()=>document.getElementById('toast').textContent")
async def dialog(pg): return await pg.evaluate("()=>{const n=document.getElementById('nvm')||document.querySelector('.nvm'); return n&&n.style.display!=='none'?n.innerText:''}")

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.6)
    try:
        async with async_playwright() as p:
            browser=await p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--headless=new','--no-sandbox','--disable-gpu'])
            ctx,pg=await boot(browser)

            # ---------- 말 알아듣기 ----------
            P=lambda q: pg.evaluate("q=>window.__nv.nh.meet.parse(q)", q)
            D=lambda q: pg.evaluate("q=>window.__nv.nh.drive.parse(q)", q)
            for q in ['회의 모드 켜','회의 모드 켜줘','회의 모드 켜 줘','회의 시작','회의 시작해','회의 시작해줘','회의 모드','회의 중이야','회의할게','회의 들어가','회의모드 시작','회의 모드 시작해줘']:
                r=await P(q); ok('on: '+q, r and r['act']=='on' and r['sc']==210, r)
            for q in ['회의 모드 꺼','회의 모드 꺼줘','회의 모드 꺼 줘','회의 끝','회의 끝났어','회의 끝났어요','회의 종료','회의 모드 종료','회의 모드 끄기','회의 그만','회의모드 끝']:
                r=await P(q); ok('off: '+q, r and r['act']=='off' and r['sc']==210, r)
            for q in ['회의록','회의실 예약','내일 회의 10시','회의 몇 시야','회의 자료','회의 모드 설정','회의','팀 회의 메모','회의 일정 보여줘','회의 시간 알려줘','줌','운전 모드 켜','운전 시작']:
                r=await P(q); ok('not meeting: '+q, r is None, r)
            for q in ['회의 모드 켜','회의 시작','회의 끝','회의 모드 꺼']:
                ok('drive parser ignores: '+q, (await D(q)) is None)
            ok('drive still parses 운전 모드 켜', (await D('운전 모드 켜')) and (await D('운전 모드 켜'))['act']=='on')
            ok('drive still parses 운전 모드 꺼', (await D('운전 모드 꺼')) and (await D('운전 모드 꺼'))['act']=='off')

            # ---------- 검색 결과 단추(운전 모드와 같은 방식) ----------
            m=await pg.evaluate("()=>window.__nv.nh.meet.match('회의 모드 켜')")
            ok('match → meeting group auto', m['id']=='meeting' and m['auto'] and m['sc']==210, m)
            ok('first tile = 회의 모드 켜기 (기본 시간)', m['tiles'][0]=='act:회의 켜기', m['tiles'])
            ok('other durations offered', m['tiles'][1:]==['act:30분만 켜기','act:2시간 켜기','act:끌 때까지'], m['tiles'])
            m2=await pg.evaluate("()=>window.__nv.nh.meet.match('회의 끝')")
            ok('off tile', m2['id']=='meeting' and m2['tiles'][0]=='act:회의 끄기', m2)
            md=await pg.evaluate("()=>window.__nv.nh.meet.match('운전 모드 켜')")
            ok('drive match unchanged', md['id']=='drive' and md['auto'] and md['sc']==210 and md['tiles'][0]=='act:운전 모드 켜기', md)
            await pg.evaluate("()=>window.__nv.nh.q('')")
            await pg.evaluate("()=>window.__nv.nh.q('회의 모드')")
            await pg.wait_for_timeout(1800)
            tiles=await pg.evaluate("()=>[...document.querySelectorAll('#nhRes .nht .nm')].map(e=>e.textContent)")
            ok('tile shown on screen', any('회의 켜기' in t for t in tiles), tiles)
            await pg.screenshot(path=os.path.join(SHOT,'02_meeting_button_tile.png'))
            await pg.evaluate("()=>window.__nv.nh.reset()")

            # ---------- 첫 켜기: 설명 + 확인, 그다음 전화 앱 문 호출 ----------
            s0=await M(pg); ok('starts off', not s0['on'] and not s0['shown'], s0)
            await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}")
            await pg.wait_for_timeout(300)
            dlg=await pg.evaluate("()=>{const n=document.querySelector('#nvm, .nvm, [id*=nvm]'); const b=document.querySelector('.box'); return b?b.innerText:''}")
            ok('first-time note names 전화 앱·문자 요금', '뉴니버스 전화' in dlg and '문자 요금' in dlg, dlg)
            ok('nothing called before OK', (await PH(pg))['calls']==[], await PH(pg))
            await pg.screenshot(path=os.path.join(SHOT,'03_meeting_first_note.png'))
            await pg.click('.box .go'); await pg.wait_for_timeout(500)
            ph=await PH(pg); ok('on called once with 60', ph['calls']==[['on',60]], ph['calls'])
            s=await M(pg)
            ok('pill shown', s['on'] and s['shown'] and s['text'].startswith('회의 중 · 남은 '), s)
            ok('pill says 1시간 or 59분', ('1시간' in s['text'] or '60분' in s['text'] or '59분' in s['text']), s['text'])
            geo=await pg.evaluate("""()=>{const e=document.getElementById('nhMeet'),r=e.getBoundingClientRect(),ph=document.getElementById('phone').getBoundingClientRect();
               const cs=getComputedStyle(e);return {x:r.x,y:r.y,w:r.width,h:r.height,pw:ph.width,cx:r.x+r.width/2,sw:e.scrollWidth,cw:e.clientWidth,bg:cs.backgroundImage,bd:cs.borderColor,col:cs.color,fs:cs.fontSize,label:e.getAttribute('aria-label')}}""")
            ok('pill at top, centered, readable', geo['y']<70 and abs(geo['cx']-geo['pw']/2)<2 and geo['h']>=38 and geo['w']<geo['pw']-30, geo)
            ok('pill text not clipped', geo['sw']<=geo['cw']+1, geo)
            ok('pill label for screen readers', '회의 중' in geo['label'], geo)
            for key in ('bg','bd','col'):
                for m_ in RGB_RE.finditer(geo[key]):
                    r_,g_,b_=map(int,m_.groups()); ok('pill color not orange '+key+' '+m_.group(0), not is_orange(r_,g_,b_))
            await pg.screenshot(path=os.path.join(SHOT,'01_meeting_pill_home.png'))

            # ---------- 누르면 끄기·늘리기 ----------
            await pg.click('#nhMeet'); await pg.wait_for_timeout(250)
            s=await M(pg); ok('panel opens', s['open'], s)
            pt=await pg.evaluate("()=>({t:document.getElementById('mtgPt').textContent,s:document.getElementById('mtgPs').textContent,btn:[...document.querySelectorAll('#nhMeetP button')].map(b=>b.innerText.trim())})")
            ok('panel texts', pt['t']=='회의 중' and '에 자동으로 꺼져요' in pt['s'] and pt['btn']==['30분 늘리기','1시간 늘리기','회의 끝내기','닫기'], pt)
            ok('panel mentions phone settings', '전화 앱 설정' in pt['s'], pt)
            pov=await pg.evaluate("()=>[...document.querySelectorAll('#nhMeetP, #nhMeetP button')].map(e=>e.scrollWidth>e.clientWidth+1)")
            ok('panel no overflow', not any(pov), pov)
            await pg.screenshot(path=os.path.join(SHOT,'04_meeting_panel.png'))
            e0=(await PH(pg))['end']
            await pg.click('#nhMeetP [data-a=x30]'); await pg.wait_for_timeout(500)
            ph=await PH(pg); ok('extend 30 called', ph['calls'][-1]==['extend',30], ph['calls'])
            ok('end moved 30분', abs((ph['end']-e0)-30*60000)<2000, (ph['end']-e0))
            s=await M(pg); ok('pill end follows phone', abs(s['end']-ph['end'])<2000 and ('1시간 29분' in s['text'] or '1시간 30분' in s['text'] or '1시간 3' in s['text'] or '1시간 2' in s['text']), s)
            await pg.click('#nhMeetP [data-a=x60]'); await pg.wait_for_timeout(500)
            ph=await PH(pg); ok('extend 60 called', ph['calls'][-1]==['extend',60], ph['calls'])
            await pg.click('#nhMeetP [data-a=close]'); await pg.wait_for_timeout(200)
            s=await M(pg); ok('panel closes, pill stays', (not s['open']) and s['shown'], s)
            await pg.click('#nhMeet'); await pg.wait_for_timeout(200)
            await pg.click('#nhMeetP [data-a=off]'); await pg.wait_for_timeout(600)
            ph=await PH(pg); ok('off called', ph['calls'][-1]==['off',0], ph['calls'])
            s=await M(pg); ok('pill gone after off', (not s['on']) and (not s['shown']), s)
            ok('phone says off', ph['id']=='', ph)

            # ---------- 말로 켜고 끄기 ----------
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 모드 켜'])"); await pg.wait_for_timeout(1400)
            ph=await PH(pg); ok('voice on → on(60)', ['on',60] in ph['calls'], ph['calls'])
            s=await M(pg); ok('voice on → pill', s['shown'], s)
            n_on=len(ph['calls'])
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 시작'])"); await pg.wait_for_timeout(1400)
            ph=await PH(pg); ok('already on → no second call', len(ph['calls'])==n_on, ph['calls'])
            ok('already on → says so', '이미 회의 모드' in (await toast(pg)), await toast(pg))
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 끝'])"); await pg.wait_for_timeout(1400)
            ph=await PH(pg); ok('voice off → off', ph['calls'][-1]==['off',0] and ph['id']=='', ph)
            s=await M(pg); ok('voice off → pill gone', not s['shown'], s)
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 모드 꺼'])"); await pg.wait_for_timeout(1200)
            ok('off when already off → says so', '꺼져 있어요' in (await toast(pg)), await toast(pg))
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 시작해'])"); await pg.wait_for_timeout(1400)
            s=await M(pg); ok('회의 시작해 → on', s['shown'], s)
            await pg.evaluate("()=>window.__nv.nh.meet.stop()"); await pg.wait_for_timeout(500)

            # ---------- 길이 고르기(30분·직접 끌 때까지) ----------
            await pg.evaluate("()=>{window.__nv.nh.meet.start(30)}"); await pg.wait_for_timeout(500)
            ph=await PH(pg); ok('30분 start', ph['calls'][-1]==['on',30] and 29*60000<ph['end']-int(time.time()*1000)<=30*60000+3000, ph['calls'][-1])
            await pg.evaluate("()=>window.__nv.nh.meet.stop()"); await pg.wait_for_timeout(500)
            await pg.evaluate("()=>{window.__nv.nh.meet.start(0)}"); await pg.wait_for_timeout(500)
            s=await M(pg); ok('until-off text', s['text']=='회의 중 · 직접 끌 때까지', s)
            await pg.click('#nhMeet'); await pg.wait_for_timeout(200)
            ps=await pg.evaluate("()=>document.getElementById('mtgPs').textContent")
            ok('until-off panel line', '직접 끌 때까지 켜져 있어요' in ps, ps)
            await pg.click('#nhMeetP [data-a=x30]'); await pg.wait_for_timeout(500)
            s=await M(pg); ok('extend on until-off → timed', s['end']>0 and '30분' in s['text'], s)
            await pg.evaluate("()=>window.__nv.nh.meet.stop()"); await pg.wait_for_timeout(500)

            # ---------- 운전 모드와 겹치지 않기 ----------
            n=len((await PH(pg))['calls'])
            await pg.evaluate("()=>{window.__nv.nh.drive.setOk(1);return window.__nv.nh.drive.start()}"); await pg.wait_for_timeout(500)
            ok('drive on', (await pg.evaluate("()=>window.__nv.nh.drive.on()")))
            s=await M(pg); ok('no meeting pill while driving', not s['shown'], s)
            await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}"); await pg.wait_for_timeout(500)
            ph=await PH(pg); ok('meeting refused during drive (no call)', len(ph['calls'])==n and ph['id']=='drive', ph)
            ok('refusal says 운전 모드', '운전 모드' in (await toast(pg)), await toast(pg))
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['회의 모드 켜'])"); await pg.wait_for_timeout(1200)
            ph=await PH(pg); ok('voice meeting during drive → no call', len(ph['calls'])==n, ph['calls'])
            line=await pg.evaluate("()=>window.__nv.nh.drive.state().line")
            ok('drive screen tells why', '운전' in line and '회의' in line, line)
            await pg.evaluate("()=>window.__nv.nh.drive.off()"); await pg.wait_for_timeout(500)
            ok('drive off', not (await pg.evaluate("()=>window.__nv.nh.drive.on()")))
            # 회의 중에는 운전 모드 못 켬
            await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}"); await pg.wait_for_timeout(500)
            s=await M(pg); ok('meeting on again', s['shown'], s)
            dn=len((await PH(pg))['drv'])
            await pg.evaluate("()=>window.__nv.nh.drive.start()"); await pg.wait_for_timeout(500)
            ok('drive refused during meeting', not (await pg.evaluate("()=>window.__nv.nh.drive.on()")), await toast(pg))
            ok('drive phone door not called', len((await PH(pg))['drv'])==dn, await PH(pg))
            ok('drive refusal says 회의 모드', '회의 모드' in (await toast(pg)), await toast(pg))
            await pg.evaluate("()=>window.__nv.nh.drive.heardAuto(['운전 모드 켜'])"); await pg.wait_for_timeout(1400)
            ok('voice drive refused during meeting', not (await pg.evaluate("()=>window.__nv.nh.drive.on()")))
            await pg.evaluate("()=>window.__nv.nh.meet.stop()"); await pg.wait_for_timeout(500)
            await pg.evaluate("()=>window.__nv.nh.drive.start()"); await pg.wait_for_timeout(500)
            ok('drive works again after meeting off', await pg.evaluate("()=>window.__nv.nh.drive.on()"))
            await pg.evaluate("()=>window.__nv.nh.drive.off()"); await pg.wait_for_timeout(300)
            # 전화 앱 쪽이 이미 운전 중(런처 바깥에서 켬)이어도 막음
            await pg.evaluate("()=>{window.__ph.id='drive'}")
            n=len((await PH(pg))['calls'])
            await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}"); await pg.wait_for_timeout(400)
            ok('phone-side drive also blocks meeting', len((await PH(pg))['calls'])==n and not (await M(pg))['on'], await PH(pg))
            await pg.evaluate("()=>{window.__ph.id=''}")

            # ---------- 전화 쪽에서 바뀐 것을 따라감 ----------
            await pg.evaluate("()=>{window.__ph.id='meeting';window.__ph.start=Date.now();window.__ph.end=Date.now()+45*60000}")
            await pg.evaluate("()=>window.__nv.nh.meet.sync()")
            s=await M(pg); ok('meeting started on phone → pill', s['shown'] and '45분' in s['text'], s)
            await pg.evaluate("()=>{window.__ph.id='';window.__ph.end=0}")
            await pg.evaluate("()=>window.__nv.nh.meet.sync()")
            s=await M(pg); ok('phone auto-ended → pill gone', not s['shown'] and not s['on'], s)
            for end_min,exp in [(90,'1시간 30분'),(120,'2시간'),(5,'5분'),(1,'1분')]:
                await pg.evaluate("m=>{window.__ph.id='meeting';window.__ph.end=Date.now()+m*60000-20000}", end_min)
                await pg.evaluate("()=>window.__nv.nh.meet.sync()")
                s=await M(pg); ok(f'remaining text {exp}', ('남은 '+exp) in s['text'], s['text'])
            await pg.evaluate("()=>{window.__ph.id=''}"); await pg.evaluate("()=>window.__nv.nh.meet.sync()")

            # ---------- 안내: 전화 앱 없음 / 옛 버전 ----------
            for st,title in [('none','뉴니버스 전화가 필요해요'),('old','전화 앱을 새로 받아 주세요')]:
                await pg.evaluate("s=>{window.__ph.phone=s;window.__ph.calls=[];window.__ph.urls=[]}", st)
                await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}"); await pg.wait_for_timeout(400)
                t=await pg.evaluate("()=>{const b=document.querySelector('.box');return b?b.innerText:''}")
                ok(f'guide {st}', title in t and ('v11' in t if st=='old' else '설치' in t), t)
                if st=='old': await pg.screenshot(path=os.path.join(SHOT,'05_meeting_guide_old_phone.png'))
                await pg.click('.box .go'); await pg.wait_for_timeout(300)
                ph=await PH(pg); ok(f'guide {st}: nothing called, page opened', ph['calls']==[] and any('phone.html' in u for u in ph['urls']), ph)
                s=await M(pg); ok(f'guide {st}: no pill', not s['shown'], s)
            await pg.evaluate("()=>{window.__ph.phone='ok'}")

            # ---------- 방해 금지 허용 없음 ----------
            await pg.evaluate("()=>{window.__ph.needDnd=true;window.__ph.calls=[]}")
            await pg.evaluate("()=>{window.__nv.nh.meet.start(60)}"); await pg.wait_for_timeout(600)
            ok('dnd needed → asks to allow', '방해 금지 허용' in (await toast(pg)), await toast(pg))
            s=await M(pg); ok('dnd needed → no pill', not s['shown'] and not s['on'], s)
            await pg.evaluate("()=>{window.__ph.needDnd=false}")

            # ---------- 설정 줄 ----------
            await pg.evaluate("()=>{window.__nv.settings.open();setTimeout(()=>window.__nv.settings.push('home'),60)}"); await pg.wait_for_timeout(500)
            rows=await pg.evaluate("()=>({sw:!!document.querySelector('#mtgSw .sw'),dur:(document.querySelector('#mtgDur small')||{}).textContent||'',title:(document.querySelector('#mtgSw b')||{}).textContent||''})")
            ok('settings row present', rows['sw'] and rows['title']=='회의 모드' and '1시간' in rows['dur'], rows)
            await pg.click('#mtgDur'); await pg.wait_for_timeout(150)
            d1=await pg.evaluate("()=>document.querySelector('#mtgDur small').textContent"); ok('duration cycles → 30분', '30분' in d1, d1)
            await pg.click('#mtgDur'); await pg.click('#mtgDur'); await pg.wait_for_timeout(100)
            d3=await pg.evaluate("()=>document.querySelector('#mtgDur small').textContent"); ok('duration cycles → 직접', '직접 끌 때까지 ·' in d3 or d3.count('직접 끌 때까지')>=1, d3)
            await pg.click('#mtgDur'); await pg.wait_for_timeout(100)
            ok('duration default restored', (await M(pg))['min']==60, await M(pg))
            await pg.evaluate("()=>{window.__ph.calls=[]}")
            await pg.click('#mtgSw .sw'); await pg.wait_for_timeout(700)
            ok('switch → on(60)', (await PH(pg))['calls']==[['on',60]], (await PH(pg))['calls'])
            on_=await pg.evaluate("()=>document.querySelector('#mtgSw .sw').classList.contains('on')"); ok('switch shows on', on_)
            await pg.screenshot(path=os.path.join(SHOT,'06_meeting_settings_row.png'))
            await pg.click('#mtgSw .sw'); await pg.wait_for_timeout(700)
            ok('switch → off', (await PH(pg))['calls'][-1]==['off',0] and (await PH(pg))['id']=='', await PH(pg))
            await pg.evaluate("()=>{try{while(window.__nv.settings.depth()>0)window.__nv.settings.back()}catch(e){}}")

            # ---------- 켜진 채 재시작(런처가 다시 열림) ----------
            await pg.reload(wait_until='domcontentloaded'); await pg.wait_for_function("()=>!!window.__nv&&!!window.__nv.nh.meet")
            await pg.evaluate("()=>{window.__ph.id='meeting';window.__ph.start=Date.now()-600000;window.__ph.end=Date.now()+20*60000}")
            await pg.wait_for_timeout(2200)
            s=await M(pg); ok('after relaunch pill comes back from phone state', s['shown'] and ('남은 20분' in s['text'] or '남은 19분' in s['text']), s)
            await pg.evaluate("()=>{window.__ph.id='';window.__ph.end=0}")
            await ctx.close()

            # ---------- 화면 크기별 겹침·잘림 ----------
            for name,w,h,dpr in [('s22',360,780,3),('wide',412,915,2),('short',320,568,2)]:
                ctx,pg=await boot(browser,w,h,dpr,{'id':'meeting','start':int(time.time()*1000),'end':int(time.time()*1000)+110*60000})
                await pg.evaluate("()=>window.__nv.nh.meet.sync()"); await pg.wait_for_timeout(300)
                g=await pg.evaluate("""()=>{const e=document.getElementById('nhMeet'),r=e.getBoundingClientRect(),pw=document.getElementById('phone').getBoundingClientRect();
                  const bar=document.getElementById('nhBar').getBoundingClientRect();
                  return {l:r.left,r:r.right,pw:pw.width,top:r.top,bot:r.bottom,sw:e.scrollWidth,cw:e.clientWidth,barTop:bar.top,txt:e.innerText}}""")
                ok(f'{name} pill inside screen', g['l']>=8 and g['r']<=g['pw']-8 and g['sw']<=g['cw']+1 and g['bot']<g['barTop'], g)
                await pg.evaluate("()=>window.__nv.nh.meet.panel(true)"); await pg.wait_for_timeout(200)
                g=await pg.evaluate("""()=>{const p=document.getElementById('nhMeetP'),r=p.getBoundingClientRect(),pw=document.getElementById('phone').getBoundingClientRect();
                  return {l:r.left,r:r.right,b:r.bottom,pw:pw.width,ph:pw.height,over:[...p.querySelectorAll('button,b,small')].some(e=>e.scrollWidth>e.clientWidth+1)}}""")
                ok(f'{name} panel inside screen', g['l']>=8 and g['r']<=g['pw']-8 and g['b']<g['ph'] and not g['over'], g)
                if name=='s22': await pg.screenshot(path=os.path.join(SHOT,'07_meeting_panel_s22.png'))
                await ctx.close()

            # ---------- 디자인 규칙 ----------
            html=open(os.path.join(ROOT,'index.html'),encoding='utf-8').read()
            a=html.index('// ---- v56 회의 모드'); b=html.index('function nhReset(){')
            js=html[a:b]
            c0=html.index('/* v56 회의 모드'); c1=html.index('/* v50: 운전 모드 진단 줄')
            css=html[c0:c1]
            blk=js+css
            ok('no emoji in meeting code', not EMOJI.search(blk), EMOJI.findall(blk)[:5])
            ok('no ★/☆', '★' not in blk and '☆' not in blk)
            ok('no 「유니」 (only 뉴니버스)', not re.search(r'(?<!뉴)유니', blk), re.findall(r'.{0,6}(?<!뉴)유니.{0,6}', blk)[:3])
            hits=[]
            for m_ in HEX_RE.finditer(blk):
                rgb=hex_to_rgb(m_.group(1))
                if rgb and is_orange(*rgb): hits.append(m_.group(0))
            for m_ in RGB_RE.finditer(blk):
                r_,g_,b_=map(int,m_.groups())
                if is_orange(r_,g_,b_): hits.append(m_.group(0))
            ok('no orange in meeting css/js', not hits, hits)
            ok('accent is sky→violet', '#7fe7ff' in css and '#9b8cff' in css and 'rgba(127,231,255' in css and 'rgba(155,140,255' in css)
            ok('glass look (blur)', 'backdrop-filter:blur' in css)
            ok('line icons only (stroke svg, no fill glyph)', "meet:'M" in js and "plus30:'M" in js and "stop:'M" in js)
            ok('product name 뉴니버스 only', '뉴니버스 전화' in js and '유니' not in js.replace('뉴니','').replace('유니버', ''))
            ok('launcher never sends SMS/DND itself', not re.search(r'sendSms|smsSend|setInterruptionFilter', js))
            ok('drive code kept', 'async function drvStart' in html and 'function drvOff' in html and 'function nhDrive(' in html and 'NVNative.driveMode' in html)
            ok('bus code kept', 'function bqAsk' in html and 'function busTick' in html)

            await browser.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:4])
    ok('no outside calls (no bus server)', not ext, ext[:5])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
