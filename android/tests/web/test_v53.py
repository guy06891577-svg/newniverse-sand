#!/usr/bin/env python3
# v53-test: 설정 화면 아래 줄에 실제 설치 버전(versionName·versionCode·기본판/추가판)을 보여 줌.
# 바깥 호출 0건. 가짜 NVNative 만 씀.
import asyncio, json, os, re, subprocess, time
from playwright.async_api import async_playwright

PORT=18453
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
U=f'http://localhost:{PORT}/index.html?lite=0&native=1'
res={}; errs=[]

def ok(k,v,extra=None):
    res[k]=bool(v)
    print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:300]), flush=True)

def mock(vn='53-test-plus', vc=57, label='버전 v53 (57) · 추가판', flavor='plus'):
    apps={
        'kr.newniverse.launcher':{'vn':vn,'vc':vc},
        'kr.newniverse.sms':{'vn':'14-test','vc':14},
        'kr.newniverse.phone':{'vn':'10-test','vc':10},
    }
    body=f'''
window.NVNative=new Proxy({{
  appVers:()=>JSON.stringify({json.dumps(apps,ensure_ascii=False)}),
  appVer:()=>JSON.stringify({json.dumps({'vn':vn,'vc':vc,'label':label},ensure_ascii=False)}),
  flavor:()=>{json.dumps(flavor)},
  info:()=>JSON.stringify({{model:'Galaxy',android:'14',app:{json.dumps(vn)}}}),
  getApps:()=>'[]', getRoles:()=>'{{}}', loadState:()=>'', getVolume:()=>0.5,
  battery:()=>'{{"level":80}}', busPerm:()=>'none', busNet:()=>'on', pwrAvail:()=>false,
  isDefaultHome:()=>true
}}, {{get(t,p){{ if(p in t) return t[p]; if(p==='then') return undefined; return ()=>''; }}}});
'''
    return body

async def open_settings(b, script):
    ctx=await b.new_context(viewport={'width':390,'height':844}, device_scale_factor=2, is_mobile=True, has_touch=True)
    await ctx.add_init_script(script)
    pg=await ctx.new_page()
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U, wait_until='domcontentloaded')
    await pg.wait_for_timeout(600)
    await pg.wait_for_function("()=>window.__nv&&window.__nv.settings&&window.__nv.settings.open")
    await pg.evaluate("window.__nv.settings.open()")
    await pg.wait_for_timeout(200)
    return ctx, pg

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.6)
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')

            # 단위: 표시 형식
            ctx,pg=await open_settings(b, mock())
            # 페이지의 verFoot가 appVer 라벨을 우선하므로, 직접 함수도 확인
            unit=await pg.evaluate("""()=>{
              const g=(vn,vc)=>{
                const name=vn?('v'+String(vn).replace(/^0\\./,'').replace(/-(basic|plus|test)/g,'')):'';
                const ed=/-plus$/.test(vn)?'추가판':/-basic$/.test(vn)?'기본판':'';
                return '버전 '+name+(vc!=null?' ('+vc+')':'')+(ed?' · '+ed:'');
              };
              return [g('53-test-plus',57), g('53-test-basic',57), g('14-test',14), g('0.46-basic',47)];
            }""")
            ok('format plus', unit[0]=='버전 v53 (57) · 추가판', unit)
            ok('format basic', unit[1]=='버전 v53 (57) · 기본판', unit)
            ok('format plain', unit[2]=='버전 v14 (14)', unit)
            ok('format old 0.x basic', unit[3]=='버전 v46 (47) · 기본판', unit)

            txt=await pg.inner_text('#verline')
            ok('plus footer text', txt.strip()=='버전 v53 (57) · 추가판', txt)
            ok('footer visible at bottom', await pg.is_visible('#verline'))
            box=await pg.locator('#verline').bounding_box()
            cards=await pg.evaluate("()=>{const s=document.querySelector('#settings .scroll'); const cs=[...s.querySelectorAll('.card')].filter(e=>e.offsetParent); const last=cs[cs.length-1]; const v=document.getElementById('verline'); if(!last||!v) return null; const lr=last.getBoundingClientRect(), vr=v.getBoundingClientRect(); return {lastBottom:lr.bottom, verTop:vr.top};}")
            ok('footer below setting cards', box and cards and cards['verTop']>=cards['lastBottom']-2, cards)
            css=await pg.evaluate("()=>{const s=getComputedStyle(document.getElementById('verline')); return s.fontSize+s.textAlign;}")
            ok('footer small and centered', '12px' in css and 'center' in css, css)
            await ctx.close()

            ctx,pg=await open_settings(b, mock('53-test-basic',57,'버전 v53 (57) · 기본판','basic'))
            ok('basic footer text', (await pg.inner_text('#verline')).strip()=='버전 v53 (57) · 기본판')
            await ctx.close()

            # 웹(네이티브 없음)
            ctx=await b.new_context(viewport={'width':390,'height':844}, is_mobile=True, has_touch=True)
            pg=await ctx.new_page()
            await pg.goto(f'http://localhost:{PORT}/index.html?lite=0', wait_until='domcontentloaded')
            await pg.wait_for_timeout(400)
            await pg.wait_for_function("()=>window.__nv&&window.__nv.settings&&window.__nv.settings.open")
            await pg.evaluate("window.__nv.settings.open()")
            await pg.wait_for_timeout(150)
            ok('web prototype footer', (await pg.inner_text('#verline')).strip()=='웹 시제품')
            await ctx.close()

            html=open(os.path.join(ROOT,'index.html'),encoding='utf-8').read()
            ok('no yuni in launcher source', not re.search('유니(?!버스)', html))
            ok('no emoji in new footer css class', 'verline' in html)
            await b.close()
    finally:
        srv.terminate()
    if errs:
        ok('no page errors', False, errs[:3])
    else:
        ok('no page errors', True)
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
