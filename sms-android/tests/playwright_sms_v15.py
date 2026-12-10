#!/usr/bin/env python3
"""v15 UI (v13 회귀 포함): 자동으로 넣은 카드의 취소, 친구 카드, 설정 문구, 입금 카드 회귀."""
import asyncio, json, subprocess, time, os
from playwright.async_api import async_playwright

PORT = 18469
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U = f'http://localhost:{PORT}/www/index.html'
res, errs = {}, []
SHOTS = os.path.abspath(os.path.join(os.path.dirname(__file__), 'out', 'shots-sms-v15')); os.makedirs(SHOTS, exist_ok=True)

def ok(k, v):
    res[k] = bool(v)
    print(('PASS ' if v else 'FAIL ') + k, flush=True)

MOCK = r'''
(()=>{
const cfg=JSON.parse(sessionStorage.getItem('MCFG')||'{}');
window.__LOG=[];
const perms=Object.assign({read:true,send:true,recv:true,contacts:true,notif:true},cfg.perms||{});
const now=Date.now();
const threads=cfg.threads||[];
window.NVSms={
  status:()=>JSON.stringify({def:!!cfg.def,canRole:true,perms,sdk:36,ver:cfg.ver||'15-test',now}),
  appVer:()=>JSON.stringify({vn:'15-test',vc:15,label:'버전 v15 (15)'}),
  calStatus:()=>JSON.stringify(Object.assign({on:true,perm:true,asked:true},cfg.cal||{})),
  diag:()=>JSON.stringify(cfg.diag||{at:0,insert:'',inbox:0,def:!!cfg.def,perms,feedAt:0,feedSeen:false,ver:'13-test'}),
  requestPerms:()=>__LOG.push('requestPerms'),requestRole:()=>__LOG.push('requestRole'),
  openDefaultApps:()=>__LOG.push('defapps'),openAppSettings:()=>__LOG.push('appset'),
  getThreads:()=>JSON.stringify({ok:true,err:'',list:threads}),
  getMessages:()=>JSON.stringify(cfg.msgs||[]),
  getPart:()=>'',search:()=>'[]',getContacts:()=>'[]',
  send:()=>'ok',segments:(v)=>{const n=(v||'').length;return n>70?`${Math.ceil(n/67)},${n},${67-n%67},1`:`1,${n},${70-n},0`},
  markRead:()=>{},viewing:()=>{},takeOpen:()=>'',dial:()=>{},copy:()=>{},vibrate:()=>{},
  calSet:(v)=>__LOG.push('calSet:'+v),calSkip:()=>{},calDelete:()=>{},
  calPending:()=>JSON.stringify(window.__PEND||cfg.pend||[]),
  calPendAdd:(id)=>{__LOG.push('pendadd:'+id);return cfg.pendRes||'ok'},
  calPendNo:(id)=>{__LOG.push('pendno:'+id);return 'no'},
  calMsgAdd:(id)=>{__LOG.push('msgadd:'+id);const L=cfg.msgs||[];const m=L.find(x=>String(x.id)===String(id));if(m&&m.cal)m.cal.state='added';return cfg.msgRes||'ok'},
  calMsgNo:(id)=>{__LOG.push('msgno:'+id);const L=cfg.msgs||[];const m=L.find(x=>String(x.id)===String(id));if(m)m.cal=null;return 'no'},
  calMsgUndo:(id)=>{__LOG.push('msgundo:'+id);const L=cfg.msgs||[];const m=L.find(x=>String(x.id)===String(id));if(m&&m.cal)m.cal.state='ask';return 'undone'},
  openNotifSettings:()=>__LOG.push('notifset'),
  moneySummary:()=>{__LOG.push('money');return JSON.stringify(window.__MONEY||cfg.money||{ok:true,perm:true,on:true,today:{n:0,sum:0,items:[]},yesterday:{n:0,items:[]},week:{n:0,items:[]},bills:[],tomorrow:[],note:'빠른 확인용이에요. 정확한 내역은 은행 앱에서 확인해 주세요.'})},
  moneySet:(v)=>{__LOG.push('moneySet:'+v);const m=window.__MONEY||cfg.money||{};m.on=!!v;window.__MONEY=m}
};
})();
'''

