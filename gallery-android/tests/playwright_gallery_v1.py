#!/usr/bin/env python3
"""뉴니버스 갤러리 v1: 가짜 다리(NVGal)·가짜 사진 서버로 화면을 열어 동작·겹침·대비를 재고 S22+ 크기 화면을 저장해요."""
import asyncio, io, json, os, re, sys, time, http.server, threading, functools
from pathlib import Path
from PIL import Image
from playwright.async_api import async_playwright
sys.path.insert(0, os.path.dirname(__file__))
import mkphotos

PORT=18473
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'assets'))
IMG=os.environ.get('NV_GAL_IMG','/workspace/nvtmp/gal/img')
SHOT=os.environ.get('NV_GAL_SHOTS','/workspace/nvtmp/gallery-v1-shots')
os.makedirs(SHOT, exist_ok=True)
if not os.path.exists(IMG+'/p00.jpg'): mkphotos.build()
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:300]) if extra is not None and not v else ''), flush=True)

MOCK=r'''
(function(){
const _Date=Date, _T=new _Date(2026,11,3,19,40,0).getTime();
class FakeDate extends _Date{constructor(...a){ if(a.length===0) super(_T); else super(...a);} static now(){return _T}}
FakeDate.parse=_Date.parse; FakeDate.UTC=_Date.UTC; Date=FakeDate;
function rng(s){ return ()=>{ s|=0; s=s+0x6D2B79F5|0; let t=Math.imul(s^s>>>15,1|s); t=t+Math.imul(t^t>>>7,61|t)^t; return ((t^t>>>14)>>>0)/4294967296; } }
const N=window.__N!=null?window.__N:2400, R=rng(7);
const BK=[[101,'Camera'],[102,'Screenshots'],[103,'Download'],[104,'KakaoTalk'],[105,'Pictures'],[106,'Screen recordings']].map(b=>[b[0],({Camera:'카메라',Screenshots:'스크린샷',Download:'다운로드',KakaoTalk:'카카오톡',Pictures:'사진','Screen recordings':'화면 녹화'})[b[1]]]);
const items=[]; let id=9000;
const day0=new _Date(2026,11,3,0,0,0).getTime()/1000;
const OFF=[0,1,2,4,5,6,9,12,16,20,25,31], CNT=[6,4,9,3,1,12,5,2,7,3,4,5];
function mk(ts){ const r=R(); const b=r<.62?0:r<.82?1:r<.9?2:r<.96?3:5; const kind=(b===0&&R()<.07)||b===5?3:1; items.push([id++,kind,Math.floor(ts),b,kind===3?Math.floor(5+R()*140):0]); }
for(let g=0;g<OFF.length;g++){ const n=CNT[g]; const maxH=g===0?15.3:22; for(let k=0;k<n;k++) mk(day0-OFF[g]*86400+ (maxH*3600)*(1-k/n)*0.98+ 600); }
let t=day0-40*86400;
while(items.length<N){ mk(t); t-= (R()<.35? 900+R()*9000 : 20000+R()*160000); }
items.length=Math.min(items.length,N);
window.__m={perm:{level:'full',asked:true,blocked:false},items,calls:[],pending:'{}'};
window.NVGal={
  appVer:()=>JSON.stringify({vn:'1-test',vc:1,label:'버전 v1 (1)'}),
  pending:()=>{const p=window.__m.pending;window.__m.pending='{}';return p},
  perm:()=>JSON.stringify(window.__m.perm),
  askPerm:()=>{window.__m.calls.push(['askPerm'])},
  openAppSettings:()=>{window.__m.calls.push(['openAppSettings'])},
  list:()=>window.__m.perm.level==='none'?'{"n":0,"b":[],"i":[]}':JSON.stringify({n:window.__m.items.length,b:BK,i:window.__m.items}),
  info:(k,id)=>JSON.stringify({ok:true,name:'20261203_152011.jpg',size:4812345,mime:'image/jpeg',w:4000,h:3000,ts:1796279991,path:'DCIM/Camera/',dur:+k===3?37:0}),
  share:(ids,m)=>{window.__m.calls.push(['share',ids,m])},
  edit:(k,id,m)=>{window.__m.calls.push(['edit',k,id,m])},
  play:(id)=>{window.__m.calls.push(['play',id])},
  del:(ids)=>{window.__m.calls.push(['del',ids])},
  closeIfExternal:()=>{window.__m.calls.push(['closeIfExternal'])},
  shareExt:(t)=>{window.__m.calls.push(['shareExt',t])},
  editExt:(t)=>{window.__m.calls.push(['editExt',t])}
};
})();
'''

