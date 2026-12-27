#!/usr/bin/env python3
"""뉴니버스 전화 v13 화면 시험: 수신·통화 중 예전 문자 표시 · 읽기 멈춤 · 잠금 화면 · 설정 스위치 · 문자 읽기 권한 안내"""

import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT = 18497
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U = f'http://localhost:{PORT}/www/index.html'
SHOTS = '/workspace/newniverse/phone-v13-work/shots'; os.makedirs(SHOTS, exist_ok=True)
res = {}
def ok(k, v, extra=''):
    res[k] = bool(v)
    print(('PASS ' if v else 'FAIL ') + k + (' · ' + str(extra) if (extra and not v) else ''), flush=True)
MOCK = r'''
(()=>{
const cfg=JSON.parse(sessionStorage.getItem('PCFG')||'{}');
window.__LOG=[]; const L=(n,...a)=>__LOG.push([n,...a]);
const now=Date.now(), MIN=60000, DAY=86400000;
const perms=Object.assign({log:true,wlog:true,contacts:true,phone:true,notif:true,mic:true,wcontacts:true,cal:true,sms:cfg.smsPerm!==false},cfg.perms||{});
let def=cfg.def!==false; let locked=!!cfg.locked;
window.__lock=v=>{locked=v};
const calls=cfg.calls||[
 {id:1,num:'01023456789',name:'김민수',date:now-20*MIN,type:'in',dur:93,pres:'allowed'},
 {id:2,num:'01055556666',name:'',date:now-2*3600000,type:'block',dur:0,pres:'allowed'},
 {id:3,num:'0255512345',name:'',date:now-3*3600000,type:'miss',dur:0,pres:'allowed'},
 {id:4,num:'01077776666',name:'박지은',date:now-DAY-3600000,type:'out',dur:240,pres:'allowed'},
 {id:5,num:'01099990000',name:'엄마',date:now-2*DAY,type:'in',dur:600,pres:'allowed'},
 {id:6,num:'01099990000',name:'엄마',date:now-3*DAY,type:'out',dur:300,pres:'allowed'},
];
let memos=cfg.memos||[{id:11,k:'01023456789',num:'010-2345-6789',name:'김민수',text:'두부 2판 · 내일 오전 배송',at:now-2*DAY,dur:95000,src:'text'},{id:12,k:'01023456789',num:'010-2345-6789',name:'김민수',text:'견적서 다시 보내기',at:now-DAY,dur:0,src:'voice'}];
let mid=100;
let blocked=cfg.blocked||[{id:1,num:'010-5555-6666'}];
const key=n=>String(n||'').replace(/[^0-9]/g,'').replace(/^82/,'0');
let cal=cfg.cal||{mode:'ask',perm:true};
let state=cfg.state||{calls:[],audio:{}};
window.__state=s=>{state=s;window.NV_call&&NV_call(s)};
window.NVPhone={
 version:()=> '6-test', vibrate:()=>{}, clearMissed:()=>{}, takeView:()=>{const v=cfg.view||'';cfg.view='';return v}, takeDial:()=>'', requestPerms:()=>L('requestPerms'), requestRole:()=>L('requestRole'),
 openAppSettings:()=>L('openAppSettings'), openDefaultApps:()=>L('openDefaultApps'), openFsiSettings:()=>L('openFsiSettings'), close:()=>L('close'), openCall:()=>{},
 status:()=>JSON.stringify({def,canRole:true,fsi:true,ver:'10-test',sdk:34,inCall:false,perms}),
 appVer:()=>JSON.stringify({vn:'10-test',vc:10,label:'버전 v10 (10)'}),
 getContacts:()=>JSON.stringify([{name:'김민수',num:'010-2345-6789'},{name:'박지은',num:'010-7777-6666'},{name:'엄마',num:'010-9999-0000'},{name:'아빠',num:'010-8888-0000'},{name:'동생',num:'010-6666-0000'}]),
 getCalls:()=>JSON.stringify(calls),
 call:n=>{L('call',n);return 'ok'}, sms:n=>L('sms',n), deleteCalls:()=>0,
 modes:()=>JSON.stringify({now:Date.now(),cfg:{},defs:[],active:cfg.active||null,pending:null,perms:{},def}),
 modeSummary:()=>'{}', modeDismiss:()=>{}, modeStart:()=>'{}', modeStop:()=>'{}', modeSave:()=>'{}', modeAsk:()=>{},
 state:()=>JSON.stringify(state), answer:()=>L('answer'), reject:()=>L('reject'), rejectMsg:m=>L('rejectMsg',m), hangup:()=>L('hangup'), mute:()=>{}, speaker:()=>{}, hold:()=>{}, swap:()=>{}, addCall:()=>{}, shareScreen:()=>L('shareScreen'), dtmf:()=>{},
 holdOpen:b=>L('holdOpen',b),
 locked:()=>locked,
 smsReadOn:()=>{L('smsReadOn');return sessionStorage.getItem('SMSON')!=='0'}, setSmsReadOn:b=>{L('setSmsReadOn',b);sessionStorage.setItem('SMSON',b?'1':'0')},
 smsBefore:(n,p)=>{L('smsBefore',n,p);if(sessionStorage.getItem('SMSON')==='0')return JSON.stringify({on:false,items:[]});if(cfg.smsPerm===false)return JSON.stringify({on:true,needSms:true,items:[]});if(p==='hidden')return JSON.stringify({on:true,items:[]});
   const k=key(n);if(k==='01077778888')return JSON.stringify({on:true,items:[{dir:'in',ago:'3일 전',text:'하회탈 액자 두 개 주문할게요. 택배 되나요?',otp:false},{dir:'sent',ago:'3일 전',text:'네 가능합니다. 내일 보내 드릴게요',otp:false}],speech:'x'});
   if(k==='01023456789')return JSON.stringify({on:true,items:[{dir:'in',ago:'어제',text:'다음 주 모임 장소 알려 주세요',otp:false}],speech:'x'});return JSON.stringify({on:true,items:[]})},
 smsReadPerm:()=>cfg.smsPerm!==false, smsReadAsk:()=>L('smsReadAsk'), smsSpeakStop:()=>{L('smsSpeakStop');state=Object.assign({},state,{smsSpeak:false});},

 callerLine:n=>{L('callerLine',n);if(locked)return JSON.stringify({locked:true});const k=key(n);const m=memos.filter(x=>x.k===k).sort((a,b)=>b.at-a.at);
   const o={locked:false,log:true};if(m.length){o.memo=m[0].text;o.memoAgo='어제';o.memoN=m.length}if(k==='01023456789'){o.lastAgo='2일 전';o.n15=4}return JSON.stringify(o)},
 memoAdd:(num,name,text,src,dur)=>{L('memoAdd',num,name,text,src,dur);const o={id:++mid,k:key(num),num,name,text,src,dur,at:Date.now()};memos.push(o);return JSON.stringify(o)},
 memoEdit:(id,t)=>{L('memoEdit',id,t);const m=memos.find(x=>x.id===id);if(!m)return false;m.text=t;return true},
 memoDel:id=>{L('memoDel',id);const m=memos.find(x=>x.id===id);memos=memos.filter(x=>x.id!==id);return m?JSON.stringify(m):'{}'},
 memoRestore:j=>{L('memoRestore',j);memos.push(JSON.parse(j));return true},
 memoList:n=>JSON.stringify(memos.filter(x=>x.k===key(n)).sort((a,b)=>b.at-a.at)),
 memoPeople:()=>{const g={};memos.forEach(m=>{const x=g[m.k]||(g[m.k]={k:m.k,num:m.num,name:m.name,n:0,last:0,text:''});x.n++;if(m.at>=x.last){x.last=m.at;x.text=m.text}});return JSON.stringify(Object.values(g).sort((a,b)=>b.last-a.last))},
 voicePlan:()=>'device', voiceStart:()=>L('voiceStart'), voiceStop:()=>L('voiceStop'), voiceCancel:()=>L('voiceCancel'),
 blockInfo:()=>JSON.stringify({def,can:def}), blockList:()=>JSON.stringify(blocked), blockKeys:()=>JSON.stringify(blocked.map(b=>key(b.num))),
 block:n=>{L('block',n);if(!def)return 'role';if(['112','119'].includes(key(n)))return 'emergency';blocked.unshift({id:Date.now(),num:n});return 'ok'},
 unblock:n=>{L('unblock',n);if(!def)return -1;const b=blocked.length;blocked=blocked.filter(x=>key(x.num)!==key(n));return b-blocked.length},
 isEmergency:n=>['112','119','911'].includes(key(n)),
 cardScan:w=>L('cardScan',w), cardSave:j=>{L('cardSave',j);return cfg.cardSave||'ok'}, cardInsert:j=>L('cardInsert',j),
 calInfo:()=>JSON.stringify(Object.assign({mode:cal.mode,perm:cal.perm},cfg.calSoon&&cal.mode!=='off'&&!cal.no?{key:'7@'+(now+10*MIN),title:'병원 예약',begin:now+10*MIN,end:now+70*MIN}:{})),
 calMode:m=>{L('calMode',m);cal.mode=m}, calAsk:()=>L('calAsk'), calOn:(k,e)=>{L('calOn',k,e);cal.no=true;return JSON.stringify({ok:true})}, calNo:k=>{L('calNo',k);cal.no=true},
};
})();
'''

