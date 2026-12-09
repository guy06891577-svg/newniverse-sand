// 오프라인 시험 (실제 호출 없음): node --test relay/test  — 2026-12-07 11:50 KST 에 받은 안동 BIS 응답을 fixtures 에 저장해 씀
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { stopsFromRoute, mergeYecheon, SEED_STOPS } from '../src/yecheon.js';

const fx = n => JSON.parse(readFileSync(new URL('./fixtures/' + n, import.meta.url)));
const route = fx('bis_route_370300002_tab4.json');
const tab1 = fx('bis_stops_tab1_subset.json');

// 가짜 Cache API + 가짜 fetch (안동 BIS 응답은 fixtures, TAGO는 시험 때마다 정함)
const store = new Map();
globalThis.caches = { default: {
  match: async r => store.get(r.url)?.clone(),
  put: async (r, res) => { store.set(r.url, res); },
} };
let calls = [], tagoStops = null;
globalThis.fetch = async (u) => {
  u = String(u); calls.push(u);
  const j = o => new Response(JSON.stringify(o), { status: 200 });
  if (u.startsWith('https://bus.andong.go.kr/')) {
    const q = new URL(u).searchParams;
    if (q.get('tab') === '1') return j(tab1);
    if (q.get('tab') === '2') {
      try { return j(fx(`bis_arr_${q.get('i')}_tab2.json`)); } catch { return j([]); }
    }
    return j([]);
  }
  if (u.includes('getCrdntPrxmtSttnList')) {
    return j({ response: { header: { resultCode: '00' }, body: { items: { item: tagoStops || [] } } } });
  }
  throw new Error('예상 못한 주소 ' + u.replace(/serviceKey=[^&]*/, 'serviceKey=(키)'));
};
const worker = (await import('../src/index.js')).default;
const ctx = { waitUntil() {} };
const get = async (path, env = {}) => { const r = await worker.fetch(new Request('https://x.test' + path, { headers: { 'cf-connecting-ip': '1.1.1.' + Math.floor(Math.random() * 250) } }), env, ctx); return r.json(); };

test('노선 응답에서 예천 정류장만 뽑음', () => {
  const L = stopsFromRoute(route);
  assert.ok(L.length >= 40);
  assert.ok(L.every(s => /^ADB370\d{6}$/.test(s.id) && s.city === '37040'));
  assert.equal(new Set(L.map(s => s.id)).size, L.length);
  assert.ok(L.some(s => s.name === '우방아이유쉘2차'));
  assert.ok(!L.some(s => s.name === '경북도청'), '안동 정류장(354…)은 안 들어감');
  assert.deepEqual(stopsFromRoute(null), []);
});

const routeFiles = readdirSync(new URL('./fixtures/', import.meta.url)).filter(f => /^bis_route_\d+_tab4\.json$/.test(f));

test('씨앗 목록이 예천 노선 8개 응답·정류장 목록과 맞음', () => {
  assert.equal(routeFiles.length, 8);
  const ids = new Set(SEED_STOPS.map(s => s.id));
  assert.equal(ids.size, SEED_STOPS.length, 'ID 중복 없음');
  const fromRoutes = new Set();
  for (const f of routeFiles) for (const s of stopsFromRoute(fx(f))) { assert.ok(ids.has(s.id), s.id); fromRoutes.add(s.id); }
  assert.ok(ids.size - fromRoutes.size <= 5, '노선에 없는 건 정류장 목록(tab=1) 5곳까지');
  assert.ok(ids.size >= 250);
  for (const x of tab1.filter(x => String(x.stationId).startsWith('370'))) assert.ok(ids.has('ADB' + x.stationId));
});

