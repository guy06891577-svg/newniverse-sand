#!/usr/bin/env python3
"""뉴니버스 갤러리 v3: 크게 보기 아래 「QR 읽기」 단추 → 사진이면 NVGal.qrRead(종류, 번호), 다른 앱이 열어 준 사진은 qrReadExt(번호표).
동영상에는 단추가 숨음. 찾는 동안 안내, 실패 안내. 가짜 다리(NVGal)·가짜 사진 서버. 실제 QR 읽기는 안드로이드 쪽(ML Kit)이라 여기서는 부르기만 확인."""
import asyncio, os, re, sys
from playwright.async_api import async_playwright
sys.argv=[sys.argv[0]]
import playwright_gallery_v2 as G

res={}
def ok(k,v,extra=None):
    res[k]=bool(v); print(('PASS ' if v else 'FAIL ')+k+('' if v or extra is None else '  '+str(extra)[:400]), flush=True)
SHOT='/workspace/nvtmp/gallery-v3-shots'; os.makedirs(SHOT,exist_ok=True)
EMOJI=re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B50\uFE0F]')

QRMOCK="window.NVGal.qrRead=(k,id)=>window.__m.calls.push(['qrRead',k,id]);window.NVGal.qrReadExt=t=>window.__m.calls.push(['qrReadExt',t]);"
async def main():
    srv=G.serve()
    try:
        async with async_playwright() as p:
            b=await p.chromium.launch()
            pg=await G.newpage(b,360,780,2)
            await pg.evaluate(QRMOCK)
            await pg.wait_for_timeout(1500)
            pos=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===1)")
            await G.open_pos(pg,pos); await pg.wait_for_timeout(1200)
            btns=await pg.eval_on_selector_all('#vbot .vb:not([hidden])','e=>e.map(x=>x.textContent)')
            ok('사진 크게 보기 아래에 「QR 읽기」 단추가 있음', 'QR 읽기' in btns, btns)
            ok('「QR 읽기」는 편집 다음', btns.index('QR 읽기')==btns.index('편집')+1, btns)
            ok('단추는 선 아이콘(svg) 포함', await pg.evaluate("!!document.querySelector('#vQr svg')"))
            await pg.screenshot(path=SHOT+'/01_viewer_qr_button.png')
            it=await pg.evaluate("V.ssl[1].item")
            await G.clear_calls(pg)
            await pg.click('#vQr'); await pg.wait_for_timeout(300)
            c=await G.calls(pg)
            ok('누르면 NVGal.qrRead(사진 종류, 번호) 부름', any(x[0]=='qrRead' and str(x[1])==str(it['kind']) and str(x[2])==str(it['id']) for x in c), [c,it])
            await pg.evaluate("NV_qrState(1)"); await pg.wait_for_timeout(200)
            ok('찾는 동안 「사진 속 QR을 찾는 중…」', '찾는 중' in await G.toast(pg), await G.toast(pg))
            await pg.evaluate("NV_qrState(0); NV_qrFail()"); await pg.wait_for_timeout(200)
            ok('실패하면 부드러운 안내', 'QR을 읽지 못했어요' in await G.toast(pg), await G.toast(pg))
            # 동영상
            vp=await pg.evaluate("S.list.findIndex(k=>S.kinds[k]===3)")
            if vp>=0:
                await G.open_pos(pg,vp); await pg.wait_for_timeout(800)
                ok('동영상에서는 「QR 읽기」 숨김', await pg.evaluate("document.querySelector('#vQr').hidden"))
            txt=await pg.evaluate("document.body.innerText")
            ok('제품 문구 「유니」 없음 · 이모지·★ 없음', '유니' not in txt and not EMOJI.search(await pg.evaluate("document.querySelector('#vbot').innerText")))
            ok('페이지 오류 없음', not pg.errs, pg.errs[:3])
            # 다른 앱이 열어 준 사진
            pg2=await G.newpage(b,360,780,2,pending={'view':{'x':'1'}})
            await pg2.evaluate(QRMOCK); await pg2.evaluate("NV_pending()"); await pg2.wait_for_timeout(1800)
            if await pg2.evaluate("V.open && !!V.ext"):
                await G.clear_calls(pg2); await pg2.click('#vQr'); await pg2.wait_for_timeout(300)
                c=await G.calls(pg2)
                ok('다른 앱이 열어 준 사진 → qrReadExt(번호표)', any(x[0]=='qrReadExt' for x in c), c)
            else:
                ok('다른 앱이 열어 준 사진 → qrReadExt(번호표)', False, 'viewer not open')
            await b.close()
    finally:
        srv.shutdown()
    n=sum(1 for v in res.values() if v); print(f'\n{n}/{len(res)} 통과')
    raise SystemExit(0 if n==len(res) else 1)
asyncio.run(main())
