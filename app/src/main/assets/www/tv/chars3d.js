// Candidats en 3D : pupitres fixes sur l'estrade du décor, corps complets, rendu en direct
// avec la caméra exacte de chaque plan pré-calculé (repère Blender : Z vers le haut, mètres).
import * as THREE from '/lib/three.module.min.js';

const CAMS = window.CAMS, stage = document.getElementById('stage');
const cam = document.getElementById('cam');
if (!CAMS || !CAMS.A || !CAMS.A.slots) throw new Error('pas de caméras');

// ---------- rendu ----------
const canvas = document.createElement('canvas'); canvas.id = 'c3d';
let renderer;
try { renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' }); }
catch (e) { throw new Error('WebGL indisponible'); }
renderer.setClearColor(0x000000, 0);
renderer.outputColorSpace = THREE.SRGBColorSpace;
const hw = document.getElementById('hostw'); cam.insertBefore(canvas, hw);
function fitRes() {
  const W = document.documentElement.clientWidth || innerWidth, H = document.documentElement.clientHeight || innerHeight;
  const s = Math.min(W / 1920, H / 1080) * (devicePixelRatio || 1);
  const q = stage.classList.contains('ultra') ? .55 : stage.classList.contains('lite') ? .7 : 1;
  const pr = Math.max(.45, Math.min(q, s) * slow);
  if (Math.abs(pr - renderer.getPixelRatio()) > .01) { renderer.setPixelRatio(pr); renderer.setSize(1920, 1080, false); }
}
let slow = 1;           // baisse automatique de la définition 3D si la TV peine
fitRes(); addEventListener('resize', fitRes); setInterval(fitRes, 2000);

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(); camera.matrixAutoUpdate = false;
const NEAR = .1, FAR = 80;
function useCam(k) {
  const c = CAMS[k]; if (!c) return false;
  const v = new THREE.Matrix4(); const m = c.view;
  v.set(m[0][0], m[0][1], m[0][2], m[0][3], m[1][0], m[1][1], m[1][2], m[1][3], m[2][0], m[2][1], m[2][2], m[2][3], 0, 0, 0, 1);
  camera.matrix.copy(v).invert(); camera.matrixWorld.copy(camera.matrix); camera.matrixWorldInverse.copy(v);
  const f = c.fpx, sx = c.shift[0], sy = c.shift[1];
  camera.projectionMatrix.set(f / 960, 0, sx / 960, 0, 0, f / 540, sy / 540, 0, 0, 0, -(FAR + NEAR) / (FAR - NEAR), -2 * FAR * NEAR / (FAR - NEAR), 0, 0, -1, 0);
  camera.projectionMatrixInverse.copy(camera.projectionMatrix).invert();
  camera.position.setFromMatrixPosition(camera.matrixWorld);
  return true;
}

// lumières accordées au décor : face chaude, contre-jour bleu des murs LED
scene.add(new THREE.HemisphereLight(0x8fa6ff, 0x1a1030, 1.1));
const key = new THREE.DirectionalLight(0xffe2c0, 2.1); key.position.set(0.8, -7, 7); key.target.position.set(0.8, 1, 1); scene.add(key, key.target);
const rim = new THREE.DirectionalLight(0x5a8cff, 2.4); rim.position.set(0, 10, 5); rim.target.position.set(0.8, 0, 1); scene.add(rim, rim.target);
const rimL = new THREE.DirectionalLight(0xff9a50, .9); rimL.position.set(-9, 3, 3); scene.add(rimL);

const grad = (() => { const d = new Uint8Array([90, 170, 255]); const t = new THREE.DataTexture(d, 3, 1, THREE.RedFormat); t.minFilter = t.magFilter = THREE.NearestFilter; t.needsUpdate = true; return t; })();
const toon = (color, extra = {}) => new THREE.MeshToonMaterial({ color, gradientMap: grad, ...extra });

// ---------- tenues des personnages ----------
const SP = {
  momie: { top: '#e9dfc2', pat: 'bandage', pc: '#a89a74', arm: 'top', leg: '#e9dfc2', legPat: true, shoe: '#a89a74' },
  pinup: { top: '#e8384f', pat: 'dots', pc: '#ffffff', arm: 'skin', skirt: true, leg: 'skin', shoe: '#c4122e' },
  catcheur: { top: 'skin', pat: 'straps', pc: '#2f7bff', arm: 'skin', leg: '#2f7bff', shoe: '#e8384f', belt: '#ffc53d' },
  savant: { top: '#f4f4f6', pat: 'coat', pc: '#c9ccd6', arm: 'top', leg: '#3a3f55', shoe: '#222', coat: true },
  vampire: { top: '#1c1c28', pat: 'vshirt', pc: '#ffffff', arm: 'top', leg: '#16161f', shoe: '#0c0c12', cape: '#b3122e' },
  pirate: { top: '#f4f4f6', pat: 'stripes', pc: '#e8384f', arm: 'top', leg: '#3a2a1a', shoe: '#1b120c', belt: '#2c1a12' },
  astronaute: { top: '#eef1f6', pat: 'panel', pc: '#2f7bff', arm: 'top', leg: '#e3e7ee', shoe: '#9aa3b2', thick: 1.25 },
  robot: { top: '#7f8ca0', pat: 'lights', pc: '#1d2633', arm: '#9aa7b8', leg: '#8592a6', shoe: '#5d6879', metal: true, hand: '#6d7a8d' },
  sorciere: { top: '#5b2a86', pat: 'collar', pc: '#ffc53d', arm: 'top', skirt: 'long', leg: '#3b1a5a', shoe: '#1d1424' },
  viking: { top: '#7a5230', pat: 'fur', pc: '#d9c7a5', arm: 'skin', leg: '#5a4030', shoe: '#8b6a45', belt: '#3b2a1a', fur: '#d9c7a5' },
  clown: { top: '#2f7bff', pat: 'clown', pc: '#ffc53d', arm: 'top', leg: '#ffc53d', shoe: '#e8384f', ruff: true, bigShoe: true },
  chef: { top: '#fafafa', pat: 'chef', pc: '#cfd3dc', arm: 'top', leg: 'checks', shoe: '#222', scarf: '#e8384f' },
  cowboy: { top: '#3d6aa8', pat: 'shirt', pc: '#2c4d80', arm: 'top', leg: '#2c4d80', shoe: '#6b3f1d', belt: '#5a3215', scarf: '#e8384f' },
  alien: { top: '#b9c3d6', pat: 'gem', pc: '#a855f7', arm: 'skin', leg: '#9aa4b8', shoe: '#6f7a90' },
  rockeur: { top: '#1f1f26', pat: 'jacket', pc: '#e8384f', arm: 'top', leg: '#18181e', shoe: '#0c0c10', belt: '#3a3a46' },
  mamie: { top: '#e78fb3', pat: 'pearls', pc: '#fffdf5', arm: 'top', skirt: true, leg: 'skin', shoe: '#6b4a2b', skirtCol: '#8a8f9c' },
  chevalier: { top: '#9aa3b2', pat: 'tabard', pc: '#2f7bff', arm: '#b8c0cc', leg: '#9aa3b2', shoe: '#7d8696', metal: true, hand: '#8a93a3' },
};
const texCache = {};
function patTex(id, sp, skin) {
  if (texCache[id]) return texCache[id];
  const c = document.createElement('canvas'); c.width = 512; c.height = 256; const g = c.getContext('2d');
  const base = sp.top === 'skin' ? skin : sp.top; g.fillStyle = base; g.fillRect(0, 0, 512, 256);
  const F = 256;                                   // le devant du torse est au centre de la texture (u = 0,5)
  g.fillStyle = sp.pc; g.strokeStyle = sp.pc;
  const P = sp.pat;
  if (P === 'dots') for (let y = 20; y < 256; y += 46) for (let x = (y / 46 % 2) * 23; x < 512; x += 46) { g.beginPath(); g.arc(x, y, 8, 0, 7); g.fill(); }
  if (P === 'stripes') for (let y = 10; y < 256; y += 40) g.fillRect(0, y, 512, 18);
  if (P === 'bandage') { g.lineWidth = 4; for (let y = 0; y < 300; y += 26) { g.beginPath(); g.moveTo(0, y); g.lineTo(512, y - 30 + (y % 52)); g.stroke(); } }
  if (P === 'straps') { g.fillRect(F - 95, 0, 26, 256); g.fillRect(F + 69, 0, 26, 256); }
  if (P === 'coat') { g.fillStyle = '#7b3fe4'; g.beginPath(); g.moveTo(F - 30, 0); g.lineTo(F, 40); g.lineTo(F + 30, 0); g.fill(); g.fillStyle = sp.pc; g.fillRect(F - 3, 40, 6, 216); g.fillRect(F + 60, 120, 44, 34); }
  if (P === 'vshirt') { g.fillStyle = '#fff'; g.beginPath(); g.moveTo(F - 44, 0); g.lineTo(F, 200); g.lineTo(F + 44, 0); g.fill(); g.fillStyle = '#b3122e'; g.beginPath(); g.moveTo(F - 16, 18); g.lineTo(F, 34); g.lineTo(F + 16, 18); g.lineTo(F, 8); g.fill(); }
  if (P === 'panel') { g.fillStyle = '#2f7bff'; g.fillRect(F - 70, 90, 60, 40); g.fillStyle = '#e8384f'; g.fillRect(F + 20, 90, 50, 18); g.fillStyle = '#21b866'; g.fillRect(F + 20, 114, 50, 14); g.strokeStyle = '#c8ced9'; g.lineWidth = 6; g.strokeRect(F - 110, 40, 220, 190); }
  if (P === 'lights') { g.fillStyle = '#1d2633'; g.fillRect(F - 70, 70, 140, 70); [['#21b866', -40], ['#ffc53d', 0], ['#e8384f', 40]].forEach(([c, dx]) => { g.fillStyle = c; g.beginPath(); g.arc(F + dx, 105, 13, 0, 7); g.fill(); }); g.strokeStyle = '#5d6879'; g.lineWidth = 4; for (let x = 0; x < 512; x += 64) { g.beginPath(); g.moveTo(x, 0); g.lineTo(x, 256); g.stroke(); } }
  if (P === 'collar') { g.lineWidth = 10; g.beginPath(); g.moveTo(F - 60, 0); g.lineTo(F, 60); g.lineTo(F + 60, 0); g.stroke(); g.fillStyle = '#3b1a5a'; g.fillRect(0, 150, 512, 14); }
  if (P === 'fur') { g.fillStyle = sp.pc; for (let x = 0; x < 512; x += 18) { g.beginPath(); g.arc(x, 14, 22, 0, 7); g.fill(); } g.fillStyle = '#5a3a20'; g.fillRect(0, 60, 512, 6); }
  if (P === 'clown') { g.fillRect(F - 50, 0, 100, 256); g.fillStyle = '#e8384f'; [70, 150, 220].forEach(y => { g.beginPath(); g.arc(F, y, 14, 0, 7); g.fill(); }); }
  if (P === 'chef') { g.fillStyle = sp.pc; [[-34, 90], [34, 90], [-34, 150], [34, 150], [-34, 210], [34, 210]].forEach(([dx, y]) => { g.beginPath(); g.arc(F + dx, y, 9, 0, 7); g.fill(); }); g.strokeStyle = '#e0e0e6'; g.lineWidth = 3; g.beginPath(); g.moveTo(F - 70, 40); g.lineTo(F + 10, 256); g.stroke(); }
  if (P === 'shirt') { g.fillStyle = sp.pc; for (let x = 0; x < 512; x += 32) g.fillRect(x, 0, 3, 256); for (let y = 0; y < 256; y += 32) g.fillRect(0, y, 512, 3); g.fillStyle = '#e0c060'; [80, 140, 200].forEach(y => { g.beginPath(); g.arc(F, y, 5, 0, 7); g.fill(); }); }
  if (P === 'gem') { g.fillStyle = sp.pc; g.beginPath(); g.moveTo(F, 50); g.lineTo(F + 22, 90); g.lineTo(F, 130); g.lineTo(F - 22, 90); g.fill(); g.strokeStyle = '#8792a8'; g.lineWidth = 5; g.beginPath(); g.moveTo(0, 170); g.lineTo(512, 170); g.stroke(); }
  if (P === 'jacket') { g.fillStyle = sp.pc; g.beginPath(); g.moveTo(F - 40, 0); g.lineTo(F, 256); g.lineTo(F + 40, 0); g.fill(); g.strokeStyle = '#3a3a46'; g.lineWidth = 8; g.beginPath(); g.moveTo(F - 70, 0); g.lineTo(F - 40, 256); g.moveTo(F + 70, 0); g.lineTo(F + 40, 256); g.stroke(); g.fillStyle = '#cfd3dc'; g.beginPath(); g.arc(F - 90, 120, 6, 0, 7); g.arc(F + 90, 120, 6, 0, 7); g.fill(); }
  if (P === 'pearls') { g.fillStyle = sp.pc; for (let i = 0; i < 11; i++) { const a = i / 10 * Math.PI; g.beginPath(); g.arc(F - 70 + i * 14, 10 + Math.sin(a) * 40, 8, 0, 7); g.fill(); } g.fillStyle = '#fff'; [110, 160, 210].forEach(y => { g.beginPath(); g.arc(F, y, 6, 0, 7); g.fill(); }); }
  if (P === 'tabard') { g.fillRect(F - 70, 0, 140, 256); g.fillStyle = '#ffc53d'; g.fillRect(F - 8, 40, 16, 120); g.fillRect(F - 40, 80, 80, 16); g.strokeStyle = '#7d8696'; g.lineWidth = 3; for (let y = 0; y < 256; y += 22) { g.beginPath(); g.moveTo(0, y); g.lineTo(F - 75, y); g.moveTo(F + 75, y); g.lineTo(512, y); g.stroke(); } }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4; texCache[id] = t; return t;
}
const checkTex = (() => { const c = document.createElement('canvas'); c.width = c.height = 64; const g = c.getContext('2d'); g.fillStyle = '#eee'; g.fillRect(0, 0, 64, 64); g.fillStyle = '#222'; for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) if ((x + y) % 2) g.fillRect(x * 8, y * 8, 8, 8); const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(2, 4); t.colorSpace = THREE.SRGBColorSpace; return t; })();