VIEWS=[('s22',360,780,3,32,24),('wide',412,915,2.625,36,32)]
_cache={}
def photo(i):
    i%=24
    if i not in _cache: _cache[i]=Image.open(f'{IMG}/p{i:02d}.jpg').convert('RGB')
    return _cache[i]
def thumb_bytes(kind,idn,s):
    im=photo(idn).copy(); im.thumbnail((s,s)); b=io.BytesIO(); im.save(b,'WEBP',quality=75); return b.getvalue()
def full_bytes(idn):
    b=io.BytesIO(); photo(idn).save(b,'JPEG',quality=88); return b.getvalue()
STATS={'t':0,'f':0}
async def route(r):
    u=r.request.url; m=re.match(r'https://nvmedia\.invalid/(t|f|x)/(?:(\d+)/(\d+)|(\d+))(?:\?s=(\d+))?',u)
    if not m: await r.fulfill(status=404,body=b''); return
    if m.group(1)=='t':
        STATS['t']+=1; await r.fulfill(status=200,content_type='image/webp',body=thumb_bytes(int(m.group(2)),int(m.group(3)),int(m.group(5) or 256)))
    elif m.group(1)=='f':
        STATS['f']+=1; await r.fulfill(status=200,content_type='image/jpeg',body=full_bytes(int(m.group(3))))
    else:
        await r.fulfill(status=200,content_type='image/jpeg',body=full_bytes(int(m.group(4))))

class Q(http.server.SimpleHTTPRequestHandler):
    def log_message(self,*a): pass
def serve():
    h=functools.partial(Q,directory=ROOT); s=http.server.ThreadingHTTPServer(('127.0.0.1',PORT),h); threading.Thread(target=s.serve_forever,daemon=True).start(); return s

def lin(c):
    c=c/255.0
    return c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4
def lum(rgb): return 0.2126*lin(rgb[0])+0.7152*lin(rgb[1])+0.0722*lin(rgb[2])
def contrast(a,b):
    L1,L2=lum(a),lum(b); hi,lo=(L1,L2) if L1>=L2 else (L2,L1); return (hi+0.05)/(lo+0.05)
def parse_rgb(s):
    m=re.search(r'rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)', s or '')
    if not m: return None
    return (int(m.group(1)),int(m.group(2)),int(m.group(3)),float(m.group(4)) if m.group(4) is not None else 1.0)

async def newpage(b, W,H,dpr, n=2400, perm=None, pending=None, inset=(32,24), touch=True):
    ctx=await b.new_context(viewport={'width':W,'height':H},device_scale_factor=dpr,has_touch=touch,is_mobile=True,locale='ko-KR')
    pg=await ctx.new_page(); await ctx.route('https://nvmedia.invalid/**',route)
    errs=[]; pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('console',lambda m: errs.append(m.text) if m.type=='error' and 'Failed to load resource' not in m.text else None)
    pre=f'window.__N={n};'
    if perm: pre+=f'window.__PERM={json.dumps(perm)};'
    await pg.add_init_script(pre+MOCK+(f"window.__m.perm=Object.assign(window.__m.perm,{json.dumps(perm)});" if perm else "")+(f"window.__m.pending={json.dumps(json.dumps(pending))};" if pending else ""))
    await pg.goto(f'http://127.0.0.1:{PORT}/www/index.html'); await pg.wait_for_timeout(50)
    await pg.evaluate("""([t,b])=>{const r=document.documentElement.style;r.setProperty('--sat',t+'px');r.setProperty('--sab',b+'px')}""", list(inset))
    pg.errs=errs; pg.ctx=ctx
    return pg

async def settle(pg,ms=700):
    await pg.wait_for_timeout(ms)

async def tap(pg,x,y):
    cdp=await pg.context.new_cdp_session(pg)
    await cdp.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x,'y':y}]})
    await cdp.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]}); await cdp.detach()

class Touch:
    def __init__(s,cdp): s.c=cdp
    async def down(s,pts): await s.c.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x,'y':y,'id':i} for i,(x,y) in enumerate(pts)]})
    async def move(s,pts): await s.c.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':x,'y':y,'id':i} for i,(x,y) in enumerate(pts)]})
    async def up(s): await s.c.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
    async def swipe(s,x0,y0,x1,y1,steps=8,dt=8,hold=0):
        await s.down([(x0,y0)])
        for k in range(1,steps+1):
            await s.move([(x0+(x1-x0)*k/steps,y0+(y1-y0)*k/steps)]); await asyncio.sleep(dt/1000)
        if hold: await asyncio.sleep(hold/1000)
        await s.up()

