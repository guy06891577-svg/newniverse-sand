#!/usr/bin/env python3
"""v60-test 추가판: QR 읽기 — 홈 검색창에 「큐알」「QR」「큐알코드」「QR 읽기」를 쓰거나 말하면 「QR 읽기」 칸이 나오고,
누르면(말로 하면 저절로) 런처의 카메라 QR 화면(NVNative.qrOpen)을 부름. 다른 검색(버스·회의·앱)은 그대로.
가짜 NVNative만 씀. 바깥 호출 0건. 자체 서버(18460)."""
import asyncio, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18460
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]; ext=[]
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)

MATCH="window.M=q=>{const m=window.__nv.qr.match(q);return {id:m.id,auto:m.auto,t:(m.tiles[0]||'').replace(/^act:/,'')}};"
MOCK=r'''
window.__m={qr:0};
window.NVNative=new Proxy({
  appVers:()=>JSON.stringify({'kr.newniverse.launcher':{vn:'60-test-plus',vc:64}}),
  appVer:()=>JSON.stringify({vn:'60-test-plus',vc:64,label:'버전 v60 (64) · 추가판'}),
  flavor:()=>'plus', info:()=>JSON.stringify({model:'Galaxy',android:'16',app:'60-test-plus'}),
  getApps:()=>'[]', getRoles:()=>'{}', loadState:()=>'', getVolume:()=>0.5, battery:()=>'{"level":80}',
  busPerm:()=>'fine', busNet:()=>'on', pwrAvail:()=>false, isDefaultHome:()=>true, busKeyInfo:()=>'',
  qrOpen:()=>{window.__m.qr++;return true}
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
    await pg.wait_for_function("()=>!!window.__nv", timeout=20000)
    await pg.wait_for_timeout(500)
    await pg.evaluate(MATCH)
    return ctx, pg

async def setq(pg,q):
    await pg.tap('#nhQ'); await pg.evaluate("q=>{const e=document.getElementById('nhQ');e.value=q;e.dispatchEvent(new Event('input',{bubbles:true}))}",q)
TILES="[...document.querySelectorAll('#nhGrid .nht, .nht')].map(b=>b.textContent.trim())"

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT)],cwd=ROOT,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    time.sleep(1.2)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch()
            ctx,pg=await boot(b); ev=pg.evaluate
            os.makedirs('/workspace/nvtmp/launcher-v60-shots',exist_ok=True)
            # 1) 말 알아듣기
            for q in ['큐알','QR','qr','큐알코드','QR 읽기','큐알 읽기','큐알코드 읽어줘','QR코드 스캔','큐알 열어줘',' 큐알? ']:
                m=await ev("q=>M(q)", q)
                ok(f'「{q}」 → QR 읽기 칸(맨 앞)', m['id']=='qr' and m['t']=='QR 읽기', m)
            for q in ['큐알 뜻','큐알코드 만들기','qr 결제 방법','바코드','회의 모드','버스']:
                m=await ev("q=>M(q)", q)
                ok(f'「{q}」 는 QR 읽기로 보지 않음', m['id']!='qr', m)
            # 2) 글자로 치면 칸이 보이고, 누르면 카메라 QR 화면
            await setq(pg,'큐알'); await pg.wait_for_timeout(700)
            t=await ev(TILES)
            ok('글자 「큐알」 → 결과 칸에 「QR 읽기」', any('QR 읽기' in x for x in t), t)
            await pg.wait_for_timeout(1500); await pg.screenshot(path='/workspace/nvtmp/launcher-v60-shots/01_search_qr.png')
            await ev("window.__m.qr=0")
            await pg.locator('.nht').first.click(); await pg.wait_for_timeout(700)
            ok('「QR 읽기」 칸을 누르면 카메라 QR 화면(qrOpen) 부름', await ev("window.__m.qr")==1, await ev("window.__m.qr"))
            # 3) 엔터로도
            await ev("window.__m.qr=0"); await setq(pg,'QR 읽기'); await pg.wait_for_timeout(600)
            await pg.tap('#nhQ'); await pg.keyboard.press('Enter'); await pg.wait_for_timeout(700)
            ok('엔터로도 QR 화면', await ev("window.__m.qr")==1, [await ev("window.__m.qr"), await ev("document.getElementById('nhQ').value"), await ev("[...document.querySelectorAll('.nht')].map(b=>b.textContent)")])
            # 4) 말로 하면 저절로 열림
            for q in ['큐알', '큐알코드', 'QR 읽기']:
                await setq(pg,''); await ev("window.__m.qr=0")
                await ev("q=>window.NV_onSpeech('finals',[q])", q); await pg.wait_for_timeout(1600)
                ok(f'말로 「{q}」 → 저절로 카메라 QR 화면', await ev("window.__m.qr")==1, await ev("window.__m.qr"))
            # 5) 다른 말 그대로
            m=await ev("M('회의 모드').id")
            ok('「회의 모드」는 그대로 회의 모드', m=='meeting', m)
            # 6) 디자인·문구
            await setq(pg,'큐알'); await pg.wait_for_timeout(600)
            html=await ev("document.body.innerHTML")
            ok('제품 문구 「유니」 없음', '유니' not in await ev("document.body.innerText"))
            await ev("()=>{try{window.__nv.settings.open()}catch(_){}}"); await pg.wait_for_timeout(700)
            ok('설정 아래 버전 줄: 「버전 v60 (64) · 추가판」', 'v60 (64)' in await ev("document.body.innerText"))
            await ctx.close(); await b.close()
    finally:
        srv.terminate()
    ok('페이지 오류 없음', not errs, errs[:3])
    ok('바깥 호출 0건', not ext, ext[:5])
    n=sum(1 for v in res.values() if v); print(f'\n{n}/{len(res)} 통과')
    raise SystemExit(0 if n==len(res) else 1)

asyncio.run(main())
