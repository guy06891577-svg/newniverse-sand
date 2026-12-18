#!/usr/bin/env python3
"""v62-test 추가판: 기프티콘·쿠폰 기한 지킴이 — 홈 검색·음성 명령(「쿠폰」「기프티콘」「쿠폰함」「내 쿠폰」)과
만료 임박 홈 카드(1일 전/당일 1.9, 7일 전 2.4, 최대 2장 제한, 카드 눌러 매장 화면 열기) 검증.
가짜 NVNative만 씀. 바깥 호출 0건. 자체 서버(18462)."""
import asyncio, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18462
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]; ext=[]
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')

def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)

MOCK=r'''
window.__m={couponOpens:[], qr:0, cards:[
  {id:'c_d1', title:'스타벅스 아메리카노', expiry:'2026-12-19', daysLeft:1, p:1.9, sub:'내일 만료 · 2026.12.19 · 눌러서 바코드 열기'},
  {id:'c_d5', title:'배스킨라빈스 파인트', expiry:'2026-12-23', daysLeft:5, p:2.4, sub:'5일 남음 · 2026.12.23 · 눌러서 바코드 열기'}
]};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'62-test-plus',vc:66}}),
  appVer:()=>JSON.stringify({vn:'62-test-plus',vc:66,label:'버전 v62 (66) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'62-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true, busKeyInfo:()=>'',
  smsStatus:()=>JSON.stringify({installed:false,def:false,perm:false,ok:false}),
  qrOpen:()=>{window.__m.qr++;return true},
  couponOpen:(id)=>{window.__m.couponOpens.push(id||'');return true},
  couponHomeCards:()=>JSON.stringify(window.__m.cards)
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'): return await route.continue_()
    ext.append(u); return await route.abort()

async def boot(b):
    ctx=await b.new_context(viewport={'width':360,'height':780}, device_scale_factor=2, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard); await ctx.add_init_script(MOCK)
    pg=await ctx.new_page(); pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", {'nh':True,'ui':'classic'})
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv && !!window.__nv.coupon", timeout=20000)
    await pg.wait_for_timeout(1800)
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome' if os.path.exists('/usr/bin/google-chrome') else None)
            ctx,pg=await boot(b); ev=pg.evaluate

            # 1) 음성·검색 명령 매칭
            for q in ['쿠폰','기프티콘','쿠폰함','내 쿠폰','쿠폰 보여줘','기프티콘 열어줘','내쿠폰함']:
                m=await ev("q=>window.__nv.coupon.match(q)", q)
                ok(f'「{q}」 → 쿠폰함 칸(auto)', m['id']=='coupon' and m['auto'] and m['tiles'][0]=='act:쿠폰함', m)

            # 2) 기존 QR 명령 회귀 확인
            mqr=await ev("()=>window.__nv.qr.match('큐알')")
            ok('기존 「큐알」 명령 유지', mqr['id']=='qr' and mqr['auto'] and mqr['tiles'][0]=='act:QR 읽기', mqr)

            # 3) 홈 카드 2장 표시 및 우선순위(1.9 → 2.4)
            idle_keys=await ev("()=>window.__nv.nh.smx.state().idle")
            ok('홈 카드에 쿠폰 2장 표시(1일전→5일전)', idle_keys==['coupon:c_d1:1','coupon:c_d5:5'], idle_keys)

            # 4) 홈 카드 텍스트에 이모지/★ 없음
            card_txt=await ev("()=>[...document.querySelectorAll('#nhSi .smc')].map(e=>e.textContent).join(' ')")
            ok('홈 카드 이모지·★ 없음', not EMOJI.search(card_txt) and '★' not in card_txt, card_txt)

            # 5) smxCap 우선순위 통합 검증 (최대 2장)
            cap_res=await ev("""()=>{
              const cap=window.__nv.nh.cal.cap;
              const items=[
                {t:'parcel',k:'p1'},
                {t:'coupon',k:'c1',p:1.9},
                {t:'appt',k:'a1'},
                {t:'coupon',k:'c7',p:2.4}
              ];
              return cap(items).map(x=>x.k);
            }""")
            ok('smxCap 우선순위: 예약(1) + 쿠폰1일전(1.9) > 택배(2) > 쿠폰7일전(2.4)', cap_res==['a1','c1'], cap_res)

            # 6) 홈 카드 클릭 시 해당 쿠폰 ID로 매장 화면 열기
            await pg.click('#nhSi .smc[data-k="coupon:c_d1:1"]')
            await pg.wait_for_timeout(200)
            opens=await ev("()=>window.__m.couponOpens")
            ok('홈 카드 누르면 해당 쿠폰 매장 화면 열림(c_d1)', 'c_d1' in opens, opens)

            # 7) 검색창에서 「쿠폰」 타일 누르면 쿠폰함 열림('')
            await pg.evaluate("()=>{window.__m.couponOpens=[]; window.__nv.coupon.open('');}")
            opens2=await ev("()=>window.__m.couponOpens")
            ok('음성·검색 실행 시 쿠폰함 열림', opens2==[''], opens2)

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