async def run():
    srv=serve()
    async with async_playwright() as p:
        b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
        # ---------------- 1. 날짜별 보기 ----------------
        for tag,W,H,dpr,sat,sab in VIEWS:
            pg=await newpage(b,W,H,dpr,inset=(sat,sab)); await settle(pg,900)
            ok(f'{tag}.1 제목 사진', await pg.inner_text('#title')=='사진')
            ok(f'{tag}.1 전체 개수', re.search(r'2,400장',await pg.inner_text('#cnt')) is not None, await pg.inner_text('#cnt'))
            heads=await pg.eval_on_selector_all('.gh b','e=>e.map(x=>x.textContent)')
            ok(f'{tag}.1 첫 머리글 12월 3일 목요일', heads and heads[0]=='12월 3일 목요일', heads[:3])
            ok(f'{tag}.1 올해 머리글에 연도 없음', all('2026' not in h for h in heads))
            n=await pg.eval_on_selector_all('#inner > *','e=>e.length'); ok(f'{tag}.1 화면 밖은 안 만듦(줄 {n})', n<40, n)
            cells=await pg.eval_on_selector_all('.ph','e=>e.length'); ok(f'{tag}.1 칸 수 {cells}', cells<400, cells)
            loaded=await pg.evaluate("[...document.querySelectorAll('.ph img')].filter(i=>i.classList.contains('on')).length")
            ok(f'{tag}.1 그림 채워짐 {loaded}', loaded>=20, loaded)
            # 칸 크기·간격
            g=await pg.evaluate("""()=>{const c=[...document.querySelectorAll('.ph')].slice(0,5).map(e=>e.getBoundingClientRect());return {w:c[0].width,x:c.map(r=>r.x),W:innerWidth}}""")
            ok(f'{tag}.1 4열이 한 줄에 꽉 참', abs(g['x'][3]+g['w']-g['W'])<0.6 and g['x'][4]<2, g)
            await settle(pg,300)
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_01_photos_by_date.png')
            else: await pg.screenshot(path=f'{SHOT}/wide_v1_01_photos_by_date.png')
            ok(f'{tag}.1 오류 없음', not pg.errs, pg.errs)
            await pg.context.close()

        # ---------------- 2. 많이 있어도 빠르게 / 빠른 스크롤 ----------------
        pg=await newpage(b,360,780,3,n=30000); t0=time.time(); await settle(pg,1500)
        r=await pg.evaluate("""()=>{const t0=performance.now(); const sc=document.querySelector('#sc'); const st=[]; for(let y=0;y<sc.scrollHeight;y+=2500){ sc.scrollTop=y; } return {h:sc.scrollHeight,nodes:document.querySelectorAll('#inner *').length}}""")
        ok('2 3만 장 목록 높이 계산됨', r['h']>20000, r)
        lay=await pg.evaluate("""()=>{ const t0=performance.now(); clearLive(); layout(); render(); return performance.now()-t0 }""")
        ok(f'2 3만 장 줄 배치 {lay:.0f}ms (<250)', lay<250, lay)
        await pg.evaluate("document.querySelector('#sc').scrollTop=0"); await settle(pg,300)
        STATS['t']=0
        # 빠르게 끝까지 훑고 다시 보이는 곳에서 멈추기
        await pg.evaluate("""async()=>{const sc=document.querySelector('#sc'); for(let k=0;k<60;k++){ sc.scrollTop+=sc.scrollHeight/60; await new Promise(r=>requestAnimationFrame(r)); } sc.scrollTop=sc.scrollHeight*0.4;}""")
        await settle(pg,1200)
        n=await pg.eval_on_selector_all('#inner > *','e=>e.length'); ok(f'2 훑은 뒤에도 줄 수 적음({n})', n<45, n)
        blanks=await pg.evaluate("""()=>{const vh=innerHeight; const cs=[...document.querySelectorAll('.ph')].filter(e=>{const r=e.getBoundingClientRect();return r.bottom>0&&r.top<vh}); return {vis:cs.length, loaded:cs.filter(e=>e.firstChild.classList.contains('on')).length}}""")
        ok(f"2 멈춘 뒤 보이는 칸이 모두 채워짐 {blanks}", blanks['vis']>0 and blanks['loaded']==blanks['vis'], blanks)
        ok(f"2 그림 요청 수 {STATS['t']} (훑는 동안 전부 안 부름 <700)", STATS['t']<700, STATS['t'])
        mem=await pg.evaluate("performance.memory?performance.memory.usedJSHeapSize/1048576:0"); print('  JS 힙 MB',round(mem,1))
        ok('2 JS 힙 100MB 이하', mem<100, mem)
        await pg.screenshot(path=f'{SHOT}/s22_v1_02_30000_scrolled.png')
        # 막대로 이동
        await pg.evaluate("document.querySelector('#sc').scrollTop=1000"); await settle(pg,400)
        ok('2 이동 막대가 보임', await pg.evaluate("document.querySelector('#thumb').classList.contains('on')"))
        await pg.context.close()

        # ---------------- 3. 앨범 ----------------
        for tag,W,H,dpr,sat,sab in VIEWS:
            pg=await newpage(b,W,H,dpr,inset=(sat,sab)); await settle(pg,700)
            await pg.click('#tabA'); await settle(pg,700)
            ok(f'{tag}.3 제목 앨범', await pg.inner_text('#title')=='앨범')
            names=[x for x in await pg.eval_on_selector_all('.al b','e=>e.map(x=>x.textContent)') if x not in ('즐겨찾기','캡처·문서')]  # (v2) 맨 앞 모아 보기 2개는 빼고 비교
            ok(f'{tag}.3 앨범 순서 카메라→스크린샷→동영상→다운로드', names[:4]==['카메라','스크린샷','동영상','다운로드'], names)
            ok(f'{tag}.3 앨범 표지 그림', await pg.evaluate("[...document.querySelectorAll('.al .cv img')].filter(i=>i.classList.contains('on')).length")>=4)
            cw=await pg.evaluate("[...document.querySelectorAll('.al')].slice(0,2).map(e=>e.getBoundingClientRect().width)")
            ok(f'{tag}.3 앨범 두 칸 같은 너비', abs(cw[0]-cw[1])<1, cw)
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_03_albums.png')
            else: await pg.screenshot(path=f'{SHOT}/wide_v1_03_albums.png')
            await pg.click('.al[data-a="1"]'); await settle(pg,600)   # 스크린샷
            t=await pg.inner_text('#title'); ok(f'{tag}.3 앨범 안 제목 {t}', t=='스크린샷', t)
            ok(f'{tag}.3 앨범 안 뒤로 단추 보임', not await pg.evaluate("document.querySelector('#btnBack').hidden"))
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_04_album_screenshots.png')
            back=await pg.evaluate("NV_back()"); ok(f'{tag}.3 뒤로가기가 앨범 목록으로', back is True and await pg.inner_text('#title')=='앨범')
            await pg.click('.al[data-a="video"]'); await settle(pg,500)
            vk=await pg.evaluate("S.list.every(k=>S.kinds[k]===3)"); ok(f'{tag}.3 동영상 앨범은 동영상만', vk)
            ok(f'{tag}.3 오류 없음', not pg.errs, pg.errs)
            await pg.context.close()

        # ---------------- 4. 크게 보기 ----------------
        for tag,W,H,dpr,sat,sab in VIEWS:
            pg=await newpage(b,W,H,dpr,inset=(sat,sab)); await settle(pg,800)
            cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
            # 두 번째 칸(사진) 탭
            r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[1].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
            await T.down([(r[0],r[1])]); await T.up(); await settle(pg,700)
            ok(f'{tag}.4 크게 보기 열림', not await pg.evaluate("document.querySelector('#viewer').hidden"))
            ok(f'{tag}.4 위치 2번째', await pg.evaluate("V.pos")==1)
            ok(f'{tag}.4 원본 불러옴', await pg.evaluate("!!document.querySelector('#strip .sl:nth-child(2) img.fl.on')"))
            t=await pg.inner_text('#vtt b'); ok(f'{tag}.4 위쪽 제목 날짜 {t}', re.match(r'2026년 12월 3일 \(목\) (오전|오후) \d+:\d\d',t) is not None, t)
            sm=await pg.inner_text('#vtt small'); ok(f'{tag}.4 위쪽 작은 글씨 {sm}', re.search(r'2 / 2,400',sm) is not None, sm)
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_05_viewer.png')
            else: await pg.screenshot(path=f'{SHOT}/wide_v1_05_viewer.png')
            # 왼쪽으로 밀기 → 다음
            await T.swipe(W*0.8,H*0.5,W*0.2,H*0.5,steps=8,dt=8); await settle(pg,500)
            ok(f'{tag}.4 왼쪽으로 밀면 다음(3번째)', await pg.evaluate("V.pos")==2, await pg.evaluate("V.pos"))
            await T.swipe(W*0.2,H*0.5,W*0.8,H*0.5,steps=8,dt=8); await settle(pg,500)
            ok(f'{tag}.4 오른쪽으로 밀면 이전', await pg.evaluate("V.pos")==1)
            await T.swipe(W*0.5,H*0.5,W*0.58,H*0.5,steps=6,dt=20); await settle(pg,500)   # 조금만 밀면 제자리
            ok(f'{tag}.4 조금만 밀면 제자리', await pg.evaluate("V.pos")==1)
            # 두 번 톡 → 확대
            await T.down([(W/2,H/2)]); await T.up(); await asyncio.sleep(.1); await T.down([(W/2,H/2)]); await T.up(); await settle(pg,500)
            sc_=await pg.evaluate("V.s"); ok(f'{tag}.4 두 번 톡 확대 {sc_}', sc_>2)
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_06_viewer_zoom.png')
            # 확대 중 움직이기: 넘어가지 않음
            await T.swipe(W*0.7,H*0.5,W*0.3,H*0.5,steps=6,dt=10); await settle(pg,300)
            ok(f'{tag}.4 확대 중 밀어도 넘어가지 않음', await pg.evaluate("V.pos")==1 and await pg.evaluate("V.s")>2)
            await T.down([(W/2,H/2)]); await T.up(); await asyncio.sleep(.1); await T.down([(W/2,H/2)]); await T.up(); await settle(pg,500)
            ok(f'{tag}.4 다시 두 번 톡 하면 원래대로', await pg.evaluate("V.s")==1)
            # 두 손가락 벌리기
            await T.down([(W*0.4,H*0.5),(W*0.6,H*0.5)])
            for k in range(1,9): await T.move([(W*0.4-k*0.03*W,H*0.5),(W*0.6+k*0.03*W,H*0.5)]); await asyncio.sleep(.01)
            await T.up(); await settle(pg,300)
            ps=await pg.evaluate("V.s"); ok(f'{tag}.4 두 손가락으로 확대 {ps:.2f}', ps>1.8, ps)
            await T.down([(W*0.3,H*0.5),(W*0.7,H*0.5)])
            for k in range(1,9): await T.move([(W*0.3+k*0.027*W,H*0.5),(W*0.7-k*0.027*W,H*0.5)]); await asyncio.sleep(.01)
            await T.up(); await settle(pg,400)
            ok(f'{tag}.4 오므리면 원래 크기', await pg.evaluate("V.s")==1, await pg.evaluate("V.s"))
            # 한 번 톡 → 단추 숨김
            await T.down([(W/2,H/2)]); await T.up(); await settle(pg,500)
            ok(f'{tag}.4 한 번 톡 하면 위아래 단추 숨김', await pg.evaluate("document.querySelector('#viewer').classList.contains('nochrome')"))
            await T.down([(W/2,H/2)]); await T.up(); await settle(pg,500)
            ok(f'{tag}.4 다시 톡 하면 나타남', not await pg.evaluate("document.querySelector('#viewer').classList.contains('nochrome')"))
            # 단추: 공유·편집·삭제
            # (v2) 「편집」은 빠른 편집을 열고, 그 안의 「다른 앱」이 v1처럼 ACTION_EDIT로 넘겨요
            await pg.click('#vShare'); await pg.click('#vEdit'); await pg.click('#eOther'); await pg.click('#vDel'); await pg.wait_for_timeout(100)
            calls=await pg.evaluate("window.__m.calls")
            ok(f'{tag}.4 공유 호출', any(c[0]=='share' and c[1].startswith('1:') for c in calls), calls)
            ok(f'{tag}.4 편집 호출(ACTION_EDIT로 넘김)', any(c[0]=='edit' and c[1]==1 and c[3]=='image/*' for c in calls), calls)
            ok(f'{tag}.4 삭제 호출(시스템 창에 맡김)', any(c[0]=='del' for c in calls), calls)
            # 삭제 확인 후 → 다음 사진으로
            before=await pg.evaluate("S.ids.length"); idv=await pg.evaluate("S.ids[V.list[V.pos]]")
            await pg.evaluate("NV_deleted(true)"); await settle(pg,400)
            ok(f'{tag}.4 삭제 뒤 한 장 줄고 크게 보기는 계속', await pg.evaluate("S.ids.length")==before-1 and await pg.evaluate("V.open") and await pg.evaluate("S.ids[V.list[V.pos]]")!=idv)
            await pg.evaluate("call('del','')")
            await pg.evaluate("window.__m.calls.length=0")
            # 정보
            await pg.click('#vInfo'); await settle(pg,200)
            info=await pg.inner_text('#sheet'); ok(f'{tag}.4 정보 창', '4000 × 3000' in info and '4.6 MB' in info and 'DCIM/Camera' in info, info)
            if tag=='s22': await pg.screenshot(path=f'{SHOT}/s22_v1_07_info.png')
            await pg.evaluate("NV_back()")
            # 끌어 내려 닫기
            await T.swipe(W*0.5,H*0.3,W*0.52,H*0.7,steps=10,dt=8); await settle(pg,400)
            ok(f'{tag}.4 아래로 끌면 닫힘', await pg.evaluate("document.querySelector('#viewer').hidden"))
            # 뒤로가기 키
            r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[2].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
            await T.down([(r[0],r[1])]); await T.up(); await settle(pg,400)   # (시험 도구 쪽 특성: 끌어서 닫은 직후 첫 톡은 크롬이 삼킴 → 한 번 더)
            if await pg.evaluate("document.querySelector('#viewer').hidden"):
                await T.down([(r[0],r[1])]); await T.up(); await settle(pg,500)
            ok(f'{tag}.4 다시 열림', not await pg.evaluate("document.querySelector('#viewer').hidden"))
            ok(f'{tag}.4 뒤로가기=닫기', await pg.evaluate("NV_back()") is True and await pg.evaluate("document.querySelector('#viewer').hidden"))
            ok(f'{tag}.4 마지막엔 앱 뒤로(false)', await pg.evaluate("NV_back()") is False)
            ok(f'{tag}.4 오류 없음', not pg.errs, pg.errs)
            await pg.context.close()

        # 영상: 재생 단추
        pg=await newpage(b,360,780,3); await settle(pg,800)
        cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
        r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph .vd')[0].closest('.ph').getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
        await T.down([(r[0],r[1])]); await T.up(); await settle(pg,700)
        ok('4v 영상 크게 보기에 재생 단추', await pg.evaluate("!!document.querySelector('#strip .sl:nth-child(2) .pl')"))
        ok('4v 영상엔 원본 이미지 안 불러옴', not await pg.evaluate("!!document.querySelector('#strip .sl:nth-child(2) img.fl')"))
        await pg.screenshot(path=f'{SHOT}/s22_v1_08_video.png')
        await T.down([(180,390)]); await T.up(); await settle(pg,300)
        calls=await pg.evaluate("window.__m.calls"); ok('4v 재생 단추 → play 호출', any(c[0]=='play' for c in calls), calls)
        await pg.context.close()

        # ---------------- 5. 고르기(공유·삭제) ----------------
        pg=await newpage(b,360,780,3); await settle(pg,800)
        cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
        r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[0].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
        await T.down([(r[0],r[1])]); await asyncio.sleep(.62); await T.up(); await settle(pg,300)
        ok('5 길게 누르면 고르기 시작', await pg.evaluate("S.selMode") and await pg.evaluate("S.sel.size")==1)
        ok('5 크게 보기는 안 열림', await pg.evaluate("document.querySelector('#viewer').hidden"))
        for i in (1,2):
            r=await pg.evaluate("(i=>{const c=document.querySelectorAll('.ph')[i].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})(%d)"%i)
            await T.down([(r[0],r[1])]); await T.up(); await asyncio.sleep(.25)
        ok('5 3장 고름', await pg.evaluate("S.sel.size")==3)
        ok('5 제목 3개 선택', await pg.inner_text('#title')=='3개 선택')
        await pg.screenshot(path=f'{SHOT}/s22_v1_09_select.png')
        await pg.click('#selShare'); await pg.click('#selDel'); await pg.wait_for_timeout(100)
        calls=await pg.evaluate("window.__m.calls")
        sh=[c for c in calls if c[0]=='share']; dl=[c for c in calls if c[0]=='del']
        ok('5 공유에 3장', sh and len(sh[0][1].split(','))==3, calls); ok('5 삭제에 3장', dl and len(dl[0][1].split(','))==3, calls)
        n0=await pg.evaluate("S.ids.length"); await pg.evaluate("NV_deleted(true)"); await settle(pg,400)
        ok('5 삭제 확인 뒤 3장 사라지고 고르기 끝', await pg.evaluate("S.ids.length")==n0-3 and not await pg.evaluate("S.selMode"))
        # 취소 / 머리글 선택
        r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[0].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
        await T.down([(r[0],r[1])]); await asyncio.sleep(.62); await T.up(); await settle(pg,200)
        await pg.click('.gh .hk'); await settle(pg,200)
        g0=await pg.evaluate("L.groups[0].to-L.groups[0].from"); ok('5 날짜 머리글 동그라미로 그날 전부 고르기', await pg.evaluate("S.sel.size")==g0, g0)
        await pg.click('#btnCancel'); await settle(pg,200)
        ok('5 취소하면 고르기 끝', not await pg.evaluate("S.selMode") and await pg.evaluate("S.sel.size")==0)
        await pg.context.close()

        # ---------------- 6. 허락 상태 ----------------
        pg=await newpage(b,360,780,3,perm={'level':'none','asked':False,'blocked':False}); await settle(pg,700)
        ok('6 허락 없음: 안내 글', '사진을 보려면 허락이 필요해요' in await pg.inner_text('#msg'))
        calls=await pg.evaluate("window.__m.calls"); ok('6 처음 열면 허락창 요청', any(c[0]=='askPerm' for c in calls), calls)
        await pg.screenshot(path=f'{SHOT}/s22_v1_10_perm_none.png')
        await pg.click('#mAsk'); calls=await pg.evaluate("window.__m.calls"); ok('6 허용하기 단추', sum(1 for c in calls if c[0]=='askPerm')>=2)
        await pg.evaluate("window.__m.perm={level:'full',asked:true,blocked:false}; NV_perm()"); await settle(pg,900)
        ok('6 허락하면 사진이 나옴', await pg.eval_on_selector_all('.ph','e=>e.length')>10)
        await pg.context.close()
        pg=await newpage(b,360,780,3,perm={'level':'none','asked':True,'blocked':True}); await settle(pg,600)
        ok('6 다시 안 묻는 상태: 설정 열기', '설정 열기' in await pg.inner_text('#mAsk'))
        await pg.click('#mAsk'); calls=await pg.evaluate("window.__m.calls"); ok('6 설정 열기 호출', any(c[0]=='openAppSettings' for c in calls), calls)
        await pg.context.close()
        pg=await newpage(b,360,780,3,perm={'level':'partial','asked':True,'blocked':False},n=180); await settle(pg,800)
        ok('6 일부만 허용: 알림줄 보임', not await pg.evaluate("document.querySelector('#banner').hidden"))
        await pg.screenshot(path=f'{SHOT}/s22_v1_11_perm_partial.png')
        await pg.click('#bMore'); await pg.click('#bAll'); calls=await pg.evaluate("window.__m.calls")
        ok('6 더 고르기=허락창, 모두 허용=설정', any(c[0]=='askPerm' for c in calls) and any(c[0]=='openAppSettings' for c in calls), calls)
        await pg.context.close()
        pg=await newpage(b,360,780,3,n=0); await settle(pg,600)
        ok('6 사진 0장: 빈 안내', '아직 사진이 없어요' in await pg.inner_text('#msg'))
        await pg.screenshot(path=f'{SHOT}/s22_v1_12_empty.png')
        await pg.context.close()

        # ---------------- 7. 설정·버전 ----------------
        pg=await newpage(b,360,780,3); await settle(pg,700)
        await pg.click('#btnSet'); await settle(pg,300)
        foot=await pg.inner_text('#foot'); ok(f'7 설정 맨 아래 버전 줄 「{foot}」', foot=='버전 v1 (1)', foot)
        last=await pg.evaluate("(()=>{const k=[...document.querySelector('#sheet').children]; return k[k.length-1].id})()"); ok('7 버전 줄이 맨 아래', last=='foot', last)
        await pg.screenshot(path=f'{SHOT}/s22_v1_13_settings.png')
        await pg.click('[data-c="3"]'); await settle(pg,300)
        w3=await pg.evaluate("document.querySelectorAll('.ph')[0].getBoundingClientRect().width"); ok(f'7 3장씩 보기 {w3:.0f}px', 115<w3<125, w3)
        await pg.click('[data-c="5"]'); await settle(pg,300)
        w5=await pg.evaluate("document.querySelectorAll('.ph')[0].getBoundingClientRect().width"); ok(f'7 5장씩 보기 {w5:.0f}px', 68<w5<75, w5)
        ok('7 설정에 사진 크게 쓰는 말에 「유니」 없음', '유니' not in await pg.inner_text('body'))
        await pg.evaluate("NV_back()"); ok('7 뒤로가기로 설정 닫힘', await pg.evaluate("document.querySelector('#overlay').hidden"))
        await pg.context.close()

        # ---------------- 8. 다른 앱에서 사진 열기 ----------------
        pg=await newpage(b,360,780,3,pending={'view':{'x':'3'}}); await settle(pg,800)
        ok('8 외부 사진: 바로 크게 보기', not await pg.evaluate("document.querySelector('#viewer').hidden"))
        ok('8 외부 사진: 삭제·정보 단추 숨김', await pg.evaluate("document.querySelector('#vDel').hidden && document.querySelector('#vInfo').hidden"))
        await pg.click('#vShare'); calls=await pg.evaluate("window.__m.calls"); ok('8 외부 사진 공유', any(c[0]=='shareExt' for c in calls), calls)
        await pg.screenshot(path=f'{SHOT}/s22_v1_14_external_view.png')
        await pg.evaluate("NV_back()"); calls=await pg.evaluate("window.__m.calls"); ok('8 닫으면 앱도 같이 닫기 호출', any(c[0]=='closeIfExternal' for c in calls), calls)
        await pg.context.close()
        pg=await newpage(b,360,780,3,pending={'view':{'id':9012,'kind':1}}); await settle(pg,1000)
        ok('8 목록 속 사진 열기: 크게 보기+옆으로 넘기기', not await pg.evaluate("document.querySelector('#viewer').hidden") and await pg.evaluate("V.list.length")==2400 and await pg.evaluate("S.ids[V.list[V.pos]]")==9012)
        await pg.context.close()

        # ---------------- 8b. 가로 화면 ----------------
        pg=await newpage(b,780,360,3,inset=(0,0)); await settle(pg,800)
        await pg.evaluate("""()=>{const r=document.documentElement.style;r.setProperty('--sal','32px');r.setProperty('--sar','24px')}"""); await pg.wait_for_timeout(300)
        cols=await pg.evaluate("L.cols"); ok(f'8b 가로 화면은 열이 늘어남({cols})', cols>=7, cols)
        ok('8b 가로 화면 제목·단추 안 잘림', await pg.evaluate("(()=>{const r=document.querySelector('#btnSet').getBoundingClientRect();return r.right<=innerWidth-20&&r.left>0})()"))
        await pg.screenshot(path=f'{SHOT}/land_v1_15_landscape_photos.png')
        cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
        r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[1].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
        await T.down([(r[0],r[1])]); await T.up(); await settle(pg,700)
        ok('8b 가로 화면에서도 크게 보기', not await pg.evaluate("document.querySelector('#viewer').hidden"))
        await pg.screenshot(path=f'{SHOT}/land_v1_16_landscape_viewer.png')
        ok('8b 가로 오류 없음', not pg.errs, pg.errs)
        await pg.context.close()

        # ---------------- 9. 글자 대비(AA) ----------------
        pg=await newpage(b,360,780,3); await settle(pg,800)
        async def cr(sel, bgsel=None, bg=None):
            info=await pg.evaluate("""([sel])=>{const e=document.querySelector(sel); if(!e) return null; const cs=getComputedStyle(e); return {color:cs.color,size:cs.fontSize,weight:cs.fontWeight}}""",[sel])
            return info
        BG=(5,4,15)
        checks=[('#title',BG),('#cnt',BG),('.gh b',BG),('.gh i',BG)]
        for sel,bg in checks:
            i=await cr(sel); c=parse_rgb(i['color']); r_=contrast(c[:3],bg); ok(f'9 대비 {sel} {r_:.1f}:1 (≥4.5)', r_>=4.5, i)
        # 영상 시간 칩(밝은 사진 위): 칩 배경이 .72 불투명 → 최악(흰 사진)에서 계산
        chip=parse_rgb(await pg.evaluate("getComputedStyle(document.querySelector('.vd')).backgroundColor")); txt=parse_rgb(await pg.evaluate("getComputedStyle(document.querySelector('.vd')).color"))
        worst=tuple(int(chip[k]*chip[3]+255*(1-chip[3])) for k in range(3)); r_=contrast(txt[:3],worst); ok(f'9 영상 시간 칩(흰 사진 위 최악) {r_:.1f}:1', r_>=4.5, r_)
        # 탭
        for sel,bg in [('#tabA',(24,22,50)),('#tabP',(111,211,255))]:
            i=await cr(sel); c=parse_rgb(i['color']); r_=contrast(c[:3],bg if sel=='#tabA' else (143,107,255)); ok(f'9 대비 {sel} {r_:.1f}:1', r_>=4.5, i)
        await pg.click('#btnSet'); await settle(pg,300)
        for sel in ['#sheet h2','#sheet .card b','#sheet .card p','#sheet .sec','#foot']:
            i=await cr(sel); c=parse_rgb(i['color']); r_=contrast(c[:3],(16,14,38)); ok(f'9 대비 {sel} {r_:.1f}:1', r_>=4.5, i)
        await pg.context.close()
        await b.close()
    srv.shutdown()
    bad=[k for k,v in res.items() if not v]
    print('\n결과:',len(res)-len(bad),'/',len(res),'통과'); 
    if bad: print('실패:',bad); sys.exit(1)
asyncio.run(run())
