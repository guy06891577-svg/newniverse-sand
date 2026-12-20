#!/usr/bin/env python3
"""v63-test 추가판:
1) 모래 입자 1안 (S22+ DPR 3.0 · 둥근 점 · 최소 0.25 · 적정 상한)
2) 카드 결제 문자 → 오늘·이번 달 쓴 돈 한 줄 유리 카드 + 상세 시트 + 음성/검색 + 중복/오인식 방지
3) 모바일 청첩장 SMS 홈 카드 + 일정 등록 음성/검색
4) 잠금 해제(ACTION_USER_PRESENT) 기억 쪽지 최대 2개 · 끝 · 다음에 한 번 더
가짜 NVNative만 씀. 바깥 호출 0건. 자체 서버(18463)."""
import asyncio, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18463
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]; ext=[]
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')

def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)

MOCK=r'''
const NOW=new Date(2026, 11, 20, 14, 0, 0).getTime(); // 2026-12-20 14:00 KST
window.__m={schedOpens:0, schedUrls:[], sms:[
  // 오늘 승인 2건 + 중복 1건 + 취소 1건 → 오늘 순지출 25,000 + 4,500 - 10,000 = 19,500원
  {id:1, addr:'15447200', at:NOW-3600000, x:'[Web발신]\n신한카드 승인 장*환 25,000원 일시불 12/20 13:00 안동식당 누적300,000원'},
  {id:2, addr:'15447200', at:NOW-3590000, x:'[Web발신]\n신한카드 승인 장*환 25,000원 일시불 12/20 13:00 안동식당 누적300,000원'},
  {id:3, addr:'15888700', at:NOW-1800000, x:'[Web발신]\n삼성카드 승인 4,500원 12/20 13:30 스타벅스안동'},
  {id:4, addr:'15881688', at:NOW-900000,  x:'[Web발신]\nKB국민체크카드 취소 10,000원 12/20 13:45 쿠팡'},
  // 이번 달 이전 날 승인 2건 → 45,000 + 10,000 = 55,000원 → 이번 달 합계 74,500원
  {id:5, addr:'15776000', at:NOW-3*86400000, x:'[Web발신]\n현대카드 승인 45,000원 12/17 18:20 이마트안동점'},
  {id:6, addr:'15993333', at:NOW-5*86400000, x:'[Web발신]\n카카오뱅크 체크카드 결제 10,000원 12/15 11:10 GS25'},
  // 오인식 방지 대상: 청구서, 일반 입금, 승인거절, 광고, 인증번호
  {id:7, addr:'15447200', at:NOW-600000, x:'[Web발신]\n신한카드 12월 결제예정금액 820,000원 12/25 출금예정'},
  {id:8, addr:'15885000', at:NOW-500000, x:'[Web발신]\n농협 입금 500,000원 홍길동 잔액 1,200,000원'},
  {id:9, addr:'15888700', at:NOW-400000, x:'[Web발신]\n삼성카드 승인거절 한도초과 99,000원'},
  {id:10, addr:'0801234', at:NOW-300000, x:'(광고) 현대카드 결제 이벤트 50,000원 무료수신거부 080-1234-5678'},
  {id:11, addr:'15881688', at:NOW-200000, x:'[Web발신]\nKB국민카드 인증번호 [482910] 입력해 주세요'},
  // 모바일 청첩장 문자
  {id:12, addr:'01012345678', at:NOW-7200000, x:'김철수·이영희 결혼합니다 모바일 청첩장 https://mcard.barunsoncard.com/c/test63'}
]};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'63-test-plus',vc:67}}),
  appVer:()=>JSON.stringify({vn:'63-test-plus',vc:67,label:'버전 v63 (67) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy S22+',android:'16',app:'63-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true, busKeyInfo:()=>'',
  smsStatus:()=>JSON.stringify({installed:true,def:true,perm:true,ok:true}),
  smsRecent:()=>JSON.stringify(window.__m.sms),
  smsErr:()=>'',
  couponHomeCards:()=>'[]',
  schedOpen:()=>{window.__m.schedOpens++;return true},
  schedOpenUrl:(u,t)=>{window.__m.schedUrls.push({u,t});return true},
  schedExtractInviteUrl:()=>''
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'): return await route.continue_()
    ext.append(u); return await route.abort()

async def boot(b):
    # S22+ DPR 3.0 시뮬레이션!
    ctx=await b.new_context(viewport={'width':360,'height':780}, device_scale_factor=3, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard); await ctx.add_init_script(MOCK)
    pg=await ctx.new_page(); pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", {'nh':True,'ui':'classic','smx':True,'sandV':63,'size':0.5})
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv && !!window.__nv.qnote && !!window.__nv.cardspend && !!window.__nv.sched", timeout=20000)
    await pg.wait_for_timeout(1600)
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome' if os.path.exists('/usr/bin/google-chrome') else None)
            ctx,pg=await boot(b); ev=pg.evaluate

            # === 1) 모래 입자 1안 ===
            bfx=await ev("()=>window.__nv.bfx()")
            ok('모래1안: S22+ 실제 DPR 3.0 반영(2 상한 해제)', bfx['dpr']==3, bfx)
            ok('모래1안: 둥근 점(round=true) · 최소 0.25', bfx['round'] is True and bfx['minSize']==0.25, bfx)
            smin=await ev("()=>document.getElementById('sSize').min")
            ok('모래1안: 슬라이더 최소값 0.25', smin=='0.25', smin)
            grain025=await ev("""()=>{
              const s=JSON.parse(localStorage.getItem('nv_sand18')||'{}');
              document.getElementById('sSize').value='0.25';
              document.getElementById('sSize').dispatchEvent(new Event('input'));
              return window.__nv.bfx().grain;
            }""")
            ok('모래1안: 0.25 설정 시 실제 알갱이 크기 0.25', abs(grain025-0.25)<0.001, grain025)

            # === 2) 카드 결제 문자 → 오늘·이번 달 쓴 돈 한 줄 유리 카드 ===
            NOW=int(await ev("()=>new Date(2026,11,20,14,0,0).getTime()"))
            cs=await ev("""(now)=>{
              const items=window.__nv.nh.smx.build(window.__m.sms);
              return window.__nv.cardspend.summary(items, now);
            }""", NOW)
            ok('카드집계: 오늘 순지출 19,500원(중복 제거·취소 차감)', cs['todayTotal']==19500 and cs['todayCount']==3, cs)
            ok('카드집계: 이번 달 순지출 74,500원(청구서·입금·거절·광고·인증번호 제외)', cs['monthTotal']==74500 and cs['monthCount']==5, cs)

            # 주요 카드사 파싱 검증
            cards_ok=await ev("""(now)=>{
              const p=window.__nv.cardspend.parse;
              const samples=[
                ['롯데카드 승인 12,000원 12/20 10:00 카페', '롯데', 12000, false],
                ['우리카드 승인 8,500원 12/20 11:00 김밥천국', '우리', 8500, false],
                ['하나카드 승인 33,000원 12/20 12:00 주유소', '하나', 33000, false],
                ['NH농협카드 승인 15,000원 12/20 12:30 하나로마트', 'NH농협', 15000, false],
                ['BC카드 환불 5,000원 12/20 13:00 편의점', 'BC', 5000, true],
                ['토스뱅크 체크카드 결제 6,500원 12/20 13:10 빵집', '토스뱅크', 6500, false]
              ];
              return samples.every(([x,co,amt,cxl])=>{const r=p(x,now); return r&&r.co===co&&r.amt===amt&&r.cancel===cxl});
            }""", NOW)
            ok('카드파서: 롯데·우리·하나·NH농협·BC환불·토스뱅크 정상 파싱', cards_ok)

            # 홈 카드에 카드 쓴 돈 + 모바일 청첩장 카드 표시 및 클릭
            idle_info=await ev("()=>[...document.querySelectorAll('#nhSi .smc')].map(e=>({k:e.dataset.k, b:e.querySelector('b').textContent, s:e.querySelector('small').textContent}))")
            has_card=any(x['k'].startswith('cardspend:') for x in idle_info)
            has_inv=any(x['k'].startswith('invite:') for x in idle_info)
            ok('홈 카드: 모바일 청첩장 + 카드 쓴 돈 한 줄 카드 표시', has_card and has_inv, idle_info)
            card_txt=' '.join(x['b']+' '+x['s'] for x in idle_info)
            ok('홈 카드: 이모지·★ 없음', not EMOJI.search(card_txt) and '★' not in card_txt, card_txt)

            # 카드 쓴 돈 홈 카드 클릭 → 상세 시트 열림
            await pg.click('#nhSi .smc[data-k^="cardspend:"]')
            await pg.wait_for_timeout(200)
            sheet_txt=await ev("()=>document.getElementById('cardSpendSheet')?document.getElementById('cardSpendSheet').textContent:''")
            ok('카드 상세 시트: 오늘·이번 달 합계 및 내역 표시', '카드 쓴 돈 내역' in sheet_txt and '안동식당' in sheet_txt, sheet_txt[:200])
            await pg.click('#csClose')

            # 음성·검색 카드 질의
            for q in ['쓴 돈','지출','카드 내역','오늘 쓴 돈','이번 달 쓴 돈']:
                m=await ev("q=>window.__nv.nh.smx.q(q)", q)
                ok(f'카드 음성·검색 「{q}」 → card(auto)', bool(m) and m['id']=='card' and m['auto'] is True, m)

            # === 3) 모바일 청첩장 홈 카드 클릭 + 일정 등록 음성·검색 ===
            await pg.click('#nhSi .smc[data-k^="invite:"]', timeout=5000)
            await pg.wait_for_timeout(200)
            inv_urls=await ev("()=>window.__m.schedUrls")
            ok('모바일 청첩장 홈 카드 클릭 → schedOpenUrl 호출', len(inv_urls)==1 and 'barunsoncard' in inv_urls[0]['u'], inv_urls)

            for q in ['일정 등록','청첩장','모바일 청첩장','안내문','가정통신문','알림장']:
                m=await ev("q=>window.__nv.sched.match(q)", q)
                ok(f'일정 등록 음성·검색 「{q}」 → sched(auto)', m['id']=='sched' and m['auto'] is True, m)

            # === 4) 잠금 해제 기억 쪽지 ===
            for q in ['기억 쪽지 퇴근할 때 우산 챙기기','쪽지 집사람에게 전화','까먹지 않게 약 먹기']:
                m=await ev("q=>window.__nv.qnote.parse(q)", q)
                ok(f'기억 쪽지 파싱 「{q}」', bool(m) and m['mode']=='add' and len(m['text'])>=3, m)

            # 3개 저장 후 잠금 해제 → 최대 2개만 표시 + 1개 더 안내
            await ev("""()=>{
              localStorage.removeItem('nv_qnote1');
              window.__nv.qnote.add('퇴근할 때 우산 챙기기');
              window.__nv.qnote.add('집사람에게 전화');
              window.__nv.qnote.add('약 먹기');
              window.__nv.qnote.unlock();
            }""")
            await pg.wait_for_timeout(150)
            qn_cards=await ev("()=>[...document.querySelectorAll('#nhNoteBar .qnc .tx')].map(e=>e.textContent)")
            qn_more=await ev("()=>document.querySelector('#nhNoteBar .qnc-more')?document.querySelector('#nhNoteBar .qnc-more').textContent:''")
            ok('기억 쪽지 잠금 해제 시 최대 2개만 표시', len(qn_cards)==2 and qn_cards==['퇴근할 때 우산 챙기기','집사람에게 전화'], qn_cards)
            ok('기억 쪽지 3개 이상일 때 나머지 개수 안내', '1개 더' in qn_more, qn_more)
            qn_all_txt=await ev("()=>document.getElementById('nhNoteBar').textContent")
            ok('기억 쪽지 이모지·★ 없음', not EMOJI.search(qn_all_txt) and '★' not in qn_all_txt, qn_all_txt)

            # 첫 번째 「끝」 누르면 영구 완료, 두 번째 「다음에 한 번 더」 누르면 닫히고 다음 잠금 해제에 재표시
            await pg.click('#nhNoteBar .qnc:nth-child(1) [data-act="done"]')
            await pg.wait_for_timeout(400)
            await pg.click('#nhNoteBar .qnc [data-act="later"]')
            await pg.wait_for_timeout(400)
            bar_gone=await ev("()=>!document.getElementById('nhNoteBar')")
            ok('기억 쪽지 끝·다음에 한 번 더 처리 후 배너 닫힘', bar_gone)

            # 다음 잠금 해제 시 완료된 1번은 없고, 2번(미룬 것)+3번 표시
            await ev("()=>window.__nv.qnote.unlock()")
            await pg.wait_for_timeout(150)
            qn_cards2=await ev("()=>[...document.querySelectorAll('#nhNoteBar .qnc .tx')].map(e=>e.textContent)")
            ok('다음 잠금 해제: 완료된 쪽지 제외 · 미룬 쪽지+다음 쪽지 표시', qn_cards2==['집사람에게 전화','약 먹기'], qn_cards2)

            ok('JS 오류 0건', len(errs)==0, errs)
            ok('외부 네트워크 호출 0건', len(ext)==0, ext)
            await ctx.close(); await b.close()
    finally:
        srv.terminate()

    passed=sum(res.values()); total=len(res)
    print(f'SUMMARY: {passed}/{total} passed')
    if passed!=total: raise SystemExit(1)

if __name__=='__main__':
    asyncio.run(main())