// ---------- têtes (dessins SVG existants) ----------
const headTex = {};
function getHead(av, ex) {
  const k = av + ':' + ex; if (headTex[k]) return headTex[k];
  const c = document.createElement('canvas'); c.width = 320; c.height = 356;
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4; headTex[k] = t;
  const img = new Image(); img.onload = () => { c.getContext('2d').drawImage(img, 0, 0, 320, 356); t.needsUpdate = true; };
  img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(window.AVATAR_HEAD_SVG(av, ex).replace('<svg ', '<svg width="200" height="222" '));
  return t;
}

// ---------- géométries partagées ----------
const G = {
  cap: new THREE.CylinderGeometry(1, 1, 1, 12, 1),   // membres : cylindre + articulations sphériques
  sph: new THREE.SphereGeometry(1, 16, 12),
  head: new THREE.PlaneGeometry(.62, .62 * 222 / 200),
  box: new THREE.BoxGeometry(1, 1, 1),
};
function lathe(pts, seg = 28) { return new THREE.LatheGeometry(pts.map(([r, y]) => new THREE.Vector2(r, y)), seg, Math.PI, Math.PI * 2); }
const TORSO = lathe([[.001, .6], [.15, .6], [.16, .7], [.155, .85], [.18, 1.02], [.205, 1.13], [.18, 1.2], [.09, 1.25], [.001, 1.255]]);
const SKIRT = lathe([[.001, .32], [.27, .32], [.22, .5], [.165, .64], [.15, .7], [.001, .7]]);
const ROBE = lathe([[.001, .04], [.3, .04], [.25, .3], [.19, .6], [.16, .72], [.001, .72]]);
const RUFF = new THREE.TorusGeometry(.13, .045, 8, 18);
const shadowTex = (() => { const c = document.createElement('canvas'); c.width = c.height = 128; const g = c.getContext('2d'); const r = g.createRadialGradient(64, 64, 4, 64, 64, 64); r.addColorStop(0, 'rgba(0,0,0,.75)'); r.addColorStop(1, 'rgba(0,0,0,0)'); g.fillStyle = r; g.fillRect(0, 0, 128, 128); return new THREE.CanvasTexture(c); })();

