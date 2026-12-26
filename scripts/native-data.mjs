// web/data/*.js → native 앱용 JSON (native/app/src/main/assets/data/)
// 웹 앱이 기준(정답)이라, game.js가 데이터에서 계산하는 것(D 합치기·radOf·cstage·도감 묶음 순서)을
// 여기서 game.js와 같은 방법으로 미리 계산해 넣어요. 그래서 도감 순서·부수 묶음이 웹과 똑같아요.
// 쓰는 법: node scripts/native-data.mjs   (PR 빌드에서 자동 실행, 결과 JSON은 저장소에 안 넣음)
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import vm from 'node:vm';

const OUT = 'native/app/src/main/assets/data';
const ctx = {};
vm.createContext(ctx);
for (const f of ['hanja', 'rad', 'pos', 'exw', 'kv', 'radko']) {
  // const/let 은 vm 전역에 안 붙어서 var 로 바꿔 읽음
  vm.runInContext(readFileSync(`web/data/${f}.js`, 'utf8').replace(/^\s*(const|let) /gm, 'var '), ctx);
}
const { BASE, COMP, STAGES, RAD, POS, EXW, KV, RADKO } = ctx;

// ── game.js 와 같은 계산 ─────────────────────────────
const D = {};
BASE.forEach(x => (D[x.c] = { ...x, base: true }));
COMP.forEach(x => (D[x.c] = { ...x }));
const radOf = c => RAD[c] || (D[c].base ? c : radOf(D[c].p.find(q => q !== D[c].s) || D[c].p[0]));
const stageOf = {};
STAGES.forEach((st, i) => st.r.forEach(c => (stageOf[c] = i)));
const cstage = c => stageOf[c] ?? Math.max(...D[c].p.map(cstage));
const NUMS = '一二三四五六七八九十百千万';
const numK = c => { const k = NUMS.indexOf(c); return k < 0 ? 99 : k; };
const numSort = a => {
  const n = a.filter(c => numK(c) < 99).sort((x, y) => numK(x) - numK(y));
  if (!n.length) return a;
  const at = a.findIndex(c => numK(c) < 99), rest = a.filter(c => numK(c) === 99);
  return [...rest.slice(0, at), ...n, ...rest.slice(at)];
};
const order = Object.keys(D), idx = new Map(order.map((c, i) => [c, i]));
const rOf = c => { try { return radOf(c) || c; } catch (e) { return RAD[c] || c; } };
const st = c => { try { return D[c] ? cstage(c) : 99; } catch (e) { return 99; } };

// 단계별: 단계마다 합성 한자
const stageComps = STAGES.map(() => []);
COMP.forEach(x => { let s; try { s = cstage(x.c); } catch (e) { return; } (stageComps[s] || (stageComps[s] = [])).push(x.c); });

// 부수별 (radGroups 그대로)
const G = new Map();
order.forEach(c => { const r = rOf(c); if (!G.has(r)) G.set(r, []); G.get(r).push(c); });
let gs = [...G].map(([r, L]) => {
  L.sort((a, b) => (a === r ? -1 : b === r ? 1 : 0) || numK(a) - numK(b) || st(a) - st(b) || idx.get(a) - idx.get(b));
  return { r, L, s: Math.min(...L.map(st)), i: Math.min(...L.map(c => idx.get(c))), v: L.map(c => D[c].v).find(v => v && v[0] === r) };
});
gs.sort((a, b) => a.s - b.s || a.i - b.i);
const at = gs.findIndex(g => numK(g.r) < 99);
if (at >= 0) {
  const n = gs.filter(g => numK(g.r) < 99).sort((a, b) => numK(a.r) - numK(b.r)), rest = gs.filter(g => numK(g.r) === 99);
  gs = [...rest.slice(0, at), ...n, ...rest.slice(at)];
}
const ko = c => `${D[c].hun} ${D[c].eum}`;

// ── 내보내기 ─────────────────────────────────────────
const chars = order.map(c => {
  const x = D[c];
  const o = { c, hun: x.hun, eum: x.eum, on: x.on || '', kun: x.kun || '', why: x.why || '', base: !!x.base, rad: rOf(c), stage: st(c) };
  if (x.p) o.p = x.p;
  if (x.t) o.t = x.t;
  if (x.tt) o.tt = x.tt;
  if (x.s) o.s = x.s;
  if (x.v) o.v = x.v;
  if (x.var) o.vr = x.var;
  if (x.auto) o.auto = true;
  if (POS[c]) o.pos = POS[c];
  return o;
});
const out = {
  chars,
  stages: STAGES.map((s, i) => ({ n: s.n, need: s.need, r: numSort(s.r), comps: stageComps[i] || [] })),
  radGroups: gs.map(g => ({ r: g.r, name: D[g.r] ? ko(g.r) : (RADKO[g.r] || ''), v: g.v ? g.v[1] : null, cs: g.L })),
};
mkdirSync(OUT, { recursive: true });
writeFileSync(`${OUT}/hanja.json`, JSON.stringify(out));
writeFileSync(`${OUT}/exw.json`, JSON.stringify(EXW));
// 획 데이터: { 글자: { s: [[x,y,x,y,...], ...], p: [{e, s:[획 번호]}] } } — 좌표를 납작하게 해서 크기·읽는 시간 줄임
const kv = {};
for (const c in KV) kv[c] = { s: KV[c].strokes.map(stk => stk.flat()), p: KV[c].parts.map(p => ({ e: p.el, s: p.s })) };
writeFileSync(`${OUT}/kv.json`, JSON.stringify(kv));
console.log(`native 데이터: 글자 ${chars.length} · 단계 ${STAGES.length} · 부수 묶음 ${gs.length} · 예시 단어 ${Object.keys(EXW).length} · 획 ${Object.keys(kv).length}`);
