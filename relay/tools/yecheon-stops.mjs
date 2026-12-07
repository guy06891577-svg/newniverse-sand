#!/usr/bin/env node
// 예천 노선의 경유 정류장을 안동시 BIS(공개 API, 키 없음)에서 받아 src/yecheon.js 에 붙일 목록으로 출력합니다.
// 사용: node tools/yecheon-stops.mjs 370300002 370300098 ...   (노선 ID = 도착 정보의 routeId, 예천 노선은 3703 으로 시작)
// 노선 하나당 실제 호출 1번. 대표님 허락 없이 늘려 돌리지 마세요. 키·비밀 값은 쓰지 않습니다.
import { stopsFromRoute } from '../src/yecheon.js';
const ids = process.argv.slice(2).filter(a => /^\d{6,12}$/.test(a));
if (!ids.length) { console.error('노선 ID(숫자)를 하나 이상 주세요'); process.exit(1); }
const all = new Map();
for (const id of ids) {
  const r = await fetch(`https://bus.andong.go.kr/m01/s04.do?i=${id}&tab=4`, { headers: { Accept: 'application/json', 'User-Agent': 'newniverse-bus/1 (+https://guy06891577-svg.github.io/newniverse-sand/)' }, signal: AbortSignal.timeout(10000) });
  if (!r.ok) { console.error(`${id}: HTTP ${r.status}`); continue; }
  let j; try { j = await r.json(); } catch { console.error(`${id}: JSON 아님`); continue; }
  const L = stopsFromRoute(j); console.error(`${id}: 예천 정류장 ${L.length}곳`);
  for (const s of L) all.set(s.id, s);
}
for (const s of [...all.values()].sort((a, b) => a.id.localeCompare(b.id)))
  console.log(`  ['${s.id}', ${JSON.stringify(s.name)}, ${JSON.stringify(s.no)}, ${s.lat.toFixed(6)}, ${s.lng.toFixed(6)}],`);
