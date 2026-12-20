#!/usr/bin/env python3
"""v64-test 추가판: 카드사별 이번 달 합계 + 전체 카드 합산.
카드사별 합계·취소 차감·홈 카드 문구(카드사 1곳 / 2곳 이상)·상세 시트 카드사 칩 필터·카드사 지정 음성/검색.
가짜 NVNative만 씀. 바깥 호출 0건. 자체 서버(18464)."""
import asyncio, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18464
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]; ext=[]
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')

def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)

MOCK=r'''
const NOW=new Date(2026, 11, 20, 14, 0, 0).getTime();
window.__m={sms:[
  {id:1, addr:'15447200', at:NOW-3*3600000, x:'[Web발신]\n신한카드 승인 장*환 25,000원 일시불 12/20 11:00 안동식당'},
  {id:2, addr:'15888700', at:NOW-1800000, x:'[Web발신]\n삼성카드 승인 4,500원 12/20 13:30 스타벅스안동'},
  {id:3, addr:'15888700', at:NOW-900000,  x:'[Web발신]\n삼성카드 승인취소 1,500원 12/20 13:45 스타벅스안동'},
  {id:4, addr:'15776000', at:NOW-3*86400000, x:'[Web발신]\n현대카드 승인 45,000원 12/17 18:20 이마트안동점'},
  {id:5, addr:'15993333', at:NOW-5*86400000, x:'[Web발신]\n카카오뱅크 체크카드 결제 10,000원 12/15 11:10 GS25'},
  {id:6, addr:'15447200', at:NOW-6*86400000, x:'[Web발신]\n신한카드 승인 30,000원 12/14 19:00 서점'},
  {id:7, addr:'15447200', at:NOW-600000, x:'[Web발신]\n신한카드 12월 결제예정금액 820,000원 12/25 출금예정'}
]};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'64-test-plus',vc:68}}),
  appVer:()=>JSON.stringify({vn:'64-test-plus',vc:68,label:'버전 v64 (68) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy S22+',android:'16',app:'64-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true, busKeyInfo:()=>'',
  smsStatus:()=>JSON.stringify({installed:true,def:true,perm:true,ok:true}),
  smsRecent:()=>JSON.stringify(window.__m.sms),
  smsErr:()=>'',
  couponHomeCards:()=>'[]'
}, {get(t,p){ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }});
'''

async def guard(route):
    u=route.request.url
    if u.startswith('http://localhost') or u.startswith('data:') or u.startswith('blob:'): return await route.continue_()
    ext.append(u); return await route.abort()