function setLimb(m, a, b, r) {   // cylindre entre deux points (repère local du personnage)
  const d = new THREE.Vector3().subVectors(b, a), L = d.length();
  m.position.copy(a).addScaledVector(d, .5); m.scale.set(r, L, r);
  m.quaternion.setFromUnitVectors(UP, d.normalize());
}
const UP = new THREE.Vector3(0, 1, 0), V = (x, y, z) => new THREE.Vector3(x, y, z);

// ---------- pupitre ----------
const DESK_W = .64, DESK_H = .72, DESK_D = .42, BODY_S = 1.12, HEAD_S = 1.15;
function deskFace() {
  const c = document.createElement('canvas'); c.width = 256; c.height = 344; const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4;
  return { c, t, key: '' };
}
function drawFace(f, color, score, name) {
  const k = color + '|' + score + '|' + name; if (f.key === k) return; f.key = k;
  const g = f.c.getContext('2d'), W = 256, H = 344;
  const gr = g.createLinearGradient(0, 0, 0, H); gr.addColorStop(0, '#3a2f8f'); gr.addColorStop(.55, '#231a68'); gr.addColorStop(1, '#120c3c');
  g.fillStyle = gr; g.fillRect(0, 0, W, H);
  g.fillStyle = color; g.fillRect(0, 0, W, 16);
  g.fillStyle = 'rgba(255,255,255,.18)'; g.fillRect(18, 30, W - 36, 3);
  g.fillStyle = '#04100a'; g.strokeStyle = '#6a5fd0'; g.lineWidth = 5; rr(g, 26, 52, W - 52, 92, 14); g.fill(); g.stroke();
  g.font = '700 70px "Courier New",monospace'; g.textAlign = 'center'; g.textBaseline = 'middle';
  g.shadowColor = '#2bff8a'; g.shadowBlur = 16; g.fillStyle = '#7dffb3'; g.fillText(String(score), W / 2, 100); g.shadowBlur = 0;
  let fs = 44; g.font = `800 ${fs}px system-ui,sans-serif`; while (g.measureText(name).width > W - 24 && fs > 18) { fs -= 2; g.font = `800 ${fs}px system-ui,sans-serif`; }
  g.fillStyle = '#fff'; g.fillText(name, W / 2, 205);
  g.fillStyle = color; g.globalAlpha = .55; g.fillRect(30, 250, W - 60, 6); g.globalAlpha = 1;
  g.strokeStyle = 'rgba(255,197,61,.9)'; g.lineWidth = 6; g.strokeRect(3, 3, W - 6, H - 6);
  f.t.needsUpdate = true;
}
function rr(g, x, y, w, h, r) { g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); }

