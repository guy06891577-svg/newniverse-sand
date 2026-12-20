#!/usr/bin/env python3
"""설정 v3: 「뉴니버스 앱」 목록에 메모·달력·갤러리·시계 포함 8개 앱. 실행: python3 playwright_settings_v3_apps.py"""
import asyncio, os, re, subprocess, time, json
from playwright.async_api import async_playwright

HERE=os.path.abspath(os.path.dirname(__file__))
APP=os.path.abspath(os.path.join(HERE, '..'))
ROOT=os.path.join(APP, 'assets')
REPO=os.path.abspath(os.path.join(APP, '..'))
PORT=18457
U=f'http://localhost:{PORT}/www/index.html'
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:300]) if extra and not v else ''), flush=True)

EXPECT=[('launcher','뉴니버스 런처','kr.newniverse.launcher'),('phone','뉴니버스 전화','kr.newniverse.phone'),
        ('sms','뉴니버스 문자','kr.newniverse.sms'),('memo','뉴니버스 빠른 메모','kr.newniverse.memo'),
        ('calendar','뉴니버스 달력','kr.newniverse.calendar'),('gallery','뉴니버스 갤러리','kr.newniverse.gallery'),
        ('clock','뉴니버스 시계','kr.newniverse.clock'),('calc','뉴니버스 계산기','kr.newniverse.calc')]
DIRS={'launcher':'android','phone':'phone-android','sms':'sms-android','memo':'memo-android','calendar':'calendar-android',
      'gallery':'gallery-android','clock':'clock-android','calc':'calc-android'}

def rd(p): return open(p,encoding='utf-8').read()

# ---- 정적 검사 ----
bridge=rd(os.path.join(APP,'src/kr/newniverse/settings/Bridge.java'))
block=re.search(r'NV_APPS=\{(.*?)\};', bridge, re.S).group(1)
listed=re.findall(r'\{"([^"]+)","([^"]+)","([^"]+)"\}', block)
ok('bridge list 8 apps in order', listed==EXPECT, listed)
for i,name,pkg in EXPECT:
    mf=rd(os.path.join(REPO, DIRS[i], 'AndroidManifest.xml'))
    real=re.search(r'package="([^"]+)"', mf).group(1)
    ok(f'package matches {DIRS[i]} manifest ({pkg})', real==pkg, real)
man=rd(os.path.join(APP,'AndroidManifest.xml'))
q=re.search(r'<queries>(.*?)</queries>', man, re.S).group(1)
qp=set(re.findall(r'<package android:name="([^"]+)"', q))
ok('queries covers all 8 packages', all(p in qp for _,_,p in EXPECT), sorted(qp))
ok('version code 3 / name 3-test in build.sh', 'VC=3; VN=3-test' in rd(os.path.join(APP,'build.sh')))
html=rd(os.path.join(ROOT,'www/index.html'))
ok('no yuni alias', not re.search('유니(?!버스)', html))
ok('no star/emoji in list', '★' not in html and not re.search('[\U0001F300-\U0001FAFF]', html))
for ic_name in ['memo','calendar']:
    ok(f'line icon {ic_name} defined', re.search(r'\n '+ic_name+r":'", html) is not None)

# ---- 화면 검사 ----
APPS=[{'id':i,'name':n,'pkg':p,'installed':True,'ver':v} for (i,n,p),v in zip(EXPECT,['62-test-plus','12-test','17-test','9-test','6-test','4-test','2-test','5-test'])]
APPS[6]=dict(APPS[6], installed=False); del APPS[6]['ver']   # 시계는 설치 안 된 경우
def mock(apps_json):
    return r'''
window.__opened=[];
window.NVSet={
  version:()=>'3-test',
  appVer:()=>JSON.stringify({vn:'3-test',vc:3,label:'버전 v3 (3)'}),
  state:()=>JSON.stringify({wifi:true,canWrite:true,bright:50,autoBright:false,ringer:'normal',hasFlash:false}),
  info:()=>JSON.stringify({bat:80,charging:false,stUsed:32e9,stTotal:128e9,model:'Galaxy',android:'14'}),
  nvApps:()=>%s, vibrate:()=>{}, openApp:(p)=>{window.__opened.push(p); return 'ok';}
};
''' % json.dumps(apps_json)