test('mergeYecheon: 같은 ID 건너뜀 · 같은 이름 40m 안 TAGO 정류장은 바꿈 · 먼 건 그대로', () => {
  const e = { id: 'ADB370000025', name: '우방아이유쉘2차', no: '700025', city: '37040', lat: 36.5773, lng: 128.4886 };
  const tago = { id: 'YCB123', name: '우방아이유쉘2차', no: '1', city: '37', lat: 36.57732, lng: 128.48862 };
  const far = { id: 'YCB999', name: '우방아이유쉘2차', no: '2', city: '37', lat: 36.5873, lng: 128.4886 };
  const r = mergeYecheon([tago, far], [e, e]);
  assert.deepEqual(r.map(s => s.id), ['ADB370000025', 'YCB999']);
  assert.equal(mergeYecheon([e], [e]).length, 1);
});

test('도착: 예천 정류장(ADB370000025)도 안동 BIS로 분 단위 도착이 나옴', async () => {
  store.clear(); calls = [];
  const r = await get('/v1/bus/arrivals?city=37040&node=ADB370000025');
  assert.equal(r.ok, true); assert.equal(r.source, 'andong-bis');
  assert.equal(r.stopName, '우방아이유쉘2차');
  assert.equal(r.live, true);
  assert.equal(r.buses[0].route, '쌍호'); assert.equal(r.buses[0].state, 'live');
  assert.equal(r.buses[0].sec, 45 * 60); assert.equal(r.buses[0].dir, '아이파크아파트');
});

test('mergeYecheon: 길 건너 짝 정류장(같은 이름·40m 안, 둘 다 예천 BIS ID)이 서로 지우지 않음', () => {
  const r = mergeYecheon([], SEED_STOPS);
  const pair = r.filter(s => s.name === '용문정류소');
  assert.ok(pair.length >= 2, '용문정류소 짝 정류장 둘 다 남음');
  assert.equal(r.length, SEED_STOPS.length);
});

test('도착: 예천시외버스터미널(370000424)에는 예천 노선 5개가 나옴', async () => {
  store.clear();
  const r = await get('/v1/bus/arrivals?city=37040&node=ADB370000424');
  assert.equal(r.source, 'andong-bis'); assert.equal(r.live, true);
  assert.deepEqual(r.buses.map(b => b.route).sort(), ['77', '88', '두천', '쌍호']);   // 같은 번호는 가장 빠른 차 1대(+다음 차)로 묶임
});

test('도착: TAGO가 주는 예천 도시코드(37400)로 물어도 안동 BIS로 받음', async () => {
  store.clear(); calls = [];
  const r = await get('/v1/bus/arrivals?city=37400&node=ADB370000025');
  assert.equal(r.source, 'andong-bis'); assert.equal(r.live, true); assert.equal(r.buses[0].route, '쌍호');
  assert.ok(!calls.some(u => u.includes('apis.data.go.kr')), 'TAGO 안 부름');
});

test('도착: 도청(안동 쪽) 정류장은 예천 노선 77 도 함께 나옴', async () => {
  store.clear();
  const r = await get('/v1/bus/arrivals?city=37040&node=ADB354000593');
  const b = r.buses.find(x => x.route === '77');
  assert.ok(b); assert.equal(b.dir, '경북도청'); assert.equal(b.sec, 4 * 60);
});

test('도착: 빈 응답이면 nodata(추측 안 함)', async () => {
  store.clear();
  const r = await get('/v1/bus/arrivals?city=37040&node=ADB370002051');
  assert.equal(r.ok, true); assert.equal(r.live, false); assert.deepEqual(r.buses, []);
});

test('정류장: TAGO가 실패해도 예천 정류장이 BIS 목록으로 나옴', async () => {
  store.clear(); tagoStops = null;
  const r = await get('/v1/bus/stops?lat=36.5773&lng=128.4886&r=150', {});
  assert.equal(r.ok, true);
  assert.ok(r.stops.some(s => s.id === 'ADB370000025'));
});