// ---------- un candidat ----------
const chars = {};
const slotOf = {};
function makeChar(id, av) {
  const sp = SP[av] || SP.momie, spec = window.AVATAR_SPEC(av), skin = spec.skin;
  const col = v => v === 'skin' ? skin : v === 'top' ? (sp.top === 'skin' ? skin : sp.top) : v;
  const mats = [];
  const M = (c, extra) => { const m = toon(c, extra); m.userData.base = m.color.clone(); mats.push(m); return m; };
  const mSkin = M(skin), mTop = M(0xffffff, { map: patTex(av, sp, skin) }), mArm = M(col(sp.arm)), mHand = M(sp.hand || skin);
  const mLeg = sp.leg === 'checks' ? M(0xffffff, { map: checkTex }) : M(col(sp.leg)), mShoe = M(sp.shoe);
  if (sp.metal) [mArm, mLeg, mHand].forEach(m => { m.emissive = new THREE.Color(0x111522); });

  const root = new THREE.Group();            // repère du pupitre (Y vers le haut, devant = +Z)
  const body = new THREE.Group(); body.position.z = -.4; body.scale.setScalar(BODY_S); root.add(body);
  const upper = new THREE.Group(); upper.position.y = .62; body.add(upper);   // pivot à la taille
  const mk = (g, m, parent) => { const o = new THREE.Mesh(g, m); parent.add(o); return o; };
  // jambes
  const legs = [-1, 1].map(s => {
    const th = mk(G.cap, mLeg, body), sh = mk(G.cap, mLeg, body), shoe = mk(G.sph, mShoe, body);
    const r = .065 * (sp.thick || 1);
    setLimb(th, V(s * .085, .63, 0), V(s * .09, .36, .02), r); setLimb(sh, V(s * .09, .36, .02), V(s * .09, .1, 0), r * .9);
    const kn = mk(G.sph, mLeg, body); kn.scale.setScalar(r); kn.position.set(s * .09, .36, .02);
    const bs = sp.bigShoe ? 1.6 : 1; shoe.scale.set(.075 * bs, .055, .13 * bs); shoe.position.set(s * .09, .055, .05 * bs);
    return [th, sh, shoe];
  });
  if (sp.skirt) { const sk = mk(sp.skirt === 'long' ? ROBE : SKIRT, sp.skirtCol ? M(sp.skirtCol) : mTop, body); sk.scale.z = .8; }
  const torso = mk(TORSO, mTop, upper); torso.position.y = -.62; torso.scale.set(1.02 * (sp.thick || 1), 1, .72 * (sp.thick || 1));
  if (sp.belt) { const b = mk(G.cap, M(sp.belt), upper); b.scale.set(.163, .04, .163 * .74); b.position.y = .01; }
  const neck = mk(G.cap, mSkin, upper); neck.scale.set(.05, .12, .05); neck.position.y = .66;
  if (sp.ruff) { const rf = mk(RUFF, M('#ffffff'), upper); rf.rotation.x = Math.PI / 2; rf.position.y = .62; rf.scale.set(1, .75, 1); }
  if (sp.fur) { const rf = mk(RUFF, M(sp.fur), upper); rf.rotation.x = Math.PI / 2; rf.position.y = .58; rf.scale.set(1.45, 1, 1.3); }
  if (sp.scarf) { const rf = mk(RUFF, M(sp.scarf), upper); rf.rotation.x = Math.PI / 2; rf.position.y = .6; rf.scale.set(.75, .6, .7); }
  if (sp.cape) {
    const cg = new THREE.PlaneGeometry(.56, 1.05, 1, 4); const cp = mk(cg, M(sp.cape, { side: THREE.DoubleSide }), upper);
    cp.position.set(0, .1, -.17); cp.rotation.x = .12;
    const col2 = mk(new THREE.ConeGeometry(.2, .2, 14, 1, true), M('#16161f', { side: THREE.DoubleSide }), upper); col2.position.set(0, .66, -.02); col2.rotation.x = Math.PI;
  }
  // bras : épaule → coude → main (positions animées)
  const arms = [-1, 1].map(s => ({ s, up: mk(G.cap, mArm, upper), lo: mk(G.cap, mArm, upper), hand: mk(G.sph, mHand, upper), el: mk(G.sph, mArm, upper), shd: mk(G.sph, mArm, upper) }));
  arms.forEach(a => { a.hand.scale.setScalar(.058 * (sp.thick || 1)); a.el.scale.setScalar(.05 * (sp.thick || 1)); a.shd.scale.setScalar(.062 * (sp.thick || 1)); a.shd.position.set(a.s * .215, .5, 0); });
  // tête : dessin SVG sur un plan
  const headM = new THREE.MeshBasicMaterial({ map: getHead(av, 'neutre'), transparent: true, alphaTest: .02, depthWrite: true });
  const headPivot = new THREE.Group(); headPivot.position.y = .7; headPivot.scale.setScalar(HEAD_S); upper.add(headPivot);
  const head = new THREE.Mesh(G.head, headM); head.position.y = .12 + .02; headPivot.add(head);
  // pupitre
  const face = deskFace();
  const mDesk = toon('#231a68'), mFront = new THREE.MeshBasicMaterial({ map: face.t }), mTopS = new THREE.MeshBasicMaterial({ color: 0xffffff }), mGold = new THREE.MeshBasicMaterial({ color: 0xffb02e });
  const desk = new THREE.Group(); root.add(desk);
  const db = mk(G.box, mDesk, desk); db.scale.set(DESK_W, DESK_H, DESK_D); db.position.y = DESK_H / 2;
  const fr = mk(new THREE.PlaneGeometry(DESK_W * .96, DESK_H * .96), mFront, desk); fr.position.set(0, DESK_H / 2, DESK_D / 2 + .002);
  const top = mk(G.box, mTopS, desk); top.scale.set(DESK_W + .05, .045, DESK_D + .05); top.position.y = DESK_H + .02;
  const trim = mk(G.box, mGold, desk); trim.scale.set(DESK_W + .06, .012, DESK_D + .06); trim.position.y = DESK_H - .004;
  const lamp = mk(G.box, new THREE.MeshBasicMaterial({ color: 0x4a3fa8 }), desk); lamp.scale.set(.14, .035, .06); lamp.position.set(0, DESK_H + .06, -.12);
  const glow = mk(new THREE.PlaneGeometry(DESK_W * 1.6, DESK_H * 1.5), new THREE.MeshBasicMaterial({ color: 0x21b866, transparent: true, opacity: 0, blending: THREE.AdditiveBlending, depthWrite: false, map: shadowTex }), desk);
  glow.position.set(0, DESK_H / 2, DESK_D / 2 + .03);
  const shd = new THREE.Mesh(new THREE.PlaneGeometry(1.1, .95), new THREE.MeshBasicMaterial({ map: shadowTex, transparent: true, depthWrite: false, opacity: .85 }));
  shd.rotation.x = -Math.PI / 2; shd.position.set(0, .004, -.12); root.add(shd);
  // reflet du pupitre dans l'estrade brillante
  const refl = new THREE.Group(); refl.scale.y = -1; root.add(refl);
  const rb = new THREE.Mesh(G.box, new THREE.MeshBasicMaterial({ color: 0x3a2f8f, transparent: true, opacity: .22, depthWrite: false })); rb.scale.set(DESK_W, DESK_H * .5, DESK_D); rb.position.y = DESK_H * .25; refl.add(rb);
  const rt = new THREE.Mesh(G.box, new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: .16, depthWrite: false })); rt.scale.set(DESK_W, .03, DESK_D); rt.position.y = .02; refl.add(rt);
  // faisceau quand il est mis en lumière
  const beam = new THREE.Mesh(new THREE.CylinderGeometry(.12, .55, 3.2, 24, 1, true), new THREE.MeshBasicMaterial({ color: 0xfff0be, transparent: true, opacity: 0, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide }));
  beam.position.set(0, 1.9, -.35); root.add(beam);

  const holder = new THREE.Group(); holder.rotation.x = Math.PI / 2; holder.add(root);   // Y-haut → Z-haut, devant = -Y monde
  const slot = new THREE.Group(); slot.add(holder); scene.add(slot);
  return { id, av, slot, root, body, upper, torso, arms, headPivot, head, headM, desk, face, mTopS, lamp, glow, beam, mats, ex: 'neutre', fx: {}, t0: Math.random() * 10 };
}
function place(ch, k) {
  const [x, y, rz] = CAMS.A.slots[k]; ch.slot.position.set(x, y, CAMS.A.riser); ch.slot.rotation.z = rz; ch.k = k;
}