async def main():
    srv = subprocess.Popen(['python3', '-m', 'http.server', str(PORT), '--bind', '127.0.0.1', '--directory', ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.8)
    try:
        async with async_playwright() as pw:
            br = await pw.chromium.launch(executable_path='/usr/bin/google-chrome')
            allerrs = []
            async def page(cfg=None, call=False, smson=None):
                ctx = await br.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=2, locale='ko-KR')
                pg = await ctx.new_page()
                errs = []
                pg.on('pageerror', lambda e: errs.append(str(e)))
                pg.on('console', lambda m: errs.append(m.text) if m.type == 'error' else None)
                pg.errs = errs; allerrs.append(errs)
                init = "sessionStorage.setItem('PCFG'," + json.dumps(json.dumps(cfg or {})) + ");localStorage.setItem('nvp_asked','1');"
                if smson is not None: init += "sessionStorage.setItem('SMSON','" + ('1' if smson else '0') + "');"
                await pg.add_init_script(init)
                await pg.add_init_script(MOCK)
                await pg.goto(U + ('?mode=call' if call else '')); await pg.wait_for_timeout(450)
                return pg
            async def log(pg): return await pg.evaluate('window.__LOG')
            async def shot(pg, n): await pg.screenshot(path=f'{SHOTS}/{n}.png')
            def RING(num='01077778888', name='', speak=False, pres='ok', sid=7):
                return {'calls': [{'id': 7, 'state': 'ringing', 'num': num, 'name': name, 'since': 0, 'dir': 'in', 'canHold': True, 'canMsg': True, 'pres': pres}], 'ringing': 7, 'audio': {}, 'smsSpeak': speak, 'smsSpeakId': sid if speak else 0}
            UNKNOWN = RING()

            # 1) 저장 안 된 번호: 수신 화면에 예전 문자 1~2줄
            pg = await page({'state': UNKNOWN}, call=True)
            t = await pg.inner_text('#inCtx')
            ok('incoming_shows_prev_sms', '3일 전 받은 문자' in t and '하회탈 액자 두 개 주문할게요' in t, t)
            ok('incoming_shows_sent_sms', '3일 전 보낸 문자' in t and '내일 보내 드릴게요' in t, t)
            ok('incoming_two_lines_max', await pg.locator('#inCtx .smsl').count() == 2)
            ok('no_stop_when_not_speaking', await pg.locator('[data-smsstop]').count() == 0)
            ok('incoming_sms_icon_is_line_svg', await pg.locator('#inCtx .smsl svg').count() == 2)
            await shot(pg, '01_incoming_prev_sms')

            # 2) 읽는 중: 읽기 멈춤 단추
            await pg.evaluate("__state(" + json.dumps(RING(speak=True)) + ")"); await pg.wait_for_timeout(200)
            ok('stop_button_while_speaking', await pg.locator('#inCtx [data-smsstop]').count() == 1 and '읽기 멈춤' in await pg.inner_text('#inCtx'))
            await shot(pg, '02_incoming_speaking_stop')
            await pg.click('#inCtx [data-smsstop]'); await pg.wait_for_timeout(150)
            ok('stop_button_calls_native_stop', any(x[0] == 'smsSpeakStop' for x in await log(pg)))
            ok('stop_button_hidden_after_tap', await pg.locator('[data-smsstop]').count() == 0)
            ok('sms_still_shown_after_stop', '하회탈 액자' in await pg.inner_text('#inCtx'))

            # 3) 받으면 통화 중 화면에도 예전 문자, 멈춤 단추 없음
            live = {'calls': [{'id': 7, 'state': 'active', 'num': '01077778888', 'name': '', 'since': int(time.time()*1000)-5000, 'dir': 'in', 'canHold': True, 'canMsg': True, 'pres': 'ok'}], 'live': 7, 'audio': {}, 'smsSpeak': False}
            await pg.evaluate("__state(" + json.dumps(live) + ")"); await pg.wait_for_timeout(250)
            t = await pg.inner_text('#icCtx')
            ok('incall_shows_prev_sms', '하회탈 액자 두 개 주문할게요' in t, t)
            ok('incall_has_no_stop_button', await pg.locator('#icCtx [data-smsstop]').count() == 0)
            await shot(pg, '03_incall_prev_sms')
            await pg.context.close()

            # 4) 잠금 화면 위: 통화 메모는 숨기고 예전 문자는 보여 줌
            pg = await page({'state': RING(num='01023456789', name='김민수'), 'locked': True}, call=True)
            t = await pg.inner_text('#inCtx')
            ok('locked_shows_prev_sms', '다음 주 모임 장소' in t, t)
            ok('locked_still_hides_call_memo', '견적서' not in await pg.content())
            await shot(pg, '04_locked_incoming_prev_sms')
            await pg.context.close()

            # 5) 저장된 사람 + 통화 메모와 함께
            pg = await page({'state': RING(num='01023456789', name='김민수')}, call=True)
            t = await pg.inner_text('#inCtx')
            ok('saved_contact_memo_and_sms_together', '견적서 다시 보내기' in t and '다음 주 모임 장소' in t, t)
            await shot(pg, '05_saved_contact_memo_and_sms')
            await pg.context.close()

            # 6) 설정 끔
            pg = await page({'state': UNKNOWN}, call=True, smson=False)
            ok('setting_off_hides_sms', '하회탈' not in await pg.inner_text('#inCtx'))
            await pg.context.close()

            # 7) 숨김 번호 · 문자 없는 번호
            pg = await page({'state': RING(num='', pres='hidden')}, call=True)
            ok('hidden_number_no_sms', await pg.locator('#inCtx .smsl').count() == 0 and not any(x[0] == 'smsBefore' for x in await log(pg)))
            await pg.context.close()
            pg = await page({'state': RING(num='01055554444')}, call=True)
            ok('no_sms_number_no_lines', await pg.locator('#inCtx .smsl').count() == 0)
            await pg.context.close()

            # 8) 설정 화면 스위치
            pg = await page({})
            await pg.evaluate("__nvp.show('settings')"); await pg.wait_for_timeout(200)
            ok('settings_has_sms_read_switch', await pg.locator('#smsReadSet [data-smsread]').count() == 1 and '전화 올 때 예전 문자 읽어 주기' in await pg.inner_text('#smsReadSet'))
            ok('settings_switch_default_on', await pg.get_attribute('#smsReadSet [data-smsread]', 'aria-checked') == 'true')
            ok('settings_no_perm_button_when_granted', await pg.locator('#smsReadSet [data-smsask]').count() == 0)
            await pg.locator('#smsReadSet').scroll_into_view_if_needed(); await shot(pg, '06_settings_sms_read_on')
            await pg.click('#smsReadSet [data-smsread]'); await pg.wait_for_timeout(200)
            lg = await log(pg)
            ok('settings_switch_turns_off', ['setSmsReadOn', False] in lg and await pg.get_attribute('#smsReadSet [data-smsread]', 'aria-checked') == 'false', lg[-4:])
            await pg.click('#smsReadSet [data-smsread]'); await pg.wait_for_timeout(200)
            ok('settings_switch_turns_on_again', ['setSmsReadOn', True] in await log(pg) and await pg.get_attribute('#smsReadSet [data-smsread]', 'aria-checked') == 'true')
            ok('main_banner_absent_when_sms_granted', await pg.locator('#smsBan').count() == 0)
            await pg.context.close()

            # 9) 문자 읽기 권한 없음: 설정 허용 단추 + 메인 안내
            pg = await page({'smsPerm': False})
            ok('main_banner_when_sms_missing', await pg.locator('#smsBan').count() == 1 and '문자 읽기' in await pg.inner_text('#smsBan'))
            await shot(pg, '07_main_sms_permission_banner')
            await pg.click('#smsBan [data-smsask]'); await pg.wait_for_timeout(150)
            ok('main_banner_asks_sms_permission', any(x[0] == 'smsReadAsk' for x in await log(pg)))
            await pg.click('#smsBan [data-smsbanx]'); await pg.wait_for_timeout(150)
            ok('main_banner_can_be_closed', await pg.locator('#smsBan').count() == 0)
            await pg.evaluate("__nvp.show('settings')"); await pg.wait_for_timeout(200)
            ok('settings_perm_button_when_sms_missing', await pg.locator('#smsReadSet [data-smsask]').count() == 1)
            await pg.click('#smsReadSet [data-smsask]'); await pg.wait_for_timeout(150)
            ok('settings_perm_button_asks', any(x[0] == 'smsReadAsk' for x in await log(pg)))
            await pg.locator('#smsReadSet').scroll_into_view_if_needed(); await shot(pg, '08_settings_sms_permission_needed')
            await pg.context.close()

            # 10) 권한 없어도 기능을 껐으면 메인 안내 없음
            pg = await page({'smsPerm': False}, smson=False)
            ok('main_banner_absent_when_feature_off', await pg.locator('#smsBan').count() == 0)
            await pg.context.close()

            # 11) 통화 중 두 번째 전화 화면: 표시는 함
            waiting = RING(speak=False); waiting['calls'].append({'id': 8, 'state': 'active', 'num': '01023456789', 'name': '김민수', 'since': int(time.time()*1000)-20000, 'dir': 'in', 'canHold': True, 'canMsg': True})
            waiting['live'] = 8
            pg = await page({'state': waiting}, call=True)
            t = await pg.inner_text('#v-incoming')
            ok('waiting_call_screen_shows_prev_sms', '하회탈 액자' in t and '또 왔어요' in t, t[:300])
            ok('waiting_call_no_stop_button', await pg.locator('[data-smsstop]').count() == 0)
            await pg.context.close()

            # 디자인 규칙
            ok('no_js_errors', not any(allerrs), [e for e in allerrs if e][:3])
            html = open(os.path.join(ROOT, 'www', 'index.html'), encoding='utf-8').read()
            emoji = re.findall('[\U0001F300-\U0001FAFF\u2600-\u26FF\u2700-\u27BF\U0001F000-\U0001F2FF]', html)
            ok('no_emoji_in_source', not emoji, emoji[:5])
            ok('no_star', '★' not in html and '☆' not in html)
            ok('no_yuni_word', not re.search('유니(?!버스)', html))
            hues = []
            for m in re.finditer(r'#([0-9a-fA-F]{6})\b', html):
                r, g_, b = [int(m.group(1)[i:i+2], 16) for i in (0, 2, 4)]
                mx, mn = max(r, g_, b), min(r, g_, b)
                if mx - mn > 60 and mx == r and g_ > b + 30 and g_ > 90 and r > 200 and g_ < r: hues.append(m.group(0))
            ok('no_orange_colors', not hues and not re.search(r'\borange\b', html, re.I), hues)
            for sel in ['#inCtx', '#icCtx']:
                pass
            await br.close()
    finally:
        srv.terminate()
    bad = [k for k, v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: ' + ', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
