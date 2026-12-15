#!/usr/bin/env python3
"""뉴니버스 갤러리 v2: 빠른 편집(자르기·회전·밝기·가리기 → 사본 저장), 즐겨찾기, 한 줄 메모·찾기, 캡처·문서 모아 보기.
가짜 다리(NVGal)·가짜 사진 서버로 화면을 열어 동작을 확인하고, 미리보기와 안드로이드 저장 계산(EditEngine.java)이 같은지 비교해요.
v1 기능은 playwright_gallery_v1.py로 따로 시험해요."""
import asyncio, io, json, os, re, sys, time, subprocess, http.server, threading, functools, colorsys
from PIL import Image, ImageChops, ImageStat
from playwright.async_api import async_playwright
sys.path.insert(0, os.path.dirname(__file__))
import mkphotos

PORT=18474
HERE=os.path.dirname(os.path.abspath(__file__))
ROOT=os.path.abspath(os.path.join(HERE,'..','assets'))
SRC=os.path.abspath(os.path.join(HERE,'..','src','kr','newniverse','gallery'))
IMG=os.environ.get('NV_GAL_IMG','/workspace/nvtmp/gal/img')
SHOT=os.environ.get('NV_GAL_SHOTS','/workspace/nvtmp/gallery-v2-shots')
TMP='/workspace/nvtmp/galv2/cmp'
os.makedirs(SHOT,exist_ok=True); os.makedirs(TMP,exist_ok=True)
if not os.path.exists(IMG+'/p00.jpg'): mkphotos.build()
res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+(('  '+str(extra)[:400]) if extra is not None and not v else ''), flush=True)

MOCK=r'''
(function(){
const _Date=Date, _T=new _Date(2026,11,3,19,40,0).getTime();
class FakeDate extends _Date{constructor(...a){ if(a.length===0) super(_T); else super(...a);} static now(){return _T}}
FakeDate.parse=_Date.parse; FakeDate.UTC=_Date.UTC; Date=FakeDate;
function rng(s){ return ()=>{ s|=0; s=s+0x6D2B79F5|0; let t=Math.imul(s^s>>>15,1|s); t=t+Math.imul(t^t>>>7,61|t)^t; return ((t^t>>>14)>>>0)/4294967296; } }
const N=window.__N!=null?window.__N:1200, R=rng(11);
const BK=[[101,'카메라'],[102,'스크린샷'],[103,'다운로드'],[104,'카카오톡'],[105,'사진'],[106,'화면 녹화'],[107,'뉴니버스 편집']];
const items=[]; let id=9000;
const day0=new _Date(2026,11,3,0,0,0).getTime()/1000;
const OFF=[0,1,2,4,5,6,9,10,13,20,23,31], CNT=[6,4,9,3,1,12,5,2,7,3,4,5];
const P2=n=>String(n).padStart(2,'0');
function stamp(ts){ const d=new _Date(ts*1000); return d.getFullYear()+P2(d.getMonth()+1)+P2(d.getDate())+'_'+P2(d.getHours())+P2(d.getMinutes())+P2(d.getSeconds()); }
function mk(ts){ const r=R(); const b=r<.6?0:r<.8?1:r<.9?2:r<.96?3:5; const kind=(b===0&&R()<.07)||b===5?3:1; const i=id++; ts=Math.floor(ts);
  let cls=0, name;
  if(b===0) name=stamp(ts)+(kind===3?'.mp4':'.jpg');
  else if(b===1){ name='Screenshot_'+stamp(ts).replace('_','-')+'_카카오톡.jpg'; cls=1; }
  else if(b===2){ if(i%3===0){ name='receipt_scan_'+i+'.jpg'; cls=2; } else name='IMG_'+i+'.jpg'; }
  else if(b===3) name='KakaoTalk_'+stamp(ts)+'.jpg';
  else name='Screen_recording_'+stamp(ts)+'.mp4';
  items.push([i,kind,ts,b,kind===3?Math.floor(5+R()*140):0,cls,name]); }
for(let g=0;g<OFF.length;g++){ const n=CNT[g]; const maxH=g===0?15.3:22; for(let k=0;k<n;k++) mk(day0-OFF[g]*86400+(maxH*3600)*(1-k/n)*0.98+600); }
let t=day0-40*86400;
while(items.length<N){ mk(t); t-=(R()<.35?900+R()*9000:20000+R()*160000); }
items.length=Math.min(items.length,N);
const notes=window.__NOTES||{};
let saved=0;
function clean(s){ s=String(s==null?'':s).replace(/[\r\n\t]/g,' ').trim().replace(/ {2,}/g,' '); return [...s].slice(0,80).join(''); }
function tidy(id){ const n=notes[id]; if(n&&!n[0]&&n[1]<0&&!n[2]) delete notes[id]; }
window.__m={perm:{level:'full',asked:true,blocked:false},items,calls:[],pending:'{}',notes};
window.NVGal={
  appVer:()=>JSON.stringify({vn:'2-test',vc:2,label:'버전 v2 (2)'}),
  pending:()=>{const p=window.__m.pending;window.__m.pending='{}';return p},
  perm:()=>JSON.stringify(window.__m.perm),
  askPerm:()=>{window.__m.calls.push(['askPerm'])},
  openAppSettings:()=>{window.__m.calls.push(['openAppSettings'])},
  list:()=>window.__m.perm.level==='none'?'{"n":0,"b":[],"i":[]}':JSON.stringify({n:items.length,b:BK,i:items}),
  info:(k,id)=>{ const it=items.find(x=>x[0]===+id)||[0,1,0,0,0,0,'x.jpg']; return JSON.stringify({ok:true,name:it[6],size:2412345,mime:+k===3?'video/mp4':'image/jpeg',w:1200,h:900,ts:it[2],path:['DCIM/Camera/','Pictures/Screenshots/','Download/','Pictures/KakaoTalk/','Pictures/','Movies/','Pictures/Newniverse/'][it[3]],dur:+k===3?37:0}); },
  share:(ids,m)=>{window.__m.calls.push(['share',ids,m])},
  edit:(k,id,m)=>{window.__m.calls.push(['edit',k,id,m])},
  play:(id)=>{window.__m.calls.push(['play',id])},
  del:(ids)=>{window.__m.calls.push(['del',ids])},
  closeIfExternal:()=>{window.__m.calls.push(['closeIfExternal'])},
  shareExt:(t)=>{window.__m.calls.push(['shareExt',t])},
  editExt:(t)=>{window.__m.calls.push(['editExt',t])},
  notes:()=>JSON.stringify(notes),
  setFav:(ids,on)=>{ window.__m.calls.push(['setFav',ids,on]); ids.split(',').forEach(p=>{ const id=p.split(':').pop(); const n=notes[id]||(notes[id]=[0,-1,'']); n[0]=on?1:0; tidy(id); }); return true; },
  setDoc:(id,v)=>{ window.__m.calls.push(['setDoc',id,v]); const n=notes[id]||(notes[id]=[0,-1,'']); n[1]=v<0?-1:v>0?1:0; tidy(id); return true; },
  setMemo:(id,m)=>{ window.__m.calls.push(['setMemo',id,m]); const n=notes[id]||(notes[id]=[0,-1,'']); n[2]=clean(m); const r=n[2]; tidy(id); return r; },
  saveEdit:(k,id,spec)=>{ window.__m.calls.push(['saveEdit',k,id,spec]);
    if(window.__saveFail){ setTimeout(()=>NV_saved({ok:false}),200); return; }
    setTimeout(()=>{ const nid=99001+saved++; items.unshift([nid,1,Math.floor(Date.now()/1000),6,0,0,'NV_20261203_194000_00'+saved+'.jpg']); NV_saved({ok:true,id:nid}); },300); },
  saveEditExt:(tok,spec)=>{ window.__m.calls.push(['saveEditExt',tok,spec]); setTimeout(()=>NV_saved({ok:true,id:99500}),250); }
};
})();
'''