// ---------- synchronisation avec l'état du jeu ----------
let players = [], shot = 'A', on = false;
function freeSlot() { const used = new Set(Object.values(slotOf)); return CAMS.A.order.find(k => !used.has(k)); }
function update(s) {
  if (!s) return;
  players = s.players || [];
  const ids = new Set(players.map(p => p.id));
  Object.keys(chars).forEach(id => { if (!ids.has(id) || chars[id].av !== (players.find(p => p.id === id) || {}).avatar) { scene.remove(chars[id].slot); delete chars[id]; if (!ids.has(id)) delete slotOf[id]; } });
  players.forEach(p => {
    if (slotOf[p.id] === undefined) { const k = freeSlot(); if (k === undefined) return; slotOf[p.id] = k; }
    if (!chars[p.id]) { chars[p.id] = makeChar(p.id, p.avatar); place(chars[p.id], slotOf[p.id]); }
    chars[p.id].color = p.color;
  });
  on = stage.classList.contains('s3d');
}
function setShot(k) { if (useCam(k)) shot = k; }

// ---------- animation ----------
const clock = new THREE.Clock(); let last = 0;
const tmpV = new THREE.Vector3();
function animate(ch, t, dt, el) {
  const cls = el ? el.classList : { contains: () => false };
  const S = n => cls.contains(n);
  // mimique (lue sur le dessin caché du pupitre DOM)
  if (readDom) {
    const svg = el && el.querySelector('.avw svg'); const m = svg && /ex-(\w+)/.exec(svg.getAttribute('class') || '');
    const ex = m ? m[1] : 'neutre'; if (ex !== ch.ex) { ch.ex = ex; ch.headM.map = getHead(ch.av, ex); ch.headM.needsUpdate = true; }
    // pupitre : score et nom affichés par la page
    const scr = el && el.querySelector('.scr'), pl = el && el.querySelector('.plate');
    drawFace(ch.face, ch.color || '#888', scr ? scr.textContent : '0', pl ? pl.textContent : '');
    ch.mTopS.color.set(ch.color || '#888');
  }
  // états
  const fx = ch.fx; ['joy', 'buzz', 'sad'].forEach(n => { if (S(n) && !fx[n]) fx[n] = t; if (!S(n)) fx[n] = 0; });
  const tt = t + ch.t0;
  let jump = 0; if (fx.joy) { const u = t - fx.joy; if (u < 1.65) jump = Math.abs(Math.sin(u / .55 * Math.PI)) * .13; }
  let pop = 0; if (fx.buzz) { const u = t - fx.buzz; if (u < .5) pop = Math.sin(u / .5 * Math.PI) * .06; }
  const sadK = fx.sad ? Math.min(1, (t - fx.sad) / .8) : 0;
  const hold = S('holder');
  ch.body.position.y = jump + pop * .5;
  ch.body.position.x = hold ? Math.sin(t * 40) * .015 : 0;
  ch.upper.rotation.z = Math.sin(tt * .9) * .035;
  ch.upper.rotation.x = .04 + sadK * .22 + Math.sin(tt * 1.7) * .012;
  ch.torso.scale.y = 1 + Math.sin(tt * 2.1) * .012;
  ch.headPivot.rotation.z = Math.sin(tt * 1.1 + 1) * .05 - sadK * .05;
  ch.headPivot.position.y = .7 - sadK * .03 + Math.sin(tt * 2.1) * .004;
  // la tête regarde un peu vers la caméra
  tmpV.copy(camera.position); ch.root.worldToLocal(tmpV); tmpV.sub(V(0, 1.55, -.4));
  ch.headPivot.rotation.y = Math.atan2(tmpV.x, tmpV.z) * .55;
  // bras
  const up = fx.joy && t - fx.joy < 2.2;
  ch.arms.forEach(a => {
    const s = a.s, sh = V(s * .215, .5, 0);
    let el2, hd;
    if (up) { const w = Math.sin(tt * 9 + s) * .05; el2 = V(s * .33, .78, .05); hd = V(s * (.36 + w), 1.02, .08); }
    else if (sadK > 0) { el2 = V(s * .26, .18, .06); hd = V(s * .22, .0 + .07 * (1 - sadK), .2); }
    else if (hold) { el2 = V(s * .25, .25, .2); hd = V(s * .12, .4, .36 + Math.sin(t * 40) * .01); }
    else { const b = Math.sin(tt * 1.3 + s) * .008; el2 = V(s * .28, .2, .12); hd = V(s * .19, .07 + b, .34); }
    if (pop && s > 0) hd.y += pop * 2;
    const r = .052 * (SP[ch.av]?.thick || 1);
    setLimb(a.up, sh, el2, r); setLimb(a.lo, el2, hd, r * .92); a.hand.position.copy(hd); a.el.position.copy(el2);
  });
  // lumières du pupitre
  ch.lamp.material.color.set(S('done') ? 0xffc53d : 0x4a3fa8);
  const g = S('win') ? 0x21b866 : S('lose') ? 0xe8384f : 0; ch.glow.material.color.set(g || 0x000000); ch.glow.material.opacity = g ? .9 : 0;
  ch.beam.material.opacity += ((S('lit') ? .22 : 0) - ch.beam.material.opacity) * Math.min(1, dt * 6);
  // éliminé / déconnecté
  const out = S('out'), off = S('off');
  const k = out ? .45 : 1;
  const st = (out ? 1 : 0) + (off ? 2 : 0);
  if (st !== ch.st) { ch.st = st; ch.mats.forEach(m => { m.color.copy(m.userData.base); if (out) { const l = m.color.r * .3 + m.color.g * .59 + m.color.b * .11; m.color.setRGB(l * k, l * k, l * k); } if (m.transparent !== off) { m.transparent = off; m.needsUpdate = true; } m.opacity = off ? .45 : 1; }); }
  ch.headM.color.setScalar(out ? .55 : 1); ch.headM.opacity = off ? .45 : 1;
}