async def boot(b):
    ctx=await b.new_context(viewport={'width':360,'height':780}, device_scale_factor=3, is_mobile=True, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR')
    await ctx.route('**/*', guard); await ctx.add_init_script(MOCK)
    pg=await ctx.new_page(); pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.evaluate("s=>{localStorage.clear();localStorage.setItem('nv_sand18', JSON.stringify(s))}", {'nh':True,'ui':'classic','smx':True,'sandV':63,'size':0.5})
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_function("()=>!!window.__nv && !!window.__nv.cardspend && !!window.__nv.cardspend.sheetCo", timeout=20000)
    await pg.wait_for_timeout(1800)
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome' if os.path.exists('/usr/bin/google-chrome') else None)
            ctx,pg=await boot(b); ev=pg.evaluate
            NOW=int(await ev("()=>new Date(2026,11,20,14,0,0).getTime()"))

            # 1) 카드사별 합계
            s=await ev("(now)=>{const it=window.__nv.nh.smx.build(window.__m.sms);return window.__nv.cardspend.summary(it,now)}", NOW)
            by={x['co']:x for x in s['byCompany']}
            ok('집계: 카드 항목 파싱 결과', sorted(by.keys())==sorted(['신한','삼성','현대','카카오뱅크']), sorted(by.keys()))
            ok('집계: 삼성 승인 4,500 − 취소 1,500 = 3,000원', by.get('삼성',{}).get('monthTotal')==3000 and by['삼성']['monthCount']==2, by.get('삼성'))
            ok('집계: 신한 25,000+30,000 = 55,000원(청구서 제외)', by.get('신한',{}).get('monthTotal')==55000, by.get('신한'))
            ok('집계: 현대 45,000 · 카카오뱅크 10,000', by.get('현대',{}).get('monthTotal')==45000 and by.get('카카오뱅크',{}).get('monthTotal')==10000, by)
            ok('집계: 금액 큰 순 정렬', [x['co'] for x in s['byCompany']]==['신한','현대','카카오뱅크','삼성'], [x['co'] for x in s['byCompany']])
            ok('집계: 전체 이번 달 113,000원', s['monthTotal']==113000, s['monthTotal'])
            ok('집계: 오늘 전체 28,000원(25,000+4,500−1,500)', s['todayTotal']==28000, s['todayTotal'])
            ok('집계: 삼성 오늘 3,000원', by['삼성']['todayTotal']==3000, by['삼성'])
            ok('집계: 최근 결제 카드사 삼성 · 삼성 이번 달 3,000원', s['latestCo']=='삼성' and s['latestCoMonthTotal']==3000, (s['latestCo'], s['latestCoMonthTotal']))

            # 2) 홈 카드 문구: 카드사 2곳 이상
            idle=await ev("(now)=>{const it=window.__nv.nh.smx.build(window.__m.sms);return window.__nv.cardspend.idle(it,now)}", NOW)
            ok('홈 카드(2곳 이상): 「삼성 이번 달 3,000원 · 전체 113,000원」', idle and idle[0]['b']=='삼성 이번 달 3,000원 · 전체 113,000원', idle)
            ok('홈 카드 보조 줄: 건수 + 카드사 수 + 카드사별 내역 안내', idle and '이번 달 6건' in idle[0]['s'] and '카드사 4곳' in idle[0]['s'] and '눌러서 카드사별 내역 보기' in idle[0]['s'], idle)

            # 3) 홈 카드 문구: 카드사 1곳
            one=await ev("""(now)=>{const sms=window.__m.sms.filter(m=>/신한/.test(m.x));const it=window.__nv.nh.smx.build(sms);return window.__nv.cardspend.idle(it,now)}""", NOW)
            ok('홈 카드(1곳, 오늘 결제 있음): 「신한 이번 달 55,000원 · 오늘 25,000원」', one and one[0]['b']=='신한 이번 달 55,000원 · 오늘 25,000원', one)
            one2=await ev("""(now)=>{const sms=window.__m.sms.filter(m=>/신한/.test(m.x)&&/서점/.test(m.x));const it=window.__nv.nh.smx.build(sms);return window.__nv.cardspend.idle(it,now)}""", NOW)
            ok('홈 카드(1곳, 오늘 결제 없음): 「신한 이번 달 30,000원」', one2 and one2[0]['b']=='신한 이번 달 30,000원', one2)

            # 4) 실제 홈 카드 표시
            dom=await ev("()=>[...document.querySelectorAll('#nhSi .smc[data-k^=\"cardspend:\"]')].map(e=>({b:e.querySelector('b').textContent,s:e.querySelector('small').textContent}))")
            ok('홈 화면에 카드사별 한 줄 카드 표시', len(dom)==1 and dom[0]['b']=='삼성 이번 달 3,000원 · 전체 113,000원', dom)
            ok('홈 카드 이모지·★ 없음', not EMOJI.search(str(dom)) and '★' not in str(dom), dom)

            # 5) 상세 시트: 상단 전체 합계 + 카드사 칩
            await pg.click('#nhSi .smc[data-k^="cardspend:"]')
            await pg.wait_for_timeout(250)
            chips=await ev("()=>[...document.querySelectorAll('#cardSpendSheet .cs-chip')].map(b=>({co:b.dataset.co,t:b.textContent,on:b.classList.contains('on')}))")
            ok('상세 시트: 칩 「전체」+카드사 4곳(금액 큰 순)', [c['co'] for c in chips]==['','신한','현대','카카오뱅크','삼성'], chips)
            ok('상세 시트: 칩 문구 「전체 (113,000원)」「신한 (55,000원)」「삼성 (3,000원)」', chips and chips[0]['t']=='전체 (113,000원)' and chips[1]['t']=='신한 (55,000원)' and chips[4]['t']=='삼성 (3,000원)', chips)
            ok('상세 시트: 처음엔 「전체」 선택', chips and chips[0]['on'] and sum(c['on'] for c in chips)==1, chips)
            top=await ev("()=>document.querySelector('#cardSpendSheet .sum').textContent")
            ok('상세 시트 상단: 오늘 전체 · 이번 달 전체 카드', '오늘 전체' in top and '28,000원' in top and '이번 달 전체 카드' in top and '113,000원' in top, top)
            n_all=await ev("()=>document.querySelectorAll('#csList .item[data-co]').length")
            ok('상세 시트: 전체 내역 6건', n_all==6, n_all)

            # 6) 칩 필터
            await pg.click('#cardSpendSheet .cs-chip[data-co="삼성"]')
            await pg.wait_for_timeout(150)
            rows=await ev("()=>[...document.querySelectorAll('#csList .item[data-co]')].map(e=>e.dataset.co)")
            sel=await ev("()=>document.getElementById('csSel').textContent")
            on=await ev("()=>window.__nv.cardspend.sheetCo()")
            ok('칩 「삼성」 → 삼성 결제·취소 2건만', rows==['삼성','삼성'], rows)
            ok('칩 「삼성」 선택 표시 + 삼성 이번 달 요약', on=='삼성' and '삼성 이번 달 3,000원' in sel, (on, sel))
            await pg.click('#cardSpendSheet .cs-chip[data-co="신한"]')
            await pg.wait_for_timeout(150)
            rows2=await ev("()=>[...document.querySelectorAll('#csList .item[data-co]')].map(e=>e.dataset.co)")
            ok('칩 「신한」 → 신한 2건만', rows2==['신한','신한'], rows2)
            await pg.click('#cardSpendSheet .cs-chip[data-co=""]')
            await pg.wait_for_timeout(150)
            rows3=await ev("()=>document.querySelectorAll('#csList .item[data-co]').length")
            ok('칩 「전체」 → 전체 6건', rows3==6, rows3)
            sheet_txt=await ev("()=>document.getElementById('cardSpendSheet').textContent")
            ok('상세 시트 이모지·★ 없음', not EMOJI.search(sheet_txt) and '★' not in sheet_txt, sheet_txt[:200])
            await pg.click('#csClose')
            await pg.wait_for_timeout(150)
            ok('상세 시트 닫기', await ev("()=>!document.getElementById('cardSpendSheet')"))

            # 7) 카드사 지정 음성·검색
            for q,co in [('삼성카드 쓴 돈','삼성'),('신한 이번 달 지출','신한'),('국민카드 내역','KB국민'),('농협카드 쓴 돈','NH농협'),('쓴 돈','')]:
                m=await ev("q=>window.__nv.nh.smx.q(q)", q)
                ok(f'「{q}」 → card · 카드사 「{co or "전체"}」', bool(m) and m['id']=='card' and (m.get('co') or '')==co, m)

            await ev("()=>{window.__nv.nh.q('삼성카드 쓴 돈')}")
            await pg.wait_for_timeout(400)
            await pg.click('.nht', timeout=5000)
            await pg.wait_for_timeout(900)
            opened=await ev("()=>({open:!!document.getElementById('cardSpendSheet'), co:window.__nv.cardspend.sheetCo(), rows:[...document.querySelectorAll('#csList .item[data-co]')].map(e=>e.dataset.co)})")
            ok('「삼성카드 쓴 돈」 검색 → 상세 시트가 삼성 필터로 열림', opened['open'] and opened['co']=='삼성' and opened['rows']==['삼성','삼성'], opened)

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