_cache={}
def photo(i):
    i%=24
    if i not in _cache: _cache[i]=Image.open(f'{IMG}/p{i:02d}.jpg').convert('RGB')
    return _cache[i]
def thumb_bytes(idn,s):
    im=photo(idn).copy(); im.thumbnail((s,s)); b=io.BytesIO(); im.save(b,'WEBP',quality=75); return b.getvalue()
_full={}
def full_bytes(idn):
    k=idn%24
    if k not in _full: b=io.BytesIO(); photo(k).save(b,'JPEG',quality=92); _full[k]=b.getvalue()
    return _full[k]
async def route(r):
    u=r.request.url; m=re.match(r'https://nvmedia\.invalid/(t|f|x)/(?:(\d+)/(\d+)|(\d+))(?:\?s=(\d+))?',u)
    if not m: await r.fulfill(status=404,body=b''); return
    if m.group(1)=='t': await r.fulfill(status=200,content_type='image/webp',body=thumb_bytes(int(m.group(3)),int(m.group(5) or 256)))
    elif m.group(1)=='f': await r.fulfill(status=200,content_type='image/jpeg',body=full_bytes(int(m.group(3))))
    else: await r.fulfill(status=200,content_type='image/jpeg',body=full_bytes(int(m.group(4))))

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
def is_orange(r,g,b,a=1.0):
    if a<0.05: return False
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255); h*=360
    return 12<=h<=52 and s>=0.45 and 0.3<=l<=0.85

async def newpage(b,W,H,dpr,n=1200,pending=None,notes=None,inset=(32,24)):
    ctx=await b.new_context(viewport={'width':W,'height':H},device_scale_factor=dpr,has_touch=True,is_mobile=True,locale='ko-KR')
    pg=await ctx.new_page(); await ctx.route('https://nvmedia.invalid/**',route)
    errs=[]; pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('console',lambda m: errs.append(m.text) if m.type=='error' and 'Failed to load resource' not in m.text else None)
    pre=f'window.__N={n};'+(f'window.__NOTES={json.dumps(notes)};' if notes else '')
    await pg.add_init_script(pre+MOCK+(f"window.__m.pending={json.dumps(json.dumps(pending))};" if pending else ""))
    await pg.goto(f'http://127.0.0.1:{PORT}/www/index.html'); await pg.wait_for_timeout(50)
    await pg.evaluate("""([t,b])=>{const r=document.documentElement.style;r.setProperty('--sat',t+'px');r.setProperty('--sab',b+'px')}""", list(inset))
    pg.errs=errs
    return pg
async def settle(pg,ms=600): await pg.wait_for_timeout(ms)
class Touch:
    def __init__(s,cdp): s.c=cdp
    async def down(s,pts): await s.c.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x,'y':y,'id':i} for i,(x,y) in enumerate(pts)]})
    async def move(s,pts): await s.c.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':x,'y':y,'id':i} for i,(x,y) in enumerate(pts)]})
    async def up(s): await s.c.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
    async def swipe(s,x0,y0,x1,y1,steps=10,dt=8,hold=0):
        await s.down([(x0,y0)])
        if hold: await asyncio.sleep(hold/1000)
        for k in range(1,steps+1):
            await s.move([(x0+(x1-x0)*k/steps,y0+(y1-y0)*k/steps)]); await asyncio.sleep(dt/1000)
        await s.up()
async def mdrag(pg,x0,y0,x1,y1,steps=12):
    await pg.mouse.move(x0,y0); await pg.mouse.down()
    for k in range(1,steps+1): await pg.mouse.move(x0+(x1-x0)*k/steps,y0+(y1-y0)*k/steps); await asyncio.sleep(0.008)
    await pg.mouse.up()
async def calls(pg): return await pg.evaluate("window.__m.calls")
async def clear_calls(pg): await pg.evaluate("window.__m.calls.length=0")
async def open_pos(pg,pos):
    await pg.evaluate(f"openViewer(S.list,{pos},false)"); await settle(pg,500)
async def toast(pg): return await pg.evaluate("document.querySelector('#toast').classList.contains('on')?document.querySelector('#toast').textContent:''")
async def stage_rect(pg): return await pg.evaluate("(()=>{const r=document.querySelector('#stage').getBoundingClientRect();return {x:r.x+E.disp.x,y:r.y+E.disp.y,w:E.disp.w,h:E.disp.h}})()")
async def wait_ready(pg):
    for _ in range(60):
        if await pg.evaluate("E.ready"): return True
        await pg.wait_for_timeout(100)
    return False

def java_apply(img_path,spec_json,out_path):
    jv=os.path.join(os.environ.get('JAVA_HOME',os.path.expanduser('~/jdk')),'bin')
    out='/tmp/nvgal-jvm2'; os.makedirs(out,exist_ok=True)
    subprocess.run([jv+'/javac','-encoding','UTF-8','-d',out,SRC+'/EditEngine.java',HERE+'/jvm/ApplySpec.java'],check=True)
    sp=TMP+'/spec.json'; open(sp,'w').write(spec_json)
    r=subprocess.run([jv+'/java','-Djava.awt.headless=true','-cp',out,'kr.newniverse.gallery.ApplySpec',img_path,sp,out_path],capture_output=True,text=True)
    return r.stdout.strip()+r.stderr.strip()
def mad(a,b):
    d=ImageChops.difference(a.convert('RGB'),b.convert('RGB')); st=ImageStat.Stat(d); return sum(st.mean)/3