// superpositions DOM (points gagnés, couronne, tarte, bombe…) calées sur la tête 3D
const proj = new THREE.Vector3();
function placeOverlay(ch, el) {
  // point fixe de la tête (sans l'animation) : la bulle ne tremble pas et le DOM n'est pas retouché à chaque image
  const wp = new THREE.Vector3(0, .62 * BODY_S + (.7 + .14) * BODY_S, -.4); ch.root.localToWorld(wp);
  const c = CAMS[shot]; const m = c.view;
  const x = m[0][0] * wp.x + m[0][1] * wp.y + m[0][2] * wp.z + m[0][3], y = m[1][0] * wp.x + m[1][1] * wp.y + m[1][2] * wp.z + m[1][3], d = -(m[2][0] * wp.x + m[2][1] * wp.y + m[2][2] * wp.z + m[2][3]);
  const u = 960 - c.shift[0] + c.fpx * x / d, v = 540 + c.shift[1] - c.fpx * y / d, sc = c.fpx / d * .62 * HEAD_S * BODY_S / 197;
  const key = shot + '|' + u.toFixed(0) + '|' + v.toFixed(0) + '|' + sc.toFixed(3);
  if (el.dataset.k3 === key) return; el.dataset.k3 = key;
  el.style.setProperty('--w', '210px'); el.style.setProperty('--x', (u - 105).toFixed(1) + 'px'); el.style.setProperty('--y', (v - 103).toFixed(1) + 'px');
  el.style.setProperty('--s', sc.toFixed(4)); el.style.transformOrigin = '105px 103px'; el.style.zIndex = 1000 - Math.round(d * 20);
}