async def page_with(b, apps_json, w=390, h=844):
    ctx=await b.new_context(viewport={'width':w,'height':h}, is_mobile=True, has_touch=True)
    await ctx.add_init_script(mock(apps_json))
    pg=await ctx.new_page(); errs=[]
    pg.on('pageerror', lambda e: errs.append(str(e)))
    await pg.goto(U); await pg.wait_for_timeout(400)
    return ctx, pg, errs

async def main():
    srv=subprocess.Popen(['python3','-m','http.server',str(PORT),'-d',ROOT], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    allerr=[]
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
            ctx,pg,errs=await page_with(b, json.dumps(APPS, ensure_ascii=False))
            rows=await pg.eval_on_selector_all('#nv .nvrow', "els=>els.map(e=>({name:e.querySelector('.t').textContent, sub:e.querySelector('.s').textContent, svg:!!e.querySelector('.ib svg path, .ib svg rect, .ib svg circle'), open:e.querySelector('[data-app]')?e.querySelector('[data-app]').dataset.app:null}))")
            ok('8 rows shown', len(rows)==8, rows)
            ok('names in order', [r['name'] for r in rows]==[n for _,n,_ in EXPECT], [r['name'] for r in rows])
            subs={r['name']:r['sub'] for r in rows}
            ok('memo installed version', subs.get('뉴니버스 빠른 메모')=='설치됨 · v9-test', subs)
            ok('calendar installed version', subs.get('뉴니버스 달력')=='설치됨 · v6-test', subs)
            ok('gallery installed version', subs.get('뉴니버스 갤러리')=='설치됨 · v4-test', subs)
            ok('clock not installed', subs.get('뉴니버스 시계')=='설치되어 있지 않아요', subs)
            ok('launcher plus version kept', subs.get('뉴니버스 런처')=='설치됨 · v62-test-plus', subs)
            ok('every row has line icon', all(r['svg'] for r in rows), rows)
            ok('open buttons for installed only', [r['open'] for r in rows if r['open']]==[p for (i,_,p) in EXPECT if i!='clock'], rows)
            await pg.click('#nv [data-app="kr.newniverse.gallery"]')
            ok('gallery open calls bridge', await pg.evaluate('window.__opened')==['kr.newniverse.gallery'])
            ok('footer version v3', (await pg.inner_text('#foot')).startswith('버전 v3 (3)'), await pg.inner_text('#foot'))
            for q,want in [('메모',['뉴니버스 빠른 메모']),('달력',['뉴니버스 달력']),('갤러리',['뉴니버스 갤러리']),('시계',['뉴니버스 시계'])]:
                await pg.fill('#q', q); await pg.wait_for_timeout(150)
                names=await pg.eval_on_selector_all('#nv .nvrow .t', 'els=>els.map(e=>e.textContent)')
                ok(f'search "{q}"', names==want, names)
            await pg.fill('#q',''); await pg.wait_for_timeout(150)
            os.makedirs('/workspace/nv-settings-v3-shots', exist_ok=True)
            await pg.locator('#nv').scroll_into_view_if_needed()
            await pg.screenshot(path='/workspace/nv-settings-v3-shots/nv-list.png')
            allerr+=errs; await ctx.close()

            # 다리가 빈 목록을 줄 때 기본 목록도 8개
            ctx,pg,errs=await page_with(b, '[]')
            names=await pg.eval_on_selector_all('#nv .nvrow .t', 'els=>els.map(e=>e.textContent)')
            ok('fallback list has 8 names', names==[n for _,n,_ in EXPECT], names)
            allerr+=errs; await ctx.close()

            # 작은 폰
            ctx,pg,errs=await page_with(b, json.dumps(APPS, ensure_ascii=False), 360, 640)
            over=await pg.evaluate("document.documentElement.scrollWidth>window.innerWidth")
            ok('small phone no horizontal overflow', not over)
            allerr+=errs; await ctx.close()
            await b.close()
    finally:
        srv.terminate()
    ok('no js errors', not allerr, allerr[:2])
    bad=[k for k,v in res.items() if not v]
    print(f'\n{len(res)-len(bad)}/{len(res)} PASS', 'FAILED: '+', '.join(bad) if bad else 'ALL OK')
    raise SystemExit(1 if bad else 0)

asyncio.run(main())
