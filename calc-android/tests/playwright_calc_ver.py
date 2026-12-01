#!/usr/bin/env python3
"""계산기 설정 화면 아래 버전 줄. 실행: python3 playwright_calc_ver.py"""
import asyncio, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18455
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
U=f'http://localhost:{PORT}/www/index.html'
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:200]) if extra and not v else ''), flush=True)

MOCK=r'''
window.NVCalc={
  version:()=>'5-test',
  appVer:()=>JSON.stringify({vn:'5-test',vc:5,label:'버전 v5 (5)'}),
  vibrate:()=>{}, copy:()=>{}, httpGet:()=>'ERR:net'
};
'''

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    errs=[]
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            ctx=await b.new_context(viewport={'width':390,'height':844}, is_mobile=True, has_touch=True)
            await ctx.add_init_script(MOCK)
            pg=await ctx.new_page()
            pg.on('pageerror', lambda e: errs.append(str(e)))
            await pg.goto(U); await pg.wait_for_timeout(400)
            ok('settings button present', await pg.locator('#btnSet').count()==1)
            await pg.click('#btnSet'); await pg.wait_for_timeout(200)
            ok('settings view opens', await pg.evaluate("document.getElementById('v-set').hidden") is False)
            vt=await pg.inner_text('#verline')
            ok('version line', vt.strip()=='버전 v5 (5)', vt)
            ok('visible at bottom', await pg.is_visible('#verline'))
            html=open(os.path.join(ROOT,'www','index.html'),encoding='utf-8').read()
            ok('no yuni', not re.search('유니(?!버스)', html))
            ok('says newniverse', '뉴니버스 계산기' in html)
            await b.close()
    finally:
        srv.terminate()
    ok('no js errors', not errs, errs[:2])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