let podsC = null, readDom = true, nFrame = 0, perfT = 0, perfN = 0, perfSum = 0;
function frame(now) {
  requestAnimationFrame(frame);
  // 30 images/s suffisent pour des personnages : la TV garde de la marge pour le reste
  const step = stage.classList.contains('ultra') ? 48 : 32;
  if (now - last < step) return;
  const dt = Math.min(.1, (now - last) / 1000); last = now;
  readDom = (nFrame++ % 3) === 0;
  on = stage.classList.contains('s3d') && !stage.classList.contains('nobar');
  canvas.style.visibility = on ? 'visible' : 'hidden';
  if (!on) return;
  const t = clock.getElapsedTime();
  if (readDom || !podsC) { podsC = {}; document.querySelectorAll('#bar .pod').forEach(e => podsC[e.dataset.id] = e); }
  const pods = podsC;
  const t1 = performance.now();
  Object.values(chars).forEach(ch => { const el = pods[ch.id]; animate(ch, t, dt, el); if (el && readDom) placeOverlay(ch, el); });
  renderer.render(scene, camera);
  // mesure : si l'image 3D prend trop de temps, on baisse sa définition
  perfSum += performance.now() - t1; perfN++;
  if (now - perfT > 3000) { const avg = perfSum / perfN; perfT = now; perfSum = perfN = 0; if (avg > 14 && slow > .55) { slow -= .15; fitRes(); } }
}

stage.classList.add('c3d');
setShot(window.__shot || 'A');
window.C3D = { update, setShot };
update(window.__TVS);
requestAnimationFrame(frame);