test('정류장: TAGO가 성공해도 같은 이름 예천 정류장은 BIS ID로 바뀜', async () => {
  store.clear();
  tagoStops = [{ nodeid: 'YCB777', nodenm: '우방아이유쉘2차', nodeno: '9', citycode: '37', gpslati: 36.57731, gpslong: 128.48865 }];
  const r = await get('/v1/bus/stops?lat=36.5773&lng=128.4886&r=150', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.equal(r.source, 'tago');
  assert.ok(r.stops.some(s => s.id === 'ADB370000025'));
  assert.ok(!r.stops.some(s => s.id === 'YCB777'), 'TAGO의 같은 이름·가까운 정류장은 BIS ID로 바뀜');
  assert.ok(r.stops.every(s => s.id.startsWith('ADB370')), '이 근처엔 BIS 예천 정류장만 남음');
  tagoStops = null;
});

test('안동 시내 정류장 조회는 안 바뀜 (예천 범위 밖)', async () => {
  store.clear();
  tagoStops = [{ nodeid: 'ADB354000407', nodenm: '안동역', nodeno: '1', citycode: '37040', gpslati: 36.5684, gpslong: 128.7294 }];
  const r = await get('/v1/bus/stops?lat=36.5684&lng=128.7294', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.deepEqual(r.stops.map(s => s.id), ['ADB354000407']);
  tagoStops = null;
});

// ---- v58: TAGO 정상인데 가까운 정류장이 없을 때 (풍산) ----
const tagoItem = (id, nm, lat, lng) => ({ nodeid: id, nodenm: nm, nodeno: '1', citycode: '37040', gpslati: lat, gpslong: lng });
const calledBisStops = () => calls.some(u => u.includes('bus.andong.go.kr') && u.includes('tab=1'));

test('정류장: TAGO가 정상인데 빈 목록이면 안동 BIS 목록을 합침 (풍산)', async () => {
  store.clear(); calls = []; tagoStops = [];
  const r = await get('/v1/bus/stops?lat=36.5798&lng=128.5720&r=500', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.equal(r.ok, true); assert.equal(r.source, 'tago+andong-bis');
  assert.equal(r.stops[0].id, 'ADB354000670'); assert.equal(r.stops[0].name, '풍산읍행정복지센터'); assert.ok(r.stops[0].d < 60);
  assert.ok(calledBisStops());
  tagoStops = null;
});

test('정류장: TAGO가 500m 밖 정류장만 주면 안동 BIS 목록을 합침, 같은 ID는 한 번만', async () => {
  store.clear(); calls = [];
  tagoStops = [tagoItem('ADB354000999', '먼정류장', 36.6100, 128.5720), tagoItem('ADB354000670', '풍산읍행정복지센터', 36.57979, 128.571754)];
  // 요청 위치는 풍산읍 안이 아니라 두 곳 모두 500m 밖인 곳
  const r = await get('/v1/bus/stops?lat=36.5690&lng=128.5400&r=500', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.equal(r.source, 'tago+andong-bis'); assert.ok(calledBisStops());
  const all = r.stops.concat(r.nearest ? [r.nearest] : []);
  assert.equal(new Set(all.map(s => s.id)).size, all.length, 'ID 중복 없음');
  tagoStops = null;
});

test('정류장: TAGO가 500m 안 정류장을 주면 안동 BIS 목록은 안 부름(기존과 같음)', async () => {
  store.clear(); calls = [];
  tagoStops = [tagoItem('ADB354000670', '풍산읍행정복지센터', 36.57979, 128.571754)];
  const r = await get('/v1/bus/stops?lat=36.5798&lng=128.5720&r=500', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.equal(r.source, 'tago'); assert.ok(!calledBisStops());
  tagoStops = null;
});

test('정류장: 안동 밖(서울)은 TAGO가 비어도 안동 BIS를 안 부름', async () => {
  store.clear(); calls = []; tagoStops = [];
  const r = await get('/v1/bus/stops?lat=37.5665&lng=126.9780&r=500', { TAGO_KEY: 'FAKE-TEST-KEY' });
  assert.equal(r.source, 'tago'); assert.ok(!calledBisStops());
  tagoStops = null;
});