async def page(b, cfg):
    ctx = await b.new_context(viewport={'width':390,'height':844}, device_scale_factor=2, is_mobile=True, has_touch=True)
    await ctx.add_init_script(f"sessionStorage.setItem('MCFG',{json.dumps(json.dumps(cfg))});" + MOCK)
    pg = await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    pg.on('console', lambda m: m.type=='error' and errs.append(m.text))
    await pg.goto(U)
    await pg.wait_for_timeout(400)
    await pg.evaluate("document.documentElement.style.setProperty('--sat','28px');document.documentElement.style.setProperty('--sab','24px')")
    await pg.wait_for_timeout(80)
    return ctx, pg

def Date_now_plus():
    return int(time.time()*1000)

async def main():
    srv = subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.6)
    try:
        async with async_playwright() as p:
            b = await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            now=Date_now_plus()
            th=[{'id':9,'addr':'01051000093','snip':'내일 오후5시 치과','date':now,'out':False,'fail':False,'unread':0,'n':3,'lastIn':now}]
            msgs=[
                {'id':'s1','body':'[더브레인정신건강의학과] 장준혁님 예약 안내입니다.','date':now-86400000,'dir':'in','st':'ok',
                 'cal':{'state':'added','title':'더브레인정신건강의학과 예약 · 장준혁','label':'11월 28일(토) 오전 9시 50분'}},
                {'id':'s2','body':'내일 오후5시 치과','date':now-120000,'dir':'in','st':'ok',
                 'cal':{'state':'ask','title':'치과 예약 · 내꺼','label':'12월 1일(화) 오후 5시 · 치과 — 달력에 넣을까요?','loc':'치과'}},
                {'id':'s3','body':'내일 오전 9시 30분 제일치과 예약','date':now-60000,'dir':'in','st':'ok',
                 'cal':{'state':'ask','title':'제일치과 예약 · 내꺼','label':'12월 1일(화) 오전 9시 30분 · 제일치과 — 달력에 넣을까요?','loc':'제일치과'}},
            ]
            ctx,pg=await page(b,{'def':True,'threads':th,'msgs':msgs,'ver':'13-test'})
            ev=pg.evaluate
            await pg.click('#lList .trow'); await pg.wait_for_timeout(400)
            txt=await ev("document.querySelector('#cList').innerText")
            ok('screenshot line 내일 오후5시 치과 is in thread', '내일 오후5시 치과' in txt)
            ok('screenshot line 제일치과 예약 is in thread', '내일 오전 9시 30분 제일치과 예약' in txt)
            ok('card under 오후5시 치과', '치과 예약 · 내꺼' in txt and '12월 1일(화) 오후 5시 · 치과 — 달력에 넣을까요?' in txt)
            ok('card under 제일치과 예약', '제일치과 예약 · 내꺼' in txt and '12월 1일(화) 오전 9시 30분 · 제일치과 — 달력에 넣을까요?' in txt)
            ok('already-added clinic card says 달력에 넣었어요', '더브레인정신건강의학과 예약 · 장준혁' in txt and '달력에 넣었어요' in txt)
            ok('added card has 취소 button', await ev("!!document.querySelector('#cList .acard.done [data-b=\\'msgundo:s1\\']')"))
            n=await ev("document.querySelectorAll('#cList .acard').length")
            ok('three calendar cards in thread', n==3)
            # no glass class, no emoji in cards
            glass=await ev("document.querySelectorAll('#cList .acard.glass').length")
            ok('conversation cards do not use glass', glass==0)
            await pg.screenshot(path=os.path.join(SHOTS,'v13-thread-cards.png'))
            # tap 취소 on added card
            await pg.click('#cList .acard.done .sbtn'); await pg.wait_for_timeout(250)
            log=await ev("window.__LOG.slice()")
            ok('취소 calls calMsgUndo', any(str(x).startswith('msgundo:') for x in log))
            toast=await ev("document.querySelector('#toast')&&document.querySelector('#toast').innerText")
            ok('toast 취소했어요', '취소했어요' in (toast or ''))
            await ctx.close()

            # ask card 넣기 still works
            ctx,pg=await page(b,{'def':True,'threads':th,'msgs':msgs,'ver':'13-test'})
            ev=pg.evaluate
            await pg.click('#lList .trow'); await pg.wait_for_timeout(400)
            await pg.click('#cList .acard .sbtn.pri'); await pg.wait_for_timeout(250)
            log=await ev("window.__LOG.slice()")
            ok('넣기 calls calMsgAdd', any(str(x).startswith('msgadd:') for x in log))
            toast=await ev("document.querySelector('#toast')&&document.querySelector('#toast').innerText")
            ok('toast 달력에 넣었어요', '달력에 넣었어요' in (toast or ''))
            await ctx.close()

            # outgoing / no cal field → no card
            msgs2=[{'id':'s9','body':'내일 오후5시 치과','date':now,'dir':'out','st':'ok'}]
            ctx,pg=await page(b,{'def':True,'threads':th,'msgs':msgs2})
            ev=pg.evaluate
            await pg.click('#lList .trow'); await pg.wait_for_timeout(300)
            n=await ev("document.querySelectorAll('#cList .acard').length")
            ok('no card on outgoing without cal', n==0)
            await ctx.close()

            # settings label
            ctx,pg=await page(b,{'def':True,'threads':[]})
            ev=pg.evaluate
            await ev("window.act && act('settab')"); await pg.wait_for_timeout(300)
            stxt=await ev("document.querySelector('#setList')&&document.querySelector('#setList').innerText")
            ok('settings has auto-insert label', stxt is not None and '확실한 예약 문자는 자동으로 달력에 넣기' in stxt)
            vt=await ev("document.querySelector('#verline')&&document.querySelector('#verline').innerText")
            ok('settings version line at bottom', (vt or '').strip()=='버전 v15 (15)')
            ok('settings no stale 시험판 footer', stxt is not None and '시험판' not in stxt)
            await ctx.close()

            # money regression: 오늘 입금 card still on list
            MON={'ok':True,'perm':True,'on':True,'ver':2,'note':'빠른 확인용이에요. 정확한 내역은 은행 앱에서 확인해 주세요.',
                 'today':{'n':3,'sum':350000,'text':'35만 원','line':'오늘 입금 35만 원 · 3건','items':[],'kinds':[{'id':'transfer','label':'계좌이체','sum':350000,'n':3,'text':'35만 원'}]},
                 'yesterday':{'n':0,'sum':0,'items':[],'kinds':[]},
                 'week':{'n':3,'sum':350000,'text':'35만 원','line':'이번 주 입금 35만 원 · 3건','items':[],'kinds':[]},
                 'bills':[],'tomorrow':[],'billLine':'','billSum':0,'suspect':0,'line':'오늘 입금 35만 원 · 3건','say':'오늘 입금은 35만 원, 3건이에요.'}
            ctx,pg=await page(b,{'def':True,'threads':[],'money':MON})
            ev=pg.evaluate
            bar=await ev("document.querySelector('#moneyBar')&&document.querySelector('#moneyBar').innerText")
            ok('money card still shows 오늘 입금 35만 원 · 3건', bar is not None and '오늘 입금 35만 원 · 3건' in bar)
            await ctx.close()


            # v15: 받은 문자 알림 기록 패널 + 실패 장문 말풍선 원인 코드
            base={'at':0,'insert':'','inbox':3,'def':True,'perms':{'read':True,'recv':True,'send':True},'feedAt':0,'feedSeen':False,'ver':'15-test'}
            ctx,pg=await page(b,{'def':True,'threads':[],'diag':dict(base)})
            ev=pg.evaluate
            await ev("show('set');renderSettings()"); await pg.wait_for_timeout(250)
            mb=await ev("document.querySelector('#mnBox')&&document.querySelector('#mnBox').innerText")
            ok('mnBox empty state', mb is not None and '받은 문자 알림 기록' in mb and '아직 알림을 띄운 적이 없어요' in mb)
            await ctx.close()
            okd=dict(base); okd.update({'mnAt':1764223200000,'mnSrc':'MMS','mnWhy':'posted','mnWhyLabel':'알림을 띄움 (운전 모드면 읽어 줘요)','mnLen':342,'mnN':4})
            ctx,pg=await page(b,{'def':True,'threads':[],'diag':okd})
            ev=pg.evaluate
            await ev("show('set');renderSettings()"); await pg.wait_for_timeout(250)
            mb=await ev("document.querySelector('#mnBox').innerText")
            ok('mnBox posted: 장문 342자 띄움', '장문' in mb and '342자' in mb and '띄움' in mb and '운전 모드면 읽어 줘요' in mb and '4번째' in mb)
            await pg.evaluate("document.querySelector('#mnBox').scrollIntoView()"); await pg.wait_for_timeout(100)
            await pg.screenshot(path=os.path.join(SHOTS,'v15-mnbox.png'))
            await ctx.close()
            bl=dict(base); bl.update({'mnAt':1764223200000,'mnSrc':'MMS','mnWhy':'blocked-channel','mnWhyLabel':'알림 막힘 · ‘받은 문자’ 알림 종류가 꺼져 있어요','mnLen':342,'mnN':1})
            ctx,pg=await page(b,{'def':True,'threads':[],'diag':bl})
            ev=pg.evaluate
            await ev("show('set');renderSettings()"); await pg.wait_for_timeout(250)
            mb=await ev("document.querySelector('#mnBox').innerText")
            ok('mnBox blocked: 안 띄움 + 이유', '안 띄움' in mb and '알림 종류가 꺼져 있어요' in mb and '010' not in mb)
            await ctx.close()
            now=Date_now_plus()
            th=[{'id':7,'addr':'01098765432','snip':'안녕','date':now,'out':True,'fail':True,'unread':0,'n':1,'lastIn':now}]
            msgs=[{'id':'m2','body':'가'*320,'date':now-30000,'dir':'out','st':'fail','mms':True,'imgs':[],'err':'코드 8 · 모바일 데이터 연결 없음'},
                  {'id':'m1','body':'옛 실패','date':now-9000000,'dir':'out','st':'fail','mms':True,'imgs':[]}]
            ctx,pg=await page(b,{'def':True,'threads':th,'msgs':msgs})
            ev=pg.evaluate
            await pg.click('#lList .trow'); await pg.wait_for_timeout(400)
            mt=await ev("[...document.querySelectorAll('#cList .m.fail .mt')].map(e=>e.innerText)")
            ok('failed LMS bubble shows error code', any('전송 실패 · 코드 8 · 모바일 데이터 연결 없음' in x for x in mt))
            ok('older failed bubble has no code', any(x.strip()=='전송 실패' for x in mt))
            await pg.screenshot(path=os.path.join(SHOTS,'v15-fail-code.png'))
            await ctx.close()

            # JS error check
            ok('no page errors', not errs)
            if errs:
                print('ERRS', errs)
    finally:
        srv.kill()
    failed=[k for k,v in res.items() if not v]
    print('playwright v15: %d passed, %d failed'%(sum(1 for v in res.values() if v), len(failed)))
    if failed:
        print('FAILED', failed)
        raise SystemExit(1)

if __name__=='__main__':
    asyncio.run(main())