async def run():
    srv=serve()
    async with async_playwright() as p:
        b=await p.chromium.launch(executable_path='/usr/bin/google-chrome')
        W,H=360,780
        # ================= A. 거르기 칩: 전체·즐겨찾기·캡처·문서 =================
        pg=await newpage(b,W,H,3); await settle(pg,900)
        ok('A 칩 3개 보임', await pg.evaluate("!document.querySelector('#chips').hidden && document.querySelectorAll('#chips .chip').length===3"))
        chips=await pg.eval_on_selector_all('#chips .chip','e=>e.map(x=>x.textContent)')
        ok('A 칩 글자 전체·즐겨찾기·캡처·문서', chips[0]=='전체' and chips[1].startswith('즐겨찾기') and chips[2].startswith('캡처·문서'), chips)
        exp_doc=await pg.evaluate("window.__m.items.filter(r=>r[1]===1&&r[5]>0).length")
        ok(f'A 캡처·문서 개수 = 자동 분류 수({exp_doc})', chips[2].endswith(f'{exp_doc:,}'), chips[2])
        await pg.click('[data-f="doc"]'); await settle(pg,500)
        ok('A 캡처·문서: 제목 바뀜', await pg.inner_text('#title')=='캡처·문서')
        lst=await pg.evaluate("S.list.map(k=>[S.cls[k],S.kinds[k],S.name[k]])")
        ok(f'A 캡처·문서: 목록 {len(lst)}장이 모두 캡처/문서 사진', len(lst)==exp_doc and all(c>0 and k==1 for c,k,_ in lst), lst[:5])
        ok('A 캡처·문서: 화면 캡처와 영수증 둘 다 포함', any('Screenshot' in n for _,_,n in lst) and any('receipt' in n for _,_,n in lst))
        ok('A 캡처·문서: 동영상은 빠짐', all(k!=3 for _,k,_ in lst))
        await pg.screenshot(path=f'{SHOT}/s22_v2_01_filter_capture_doc.png')
        await pg.click('[data-f="fav"]'); await settle(pg,400)
        ok('A 즐겨찾기 비었을 때 안내', await pg.evaluate("!document.querySelector('#msg').hidden") and '즐겨찾기한 사진이 없어요' in await pg.inner_text('#msg'))
        ok('A 즐겨찾기 안내 그림은 하트 선 아이콘(별 없음)', await pg.evaluate("document.querySelector('#msg svg path').getAttribute('d').startsWith('M12 19.6')"))
        ok('A 뒤로 가기 → 전체로', await pg.evaluate("NV_back()") and await pg.evaluate("S.filter")=='all')
        ok('A 오류 없음', not pg.errs, pg.errs)

        # ================= B. 즐겨찾기: 크게 보기에서 켜고 끄기 =================
        pos=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===1)")
        await open_pos(pg,pos); id0=await pg.evaluate("V.ssl[1].item.id")
        btns=await pg.eval_on_selector_all('#vbot .vb:not([hidden])','e=>e.map(x=>x.textContent)')
        ok('B 아래 단추 공유·편집·QR 읽기·즐겨찾기·메모·삭제 (v3: QR 읽기 추가)', btns==['공유','편집','QR 읽기','즐겨찾기','메모','삭제'], btns)
        ok('B 위쪽에 정보 단추', await pg.evaluate("!document.querySelector('#vInfo').hidden && document.querySelector('#vtop').contains(document.querySelector('#vInfo'))"))
        lay=await pg.evaluate("""()=>{const bs=[...document.querySelectorAll('#vbot .vb:not([hidden])')].map(b=>b.getBoundingClientRect()); let ov=false; for(let i=1;i<bs.length;i++) if(bs[i].left<bs[i-1].right-0.5) ov=true; const sp=[...document.querySelectorAll('#vbot .vb span')].filter(s=>s.offsetParent).every(s=>s.scrollWidth<=s.clientWidth+1); return {ov,in:bs.every(r=>r.left>=0&&r.right<=innerWidth),sp,minw:Math.min(...bs.map(r=>r.width))}}""")
        ok(f'B 360px에서 6개 단추 안 겹치고 글자 안 잘림 {lay}', not lay['ov'] and lay['in'] and lay['sp'] and lay['minw']>=56, lay)
        await clear_calls(pg); await pg.click('#vFav'); await settle(pg,200)
        c=await calls(pg)
        ok('B 즐겨찾기 누르면 폰에 저장 호출', any(x[0]=='setFav' and x[1]==f'1:{id0}' and x[2] is True for x in c), c)
        ok('B 단추가 켜짐 상태(하이라이트·aria-pressed)', await pg.evaluate("document.querySelector('#vFav').classList.contains('on') && document.querySelector('#vFav').getAttribute('aria-pressed')==='true'"))
        ok('B 켜진 글자 「즐겨찾기됨」', '즐겨찾기됨' in await pg.inner_text('#vFav'))
        ok('B 알림 「즐겨찾기에 넣었어요」', '즐겨찾기에 넣었어요' in await toast(pg))
        col=await pg.evaluate("getComputedStyle(document.querySelector('#vFav')).color")
        ok(f'B 켜진 색은 하늘색 계열({col})', parse_rgb(col)[:3]==(111,211,255), col)
        await pg.screenshot(path=f'{SHOT}/s22_v2_02_viewer_fav.png')
        await pg.evaluate("closeViewer()"); await settle(pg,400)
        ok('B 목록 칸에 하트 표시', await pg.evaluate(f"!!document.querySelector('.ph[data-p=\"{pos}\"] .fv')"))
        ok('B 칩 즐겨찾기 1', (await pg.inner_text('[data-f="fav"]')).endswith('1'))
        await pg.click('[data-f="fav"]'); await settle(pg,400)
        ok('B 즐겨찾기 모아 보기에 1장', await pg.evaluate("S.list.length")==1 and await pg.evaluate("S.ids[S.list[0]]")==id0)
        await open_pos(pg,0); await pg.click('#vFav'); await settle(pg,200)
        ok('B 다시 누르면 꺼짐', not await pg.evaluate("document.querySelector('#vFav').classList.contains('on')") and '빼었' not in await toast(pg) and '뺐어요' in await toast(pg))
        ok('B 끈 사진은 보는 동안 사라지지 않음', await pg.evaluate("V.open && V.ssl[1].item.id")==id0)
        await pg.evaluate("closeViewer()"); await settle(pg,400)
        ok('B 닫으면 즐겨찾기 목록에서 빠짐', await pg.evaluate("S.list.length")==0 and await pg.evaluate("!document.querySelector('#msg').hidden"))
        await pg.click('[data-f="all"]'); await settle(pg,300)

        # ================= C. 즐겨찾기: 목록에서 여러 장 =================
        await pg.evaluate("document.querySelector('#sc').scrollTop=0"); await settle(pg,300)
        r=await pg.evaluate("(()=>{const c=document.querySelectorAll('.ph')[0].getBoundingClientRect();return [c.x+c.width/2,c.y+c.height/2]})()")
        cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
        await T.down([(r[0],r[1])]); await asyncio.sleep(0.65); await T.up(); await settle(pg,300)
        ok('C 길게 누르면 고르기', await pg.evaluate("S.selMode && S.sel.size===1"))
        await pg.click('.ph[data-p="1"]'); await pg.click('.ph[data-p="2"]'); await settle(pg,200)
        ok('C 3장 고름', await pg.evaluate("S.sel.size")==3)
        sb=await pg.evaluate("""()=>{const bs=[...document.querySelectorAll('#selbar .tb')].map(b=>b.getBoundingClientRect()); const bar=document.querySelector('#selbar').getBoundingClientRect(); return {n:bs.length,l:bar.left,r:bar.right,W:innerWidth,txt:[...document.querySelectorAll('#selbar .tb')].map(b=>b.textContent)}}""")
        ok(f'C 고르기 막대: 공유·즐겨찾기·삭제가 화면 안 {sb}', sb['n']==3 and sb['l']>=0 and sb['r']<=sb['W'] and sb['txt']==['공유','즐겨찾기','삭제'], sb)
        await pg.screenshot(path=f'{SHOT}/s22_v2_03_select_fav.png')
        await clear_calls(pg); await pg.click('#selFav'); await settle(pg,300)
        c=await calls(pg)
        ok('C 여러 장 한 번에 즐겨찾기 저장', any(x[0]=='setFav' and len(x[1].split(','))==3 and x[2] is True for x in c), c)
        ok('C 알림 「3장을 즐겨찾기에 넣었어요」', '3장을 즐겨찾기에 넣었어요' in await toast(pg))
        ok('C 고르기 끝나고 칸 3개에 하트', await pg.evaluate("document.querySelectorAll('.ph .fv').length")==3 and not await pg.evaluate("S.selMode"))
        await T.down([(r[0],r[1])]); await asyncio.sleep(0.65); await T.up(); await settle(pg,300)
        if not await pg.evaluate("S.selMode"):  # (시험 도구 특성: 앞 동작 뒤 첫 톡을 크롬이 삼킬 때가 있어 한 번 더)
            await T.down([(r[0],r[1])]); await asyncio.sleep(0.65); await T.up(); await settle(pg,300)
        await pg.click('.ph[data-p="1"]'); await pg.click('.ph[data-p="2"]'); await settle(pg,200)
        ok('C 모두 즐겨찾기면 단추가 「즐겨찾기 빼기」', '즐겨찾기 빼기' in await pg.inner_text('#selFav'), await pg.inner_text('#selFav'))
        await pg.click('#selFav'); await settle(pg,300)
        ok('C 빼기 하면 하트 없어짐', await pg.evaluate("document.querySelectorAll('.ph .fv').length")==0)
        await cdp.detach()

        # ================= D. 한 줄 메모 =================
        await open_pos(pg,pos); idm=await pg.evaluate("V.ssl[1].item.id")
        await pg.click('#vMemo'); await settle(pg,200)
        ok('D 메모 창 열림(위쪽, 키보드에 안 가림)', await pg.evaluate("!document.querySelector('#dlg').hidden && document.querySelector('#dlgbox').getBoundingClientRect().bottom < innerHeight*0.6"))
        ok('D 입력칸에 바로 커서', await pg.evaluate("document.activeElement && document.activeElement.id==='mIn'"))
        await pg.fill('#mIn','  관리비   영수증 11월  ')
        ok('D 글자 수 표시', '/ 80' in await pg.inner_text('#mCnt'))
        await pg.screenshot(path=f'{SHOT}/s22_v2_04_memo_dialog.png')
        await clear_calls(pg); await pg.click('#mOk'); await settle(pg,200)
        c=await calls(pg)
        ok('D 저장 호출', any(x[0]=='setMemo' and x[1]==str(idm) for x in c), c)
        ok('D 메모 칩이 사진 위에 보임', await pg.evaluate("!document.querySelector('#vmemo').hidden") and await pg.inner_text('#vmemo')=='관리비 영수증 11월', await pg.inner_text('#vmemo'))
        ok('D 알림 「메모를 저장했어요」', '메모를 저장했어요' in await toast(pg))
        mm=await pg.evaluate("""()=>{const a=document.querySelector('#vmemo').getBoundingClientRect(), b=[...document.querySelectorAll('#vbot .vb')].map(x=>x.getBoundingClientRect()); return {gap:Math.min(...b.map(r=>r.top))-a.bottom}}""")
        ok(f'D 메모 칩이 아래 단추와 안 겹침 {mm}', mm['gap']>=0, mm)
        await pg.screenshot(path=f'{SHOT}/s22_v2_05_viewer_memo.png')
        await pg.click('#vInfo'); await settle(pg,250)
        info=await pg.inner_text('#sheet')
        ok('D 정보 창에 메모', '관리비 영수증 11월' in info and '메모 고치기' in info, info)
        await pg.click('#imEdit'); await settle(pg,150)
        await pg.fill('#mIn','관리비 영수증 11월 확인함'); await pg.press('#mIn','Enter'); await settle(pg,200)
        ok('D 정보 창에서 고치기(엔터로 저장)', '관리비 영수증 11월 확인함' in await pg.inner_text('#sheet') and await pg.evaluate("document.querySelector('#dlg').hidden"))
        long='가'*120
        await pg.click('#imEdit'); await settle(pg,150)
        ml=await pg.evaluate("document.querySelector('#mIn').maxLength")
        ok('D 메모는 80자까지', ml==80, ml)
        await pg.click('#mNo'); await settle(pg,100)
        await pg.evaluate("closeOv()")

        # ================= E. 찾기 =================
        await pg.evaluate("closeViewer()"); await settle(pg,300)
        await pg.click('#btnSearch'); await settle(pg,200)
        ok('E 찾기 칸 열림·커서', await pg.evaluate("!document.querySelector('#search').hidden && document.activeElement.id==='q'"))
        tb=await pg.evaluate("""()=>{const s=document.querySelector('#search').getBoundingClientRect(), x=document.querySelector('#btnQx').getBoundingClientRect(); return {s:[s.left,s.right],x:[x.left,x.right],W:innerWidth}}""")
        ok(f'E 찾기 칸·닫기 단추가 화면 안 {tb}', tb['s'][0]>=0 and tb['x'][1]<=tb['W'] and tb['s'][1]<=tb['x'][0]+1, tb)
        await pg.fill('#q','관리비'); await settle(pg,350)
        ok('E 메모 글자로 찾기 → 1장', await pg.evaluate("S.list.length")==1 and await pg.evaluate("S.ids[S.list[0]]")==idm)
        ok('E 찾은 수 「1장」', await pg.inner_text('#qn')=='1장')
        await pg.screenshot(path=f'{SHOT}/s22_v2_06_search_memo.png')
        n_shot=await pg.evaluate("window.__m.items.filter(r=>r[6].includes('Screenshot')).length")
        await pg.fill('#q','screenshot'); await settle(pg,350)
        ok(f'E 파일 이름으로 찾기(대소문자 무관) {n_shot}장', await pg.evaluate("S.list.length")==n_shot, await pg.evaluate("S.list.length"))
        md=await pg.evaluate("""(()=>{ const by={}; for(const r of window.__m.items){ const d=new Date(r[2]*1000); const k=(d.getMonth()+1)+'/'+d.getDate(); by[k]=(by[k]||0)+1; }
          for(const r of window.__m.items){ const d=new Date(r[2]*1000), m=d.getMonth()+1, x=d.getDate(); if(x<10&&m<11&&(by[m+'/'+(10+x)]||by[m+'/'+(20+x)])) return [m,x,by[m+'/'+x]]; } return null })()""")
        await pg.fill('#q',f'{md[0]}월 {md[1]}일'); await settle(pg,350)
        got=await pg.evaluate("S.list.map(k=>{const d=new Date(S.ts[k]*1000);return [d.getMonth()+1,d.getDate()]})")
        ok(f'E 날짜로 찾기 「{md[0]}월 {md[1]}일」 {md[2]}장(1{md[1]}일·2{md[1]}일 안 섞임)', len(got)==md[2] and all(m==md[0] and d==md[1] for m,d in got), (md,got[:8]))
        e4=await pg.evaluate("window.__m.items.filter(r=>{const d=new Date(r[2]*1000);return d.getFullYear()===2026&&d.getMonth()===11&&d.getDate()===2}).length")
        await pg.fill('#q','2026.12.02'); await settle(pg,350)
        ok(f'E 날짜 숫자 「2026.12.02」 {e4}장', await pg.evaluate("S.list.length")==e4 and e4>0)
        await pg.fill('#q','영수증 다운로드'); await settle(pg,350)
        r2=await pg.evaluate("S.list.map(k=>S.name[k])")
        ok(f'E 여러 낱말(그리고) 「영수증 다운로드」 {len(r2)}장', len(r2)>0 and all('receipt' in n for n in r2), r2[:5])
        await pg.fill('#q','없는말없는말'); await settle(pg,350)
        ok('E 없으면 안내', '찾는 사진이 없어요' in await pg.inner_text('#msg'))
        t0=await pg.evaluate("(()=>{const t=performance.now(); S.hay=null; for(let i=0;i<5;i++){ S.hay=null; searchFilter(curList(),'12월'); } return (performance.now()-t)/5})()")
        ok(f'E 찾기 속도 {t0:.1f}ms (1200장, <30ms)', t0<30, t0)
        ok('E 뒤로 가기 → 찾기 닫힘', await pg.evaluate("NV_back()") and not await pg.evaluate("S.searching") and await pg.evaluate("S.list.length")==await pg.evaluate("S.ids.length"))

        # ================= F. 캡처·문서 표시 고치기 =================
        cam=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===1&&S.cls[k]===0)")
        shot=await pg.evaluate("S.list.findIndex(k=>S.cls[k]===1)")
        d0=await pg.evaluate("S.cnt.doc")
        await open_pos(pg,cam); idc=await pg.evaluate("V.ssl[1].item.id")
        await pg.click('#vInfo'); await settle(pg,250)
        ok('F 일반 사진: 스위치 꺼짐 + 「자동 분류: 일반 사진」', not await pg.evaluate("document.querySelector('#idoc').classList.contains('on')") and '일반 사진' in await pg.inner_text('#idocWhy'))
        await pg.screenshot(path=f'{SHOT}/s22_v2_07_info_doc_toggle.png')
        await clear_calls(pg); await pg.click('#idoc'); await settle(pg,250)
        c=await calls(pg)
        ok('F 직접 넣기 → 저장 호출(1)', any(x[0]=='setDoc' and x[1]==str(idc) and x[2]==1 for x in c), c)
        ok('F 스위치 켜짐 + 「직접 넣었어요」 + 되돌리기 링크', await pg.evaluate("document.querySelector('#idoc').classList.contains('on')") and '직접 넣었어요' in await pg.inner_text('#idocWhy') and await pg.evaluate("!!document.querySelector('#idocAuto')"))
        await pg.evaluate("closeOv()"); await pg.evaluate("closeViewer()"); await settle(pg,300)
        ok('F 캡처·문서 수 +1', await pg.evaluate("S.cnt.doc")==d0+1)
        await open_pos(pg,shot); ids_=await pg.evaluate("V.ssl[1].item.id")
        await pg.click('#vInfo'); await settle(pg,250)
        ok('F 화면 캡처: 자동으로 켜짐', await pg.evaluate("document.querySelector('#idoc').classList.contains('on')") and '화면 캡처' in await pg.inner_text('#idocWhy'))
        await clear_calls(pg); await pg.click('#idoc'); await settle(pg,250)
        ok('F 잘못 분류 → 직접 빼기(0)', any(x[0]=='setDoc' and x[1]==str(ids_) and x[2]==0 for x in await calls(pg)))
        await pg.click('#idocAuto'); await settle(pg,250)
        ok('F 자동 분류로 되돌리기(-1)', any(x[0]=='setDoc' and x[2]==-1 for x in await calls(pg)) and await pg.evaluate("document.querySelector('#idoc').classList.contains('on')"))
        await pg.evaluate("closeOv()"); await pg.evaluate("closeViewer()"); await settle(pg,300)
        await pg.click('[data-f="doc"]'); await settle(pg,300)
        inlist=await pg.evaluate(f"S.list.some(k=>S.ids[k]==={idc})")
        ok('F 직접 넣은 카메라 사진이 캡처·문서에 보임', inlist)
        await pg.click('[data-f="all"]'); await settle(pg,200)
        # 앨범의 모아 보기
        await pg.click('#tabA'); await settle(pg,500)
        names=await pg.eval_on_selector_all('.al b','e=>e.map(x=>x.textContent)')
        ok('F 앨범 맨 앞 「즐겨찾기」「캡처·문서」', names[:2]==['즐겨찾기','캡처·문서'], names)
        await pg.screenshot(path=f'{SHOT}/s22_v2_08_albums_smart.png')
        await pg.click('.al[data-a="doc"]'); await settle(pg,400)
        ok('F 캡처·문서 앨범 열림', await pg.inner_text('#title')=='캡처·문서' and await pg.evaluate("S.list.length")==await pg.evaluate("S.cnt.doc"))
        await pg.evaluate("NV_back()"); await pg.evaluate("NV_back()"); await settle(pg,300)
        ok('F 오류 없음', not pg.errs, pg.errs)
        await pg.context.close()

        # ================= G. 빠른 편집 =================
        pg=await newpage(b,W,H,3); await settle(pg,900)
        pos=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===1&&S.bk[k]===0)")
        await open_pos(pg,pos); gid=await pg.evaluate("V.ssl[1].item.id"); n0=await pg.evaluate("S.ids.length")
        await pg.click('#vEdit'); ok('G 편집 → 빠른 편집 열림', await pg.evaluate("!document.querySelector('#editor').hidden"))
        ok('G 사진 불러옴', await wait_ready(pg))
        await settle(pg,200)
        tools=await pg.eval_on_selector_all('#etools .et','e=>e.map(x=>x.textContent)')
        ok('G 도구 자르기·회전·밝기·가리기', tools==['자르기','회전','밝기','가리기'], tools)
        top=await pg.evaluate("""()=>{const r=[...document.querySelectorAll('#etop > *')].map(e=>e.getBoundingClientRect()); return {in:r.every(x=>x.left>=0&&x.right<=innerWidth+0.5), ov:r.some((x,i)=>i&&x.left<r[i-1].right-0.5), txt:[...document.querySelectorAll('#etop button')].map(b=>b.textContent)}}""")
        ok(f'G 위 줄 취소·다른 앱·저장 안 겹침 {top}', top['in'] and not top['ov'] and top['txt']==['취소','다른 앱','저장'], top)
        sr=await stage_rect(pg)
        ok(f'G 사진이 편집 칸에 맞게 보임 {sr}', sr['w']>250 and sr['h']>150)
        await pg.screenshot(path=f'{SHOT}/s22_v2_09_editor_open.png')
        # 자르기: 1:1
        await pg.click('[data-r="1:1"]'); await settle(pg,100)
        cb=await pg.evaluate("(()=>{const r=document.querySelector('#cropbox').getBoundingClientRect();return [r.width,r.height]})()")
        ok(f'G 1:1 고르면 정사각형 틀 {cb}', abs(cb[0]-cb[1])<1.5, cb)
        await pg.click('[data-r="16:9"]'); await settle(pg,100)
        cb=await pg.evaluate("(()=>{const r=document.querySelector('#cropbox').getBoundingClientRect();return [r.width,r.height]})()")
        ok(f'G 16:9 틀 {cb}', abs(cb[0]/cb[1]-16/9)<0.02, cb)
        await pg.click('[data-r="4:3"]'); await settle(pg,100)
        await pg.click('[data-r="free"]'); await settle(pg,100)
        # 모서리 끌기(자유) — 손가락으로
        sr=await stage_rect(pg); c0=await pg.evaluate("E.crop.slice()")
        cdp=await pg.context.new_cdp_session(pg); T=Touch(cdp)
        bx,by=sr['x']+sr['w']-2, sr['y']+sr['h']-2
        await T.swipe(bx,by,bx-sr['w']*0.3,by-sr['h']*0.25,steps=10)
        await settle(pg,150); c1=await pg.evaluate("E.crop.slice()")
        ok(f'G 오른쪽 아래 모서리를 손가락으로 끌어 줄임 {c1}', c1[2]<0.8 and c1[3]<0.85 and abs(c1[0])<1e-9 and abs(c1[1])<1e-9, c1)
        # 가운데 끌어 옮기기
        cx,cy=sr['x']+sr['w']*c1[2]/2, sr['y']+sr['h']*c1[3]/2
        await T.swipe(cx,cy,cx+sr['w']*0.15,cy+sr['h']*0.1,steps=10); await settle(pg,150)
        c2=await pg.evaluate("E.crop.slice()")
        ok(f'G 가운데 끌면 틀이 옮겨짐(크기 그대로) {c2}', c2[0]>0.1 and c2[1]>0.05 and abs(c2[2]-c1[2])<1e-6 and abs(c2[3]-c1[3])<1e-6, c2)
        await T.swipe(cx+sr['w']*0.15,cy+sr['h']*0.1,cx+sr['w']*2,cy+sr['h']*2,steps=10); await settle(pg,150)
        c3=await pg.evaluate("E.crop.slice()")
        ok(f'G 사진 밖으로는 못 나감 {c3}', c3[0]+c3[2]<=1.0000001 and c3[1]+c3[3]<=1.0000001, c3)
        # 비율 유지 모서리 끌기
        await pg.click('[data-r="1:1"]'); await settle(pg,100)
        b0=await pg.evaluate("(()=>{const r=document.querySelector('#cropbox').getBoundingClientRect();return [r.left,r.top,r.right,r.bottom]})()")
        await T.swipe(b0[0]+3,b0[1]+3,b0[0]+60,b0[1]+20,steps=10); await settle(pg,150)
        cb=await pg.evaluate("(()=>{const r=document.querySelector('#cropbox').getBoundingClientRect();return [r.width,r.height,r.right,r.bottom]})()")
        ok(f'G 1:1에서 모서리 끌어도 정사각형, 반대 모서리 고정 {cb}', abs(cb[0]-cb[1])<1.5 and abs(cb[2]-b0[2])<1 and abs(cb[3]-b0[3])<1 and cb[0]<b0[2]-b0[0], cb)
        await pg.screenshot(path=f'{SHOT}/s22_v2_10_editor_crop.png')
        await pg.click('[data-x="cropreset"]'); ok('G 처음대로', await pg.evaluate("E.crop.join()")=='0,0,1,1')
        # 회전
        await pg.click('[data-t="rotate"]'); await settle(pg,100)
        wr0=await pg.evaluate("[E.Wr,E.Hr]")
        await pg.evaluate("E.crop=[0.1,0.2,0.3,0.4]; edCropBox()")
        await pg.click('[data-x="rotr"]'); await settle(pg,250)
        wr1=await pg.evaluate("[E.Wr,E.Hr,E.rot]"); cr=await pg.evaluate("E.crop")
        ok(f'G 오른쪽으로 90° → 가로세로 바뀜 {wr0}->{wr1}', wr1[0]==wr0[1] and wr1[1]==wr0[0] and wr1[2]==90)
        ok(f'G 자르기 틀도 같이 돌아감 {cr}', all(abs(a-b)<1e-9 for a,b in zip(cr,[1-(0.2+0.4),0.1,0.4,0.3])), cr)
        await pg.click('[data-x="rotl"]'); await pg.click('[data-x="rotl"]'); await settle(pg,250)
        ok('G 왼쪽으로 두 번 → 270°', await pg.evaluate("E.rot")==270)
        await pg.click('[data-x="rotr"]'); await settle(pg,250)
        cr=await pg.evaluate("E.crop")
        ok(f'G 한 바퀴 돌리면 틀 제자리 {cr}', all(abs(a-b)<1e-9 for a,b in zip(cr,[0.1,0.2,0.3,0.4])) and await pg.evaluate("E.rot")==0, cr)
        await pg.evaluate("E.crop=[0,0,1,1]; edCropBox()")
        await pg.click('[data-x="rotr"]'); await settle(pg,250)
        await pg.screenshot(path=f'{SHOT}/s22_v2_11_editor_rotate.png')
        # 밝기
        await pg.click('[data-t="bright"]'); await settle(pg,100)
        rg=await pg.evaluate("(()=>{const r=document.querySelector('#bRg').getBoundingClientRect();return [r.x,r.y,r.width,r.height]})()")
        await pg.mouse.click(rg[0]+rg[2]*0.7,rg[1]+rg[3]/2); await settle(pg,150)
        bv=await pg.evaluate("E.bright")
        ok(f'G 밝기 막대 눌러 바꿈({bv})', 20<=bv<=60, bv)
        await pg.evaluate("const r=document.querySelector('#bRg'); r.value=40; r.dispatchEvent(new Event('input'))")
        flt=await pg.evaluate("getComputedStyle(document.querySelector('#ecv')).filter")
        ok(f'G 밝기 +40 → 미리보기 brightness(1.24) {flt}', 'brightness(1.24' in flt and await pg.inner_text('#bVal')=='+40', flt)
        await pg.screenshot(path=f'{SHOT}/s22_v2_12_editor_bright.png')
        # 가리기
        await pg.click('[data-t="mask"]'); await settle(pg,100)
        ok('G 가리기: 되돌리기 처음엔 꺼짐', await pg.evaluate("document.querySelector('[data-x=\"undo\"]').disabled"))
        sr=await stage_rect(pg)
        clip={'x':sr['x'],'y':sr['y'],'width':sr['w'],'height':sr['h']}
        before=Image.open(io.BytesIO(await pg.screenshot(clip=clip)))
        y1=sr['y']+sr['h']*0.3
        await T.swipe(sr['x']+sr['w']*0.15,y1,sr['x']+sr['w']*0.85,y1,steps=14); await settle(pg,200)
        after=Image.open(io.BytesIO(await pg.screenshot(clip=clip)))
        bw,bh=before.size
        band=(int(bw*0.25),int(bh*0.26),int(bw*0.75),int(bh*0.34)); far=(int(bw*0.1),int(bh*0.8),int(bw*0.9),int(bh*0.95))
        d_band=mad(before.crop(band),after.crop(band)); d_far=mad(before.crop(far),after.crop(far))
        ok(f'G 문지른 곳만 모자이크로 바뀜(바뀐 정도 {d_band:.1f}, 먼 곳 {d_far:.2f})', d_band>2.0 and d_far<0.5, (d_band,d_far))
        # 모자이크 칸: 띠 안 가로줄 픽셀이 칸마다 같은 색으로 이어지는지(같은 값 연속 길이)
        row=[after.getpixel((x,int(bh*0.3))) for x in range(int(bw*0.25),int(bw*0.75))]
        runs=[]; cur=1
        for i in range(1,len(row)):
            if max(abs(row[i][k]-row[i-1][k]) for k in range(3))<=3: cur+=1
            else: runs.append(cur); cur=1
        runs.append(cur); avg=sum(runs)/len(runs)
        ok(f'G 모자이크 칸이 큼직함(같은 색 평균 {avg:.1f}px)', avg>=8, avg)
        ok('G 되돌리기 켜짐', not await pg.evaluate("document.querySelector('[data-x=\"undo\"]').disabled") and await pg.evaluate("E.strokes.length")==1)
        await pg.click('[data-m="1"]')
        await pg.evaluate("const r=document.querySelector('#tRg'); r.value=60; r.dispatchEvent(new Event('input'))")
        ok('G 굵기 바꾸면 붓 크기 미리 보임', await pg.evaluate("!document.querySelector('#brush').hidden && E.thick===0.06"))
        y2=sr['y']+sr['h']*0.7
        await T.swipe(sr['x']+sr['w']*0.2,y2,sr['x']+sr['w']*0.6,y2,steps=10); await settle(pg,200)
        st=await pg.evaluate("E.strokes.map(s=>[s.b,s.r,s.p.length])")
        ok(f'G 흐리게(굵게) 한 줄 더 {st}', len(st)==2 and st[1][0]==1 and abs(st[1][1]-0.06)<1e-9 and st[1][2]>=8, st)
        await pg.screenshot(path=f'{SHOT}/s22_v2_13_editor_mask.png')
        await pg.click('[data-x="undo"]'); await settle(pg,150)
        ok('G 되돌리기 → 1줄', await pg.evaluate("E.strokes.length")==1)
        await T.swipe(sr['x']+sr['w']*0.2,y2,sr['x']+sr['w']*0.6,y2,steps=10); await settle(pg,200)
        await cdp.detach()
        # 미리보기 = 저장 계산? (EditEngine.java로 같은 설명을 그려 비교)
        await pg.evaluate("E.crop=[0.08,0.1,0.8,0.75]; E.tool='bright'; edTools()"); await settle(pg,150)
        spec=await pg.evaluate("JSON.stringify(edSpec())")
        boxr=await pg.evaluate("(()=>{const r=document.querySelector('#cropbox').getBoundingClientRect();return [r.x+3,r.y+3,r.width-6,r.height-6]})()")
        prev=Image.open(io.BytesIO(await pg.screenshot(clip={'x':boxr[0],'y':boxr[1],'width':boxr[2],'height':boxr[3]}))).convert('RGB')
        srcp=TMP+'/src.png'; photo(gid).save(srcp)
        out=java_apply(srcp,spec,TMP+'/java.png'); print('  ',out)
        jv=Image.open(TMP+'/java.png').convert('RGB')
        # 틀 테두리 3px를 뺀 만큼 자바 결과도 같은 비율로 잘라 비교
        fx=3/(boxr[2]+6); fy=3/(boxr[3]+6)
        jw,jh=jv.size; jv2=jv.crop((int(jw*fx),int(jh*fy),int(jw*(1-fx)),int(jh*(1-fy))))
        S_=(160,int(160*jv2.size[1]/jv2.size[0]))
        a_=prev.resize(S_,Image.BILINEAR); b_=jv2.resize(S_,Image.BILINEAR)
        same=mad(a_,b_); wrong=mad(a_,jv2.transpose(Image.ROTATE_180).resize(S_,Image.BILINEAR))
        ok(f'G 미리보기와 저장 결과(EditEngine)가 같음: 차이 {same:.1f} (뒤집힌 그림이면 {wrong:.1f})', same<14 and wrong>same*1.8, (same,wrong))
        ok(f'G 저장 결과 크기 비율 = 미리보기 틀 비율', abs(jw/jh-(boxr[2]+6)/(boxr[3]+6))<0.03, (jw,jh,boxr))
        a_.save(f'{SHOT}/cmp_preview.png'); b_.save(f'{SHOT}/cmp_java_editengine.png')
        # 저장
        await clear_calls(pg); await pg.click('#eSave'); await settle(pg,60)
        ok('G 저장 중 표시', await pg.evaluate("!document.querySelector('#esave').hidden"))
        await pg.screenshot(path=f'{SHOT}/s22_v2_14_editor_saving.png')
        c=await calls(pg); sv=[x for x in c if x[0]=='saveEdit']
        ok('G 저장 호출(원본 번호와 편집 설명)', len(sv)==1 and sv[0][1]==1 and sv[0][2]==str(gid), c)
        sp=json.loads(sv[0][3]) if sv else {}
        ok(f'G 편집 설명: 회전 90·자르기·밝기 40·가리기 2줄 {str(sp)[:120]}', sp.get('rot')==90 and len(sp.get('crop',[]))==4 and sp.get('bright')==40 and len(sp.get('strokes',[]))==2 and sp['strokes'][0]['b']==0 and sp['strokes'][1]['b']==1)
        await settle(pg,700)
        ok('G 저장 뒤 편집 닫힘', await pg.evaluate("document.querySelector('#editor').hidden"))
        ok('G 알림 「사본으로 저장했어요 · 원본은 그대로예요」', '사본으로 저장했어요' in await toast(pg) and '원본은 그대로' in await toast(pg), await toast(pg))
        ok('G 새 사본이 바로 크게 보임', await pg.evaluate("V.open && V.ssl[1].item.id")==99001)
        ok('G 목록 1장 늘고 원본도 그대로 있음', await pg.evaluate("S.ids.length")==n0+1 and await pg.evaluate(f"S.ids.includes({gid})"))
        ok('G 사본은 맨 앞(최신)', await pg.evaluate("S.ids[S.list[0]]")==99001)
        ok('G 사본 폴더 이름 「뉴니버스 편집」', '뉴니버스 편집' in await pg.inner_text('#vtt small'), await pg.inner_text('#vtt small'))
        await pg.screenshot(path=f'{SHOT}/s22_v2_15_saved_copy.png')
        # 바뀐 것 없이 저장 / 취소
        await pg.click('#vEdit'); await wait_ready(pg); await pg.click('#eSave'); await settle(pg,100)
        ok('G 안 바꾸고 저장 → 「바뀐 것이 없어요」', '바뀐 것이 없어요' in await toast(pg) and not await pg.evaluate("document.querySelector('#editor').hidden"))
        await pg.click('#eCancel'); await settle(pg,100)
        ok('G 안 바꾸고 취소 → 바로 닫힘', await pg.evaluate("document.querySelector('#editor').hidden"))
        await pg.click('#vEdit'); await wait_ready(pg); await pg.click('[data-t="rotate"]'); await pg.click('[data-x="rotr"]'); await settle(pg,150)
        ok('G 뒤로 가기 → 버릴지 묻기', await pg.evaluate("NV_back()") and await pg.evaluate("!document.querySelector('#dlg').hidden") and '버릴까요' in await pg.inner_text('#dlgbox'))
        await pg.screenshot(path=f'{SHOT}/s22_v2_16_editor_discard.png')
        await pg.click('#dKeep'); ok('G 계속 고치기', await pg.evaluate("E.open && E.rot===90"))
        await pg.click('#eCancel'); await pg.click('#dDrop'); await settle(pg,100)
        ok('G 버리기 → 닫힘(저장 안 함)', await pg.evaluate("document.querySelector('#editor').hidden") and not any(x[0]=='saveEdit' for x in (await calls(pg))[1:]))
        # 저장 실패
        await pg.evaluate("window.__saveFail=true"); await pg.click('#vEdit'); await wait_ready(pg)
        await pg.click('[data-t="rotate"]'); await pg.click('[data-x="rotl"]'); await pg.click('#eSave'); await settle(pg,500)
        ok('G 저장 실패 → 알림, 편집은 그대로', '저장하지 못했어요' in await toast(pg) and await pg.evaluate("E.open && !E.saving && document.querySelector('#esave').hidden"))
        await pg.evaluate("window.__saveFail=false; closeEditor()")
        # 동영상: 편집은 다른 앱으로
        vp=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===3)")
        await pg.evaluate("closeViewer()"); await open_pos(pg,vp); await clear_calls(pg); await pg.click('#vEdit'); await settle(pg,100)
        ok('G 동영상의 편집 → 다른 앱(ACTION_EDIT)', any(x[0]=='edit' and x[3]=='video/*' for x in await calls(pg)) and await pg.evaluate("document.querySelector('#editor').hidden"))
        ok('G 오류 없음', not pg.errs, pg.errs)
        await pg.context.close()

        # 다른 앱이 연 사진도 빠른 편집 → saveEditExt
        pg=await newpage(b,W,H,3,pending={'view':{'x':'7'}}); await settle(pg,900)
        ok('G2 외부 사진: 즐겨찾기·메모 단추 숨김', await pg.evaluate("document.querySelector('#vFav').hidden && document.querySelector('#vMemo').hidden && !document.querySelector('#vEdit').hidden"))
        await pg.click('#vEdit'); await wait_ready(pg); await pg.click('[data-t="rotate"]'); await pg.click('[data-x="rotr"]'); await pg.click('#eSave'); await settle(pg,600)
        c=await calls(pg)
        ok('G2 외부 사진 사본 저장 호출', any(x[0]=='saveEditExt' and x[1]=='7' and json.loads(x[2])['rot']==90 for x in c), c)
        ok('G2 저장 뒤 알림·사진 보기 유지', '사본으로 저장했어요' in await toast(pg) and await pg.evaluate("V.open && !!V.ext"))
        await pg.context.close()

        # 가로 화면·넓은 화면에서 편집 화면
        for tag,w,h,dpr in [('wide',412,915,2.625),('land',780,360,2)]:
            pg=await newpage(b,w,h,dpr,inset=(24,16) if tag=='land' else (36,32)); await settle(pg,800)
            await open_pos(pg,await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===1)")); await pg.click('#vEdit'); await wait_ready(pg); await settle(pg,200)
            sr=await stage_rect(pg)
            lay=await pg.evaluate("""()=>{const q=s=>document.querySelector(s).getBoundingClientRect(); const t=q('#etools'), o=q('#eopts'), s=q('#stage'), tp=q('#etop'); return {stH:s.height, tb:t.bottom<=innerHeight, order:tp.bottom<=s.top+1 && s.bottom<=o.top+30 && o.bottom<=t.top+1}}""")
            ok(f'{tag} 편집 화면 배치 {lay}', lay['stH']>(60 if tag=='land' else 300) and lay['tb'] and lay['order'], lay)
            await pg.click('[data-t="mask"]'); await settle(pg,100)
            await pg.screenshot(path=f'{SHOT}/{tag}_v2_editor_mask_tools.png')
            ok(f'{tag} 오류 없음', not pg.errs, pg.errs)
            await pg.context.close()

        # ================= H. 다시 열어도 즐겨찾기·메모 유지(폰 저장분을 읽어 옴) =================
        notes={'9003':[1,-1,'제주 여행 첫날'],'9010':[0,1,''],'9012':[0,-1,'회의 화이트보드']}
        pg=await newpage(b,W,H,3,notes=notes); await settle(pg,900)
        ok('H 저장된 즐겨찾기 1', (await pg.inner_text('[data-f="fav"]')).endswith('1'))
        await pg.click('#btnSearch'); await pg.fill('#q','화이트보드'); await settle(pg,350)
        ok('H 저장된 메모로 찾기', await pg.evaluate("S.list.length")==1 and await pg.evaluate("S.ids[S.list[0]]")==9012)
        await pg.screenshot(path=f'{SHOT}/s22_v2_17_search_saved_memo.png')
        await pg.evaluate("closeSearch()")
        ok('H 직접 넣은 문서 표시 반영', await pg.evaluate("isDoc(S.ids.indexOf(9010))"))
        await pg.context.close()

        # ================= I. 금지: 별(★)·이모지·주황·「유니」 =================
        html=open(os.path.join(ROOT,'www','index.html'),encoding='utf-8').read()
        java=''.join(open(os.path.join(SRC,f),encoding='utf-8').read() for f in os.listdir(SRC) if f.endswith('.java'))
        man=open(os.path.join(HERE,'..','AndroidManifest.xml'),encoding='utf-8').read()
        allsrc=html+java+man
        EMO=re.compile('[\u2600-\u27BF\u2B00-\u2BFF\U0001F000-\U0001FAFF\uFE0F\u200D\u2605\u2606\u272A-\u2734\u2B50]')
        found=EMO.findall(allsrc)
        ok(f'I 앱 글·코드에 별·이모지 없음', not found, found[:10])
        ok('I 「유니」 안 씀(「뉴니버스」만)', '유니' not in allsrc and '뉴니버스' in html)
        hexes=re.findall(r'#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\b',re.sub(r'<svg[\s\S]*?</svg>','',html))
        bad=[]
        for hx in hexes:
            if len(hx)==3: hx=''.join(c*2 for c in hx)
            r_,g_,b_=int(hx[0:2],16),int(hx[2:4],16),int(hx[4:6],16)
            if is_orange(r_,g_,b_): bad.append(hx)
        for m in re.finditer(r'rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)',html):
            if is_orange(int(m.group(1)),int(m.group(2)),int(m.group(3)),float(m.group(4) or 1)): bad.append(m.group(0))
        ok(f'I 화면 코드에 주황 색 없음 ({len(hexes)}개 색 확인)', not bad, bad)
        # 실제로 그려진 모든 상태의 색
        pg=await newpage(b,W,H,3,notes=notes); await settle(pg,800)
        COLJS="""()=>{const out=[]; for(const e of document.querySelectorAll('*')){ const cs=getComputedStyle(e); if(cs.display==='none') continue; for(const p of ['color','backgroundColor','borderTopColor','outlineColor','fill','stroke']) out.push(cs[p]); const bi=cs.backgroundImage; if(bi&&bi!=='none') out.push(...(bi.match(/rgba?\\([^)]*\\)/g)||[])); const sh=cs.boxShadow; if(sh&&sh!=='none') out.push(...(sh.match(/rgba?\\([^)]*\\)/g)||[])); } return [...new Set(out)];}"""
        TXTJS="""()=>{const t=[document.body.innerText]; document.querySelectorAll('[aria-label],[placeholder],[title]').forEach(e=>t.push(e.getAttribute('aria-label')||'',e.getAttribute('placeholder')||'',e.getAttribute('title')||'')); return t.join('\\n');}"""
        cols=set(); texts=''
        async def grab():
            nonlocal texts
            cols.update(await pg.evaluate(COLJS)); texts+=await pg.evaluate(TXTJS)
        await grab()
        await pg.click('[data-f="fav"]'); await settle(pg,200); await grab(); await pg.click('[data-f="all"]')
        await pg.click('#btnSearch'); await pg.fill('#q','제주'); await settle(pg,300); await grab(); await pg.evaluate("closeSearch()")
        await open_pos(pg,await pg.evaluate("S.list.findIndex(k=>S.ids[k]===9003)")); await grab()
        await pg.click('#vMemo'); await settle(pg,100); await grab(); await pg.click('#mNo')
        await pg.click('#vInfo'); await settle(pg,200); await grab(); await pg.evaluate("closeOv()")
        await pg.click('#vEdit'); await wait_ready(pg)
        for t in ['crop','rotate','bright','mask']:
            await pg.click(f'[data-t="{t}"]'); await settle(pg,80); await grab()
        await pg.evaluate("E.strokes.push({b:0,r:.04,p:[.5,.5]}); edMasks(); edOpts(); edCancel()"); await settle(pg,100); await grab()
        await pg.evaluate("closeDlg(); closeEditor(); closeViewer(); enterSel(); toggleSel(0)"); await settle(pg,100); await grab(); await pg.evaluate("exitSel()")
        await pg.click('#tabA'); await settle(pg,300); await grab()
        await pg.click('#btnSet'); await settle(pg,200); await grab()
        oranges=[c for c in cols if (lambda v: v and is_orange(*v))(parse_rgb(c))]
        ok(f'I 그려진 화면 {len(cols)}가지 색 중 주황 없음', not oranges, oranges)
        fe=EMO.findall(texts)
        ok('I 그려진 글자·설명에 별·이모지 없음', not fe, fe[:10])
        ok('I 그려진 글자에 「유니」 없음', '유니' not in texts)
        icons=await pg.evaluate("document.querySelectorAll('svg[fill=\"none\"][stroke=\"currentColor\"]').length")
        ok(f'I 아이콘은 선 그림(SVG stroke) {icons}개', icons>=8)
        setxt=await pg.inner_text('#sheet')
        ok('I 설정에 빠른 편집·즐겨찾기 안내, 버전 v2 (2)', '빠른 편집' in setxt and '즐겨찾기·메모' in setxt and '버전 v2 (2)' in setxt, setxt[-200:])
        await pg.screenshot(path=f'{SHOT}/s22_v2_18_settings.png')
        # ================= J. 새 요소 글자 대비 =================
        await pg.evaluate("closeOv()"); await pg.click('#tabP'); await settle(pg,300)
        async def ccol(sel): return parse_rgb(await pg.evaluate(f"getComputedStyle(document.querySelector('{sel}')).color"))
        BG=(5,4,15)
        r_=contrast((await ccol('.chip:not(.on)'))[:3],(23,22,36)); ok(f'J 칩(꺼짐) 대비 {r_:.1f}:1', r_>=4.5)
        r_=contrast((await ccol('.chip.on'))[:3],(111,211,255)); r2_=contrast((await ccol('.chip.on'))[:3],(143,107,255)); ok(f'J 칩(켜짐) 대비 {min(r_,r2_):.1f}:1', min(r_,r2_)>=4.5)
        await open_pos(pg,await pg.evaluate("S.list.findIndex(k=>S.ids[k]===9003)"))
        r_=contrast((await ccol('#vmemo span'))[:3],(10,8,30)); ok(f'J 메모 칩 대비 {r_:.1f}:1', r_>=4.5)
        await pg.click('#vEdit'); await wait_ready(pg)
        r_=contrast((await ccol('.et:not(.on)'))[:3],(20,19,32)); ok(f'J 편집 도구 글자 대비 {r_:.1f}:1', r_>=4.5)
        r_=contrast((await ccol('#ehint'))[:3],BG); ok(f'J 편집 안내 글 대비 {r_:.1f}:1', r_>=4.5)
        r_=contrast((await ccol('.op:not(.on)'))[:3],(25,24,38)); ok(f'J 편집 선택 단추 대비 {r_:.1f}:1', r_>=4.5)
        ok('J 오류 없음', not pg.errs, pg.errs)
        await pg.context.close()
        await b.close()
    srv.shutdown()
    bad=[k for k,v in res.items() if not v]
    print('\n결과:',len(res)-len(bad),'/',len(res),'통과')
    if bad: print('실패:',bad); sys.exit(1)
if __name__=="__main__": asyncio.run(run())
