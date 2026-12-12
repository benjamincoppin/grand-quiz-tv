// Avatars des candidats : dessins vectoriels avec 5 mimiques.
// AVATAR_SVG(id, mimique) renvoie un <svg>. Mimiques : neutre, joie, triste, surpris, reflechit.
(function () {
  const sh = (hex, amt) => { // éclaircit (+) ou assombrit (-) une couleur
    let c = hex.replace('#', ''); if (c.length === 3) c = c.split('').map(x => x + x).join('');
    const n = parseInt(c, 16); let r = n >> 16, g = (n >> 8) & 255, b = n & 255;
    const f = v => Math.max(0, Math.min(255, Math.round(amt > 0 ? v + (255 - v) * amt : v * (1 + amt))));
    return '#' + [f(r), f(g), f(b)].map(v => v.toString(16).padStart(2, '0')).join('');
  };
  const INK = '#2a1a2e';

  // ---------- visage ----------
  function eyes(e, o) {
    const pts = [[78, 98], [122, 98]]; const big = o.bigEyes ? 1.35 : 1;
    const white = o.eyeWhite || '#fff', pupil = o.pupil || INK;
    return `<g class="eyes">` + pts.map(([x, y], i) => {
      if (o.patch && i === 1) return '';
      if (e === 'joie') return `<path d="M${x - 10 * big} ${y + 3} Q${x} ${y - 10 * big} ${x + 10 * big} ${y + 3}" stroke="${INK}" stroke-width="4.5" fill="none" stroke-linecap="round"/>`;
      const rx = (e === 'surpris' ? 13 : 11) * big, ry = (e === 'surpris' ? 15 : 13) * big;
      const pr = (e === 'surpris' ? 4.5 : 6.5) * big;
      const dx = e === 'reflechit' ? 4 : 1, dy = e === 'reflechit' ? -5 : e === 'triste' ? 4 : 2;
      const lash = o.lashes ? `<path d="M${x - rx} ${y - 4} l-6 -5 M${x - rx + 5} ${y - ry + 2} l-4 -6 M${x + rx} ${y - 4} l6 -5" stroke="${INK}" stroke-width="2.5" stroke-linecap="round"/>` : '';
      return `<ellipse cx="${x}" cy="${y}" rx="${rx}" ry="${ry}" fill="${white}" stroke="${sh(o.skin, -.35)}" stroke-width="1.5"/>` +
        `<circle cx="${x + dx}" cy="${y + dy}" r="${pr}" fill="${pupil}"/><circle cx="${x + dx + 2.5}" cy="${y + dy - 2.5}" r="${pr * .35}" fill="#fff"/>` +
        (e === 'triste' ? `<path d="M${x - rx} ${y - ry * .2} Q${x} ${y - ry * 1.15} ${x + rx} ${y - ry * .2} L${x + rx} ${y - ry - 2} L${x - rx} ${y - ry - 2}Z" fill="${o.skin}"/>` : '') + lash;
    }).join('') + `</g>`;
  }
  function brows(e, o) {
    if (o.noBrows) return '';
    const c = o.brow || sh(o.hair || '#3b2a20', -.2), w = o.thickBrows ? 7 : 5;
    const L = { neutre: 'M64 80 Q77 74 90 79', joie: 'M64 78 Q77 70 90 76', triste: 'M64 80 Q78 79 90 71', surpris: 'M64 72 Q77 63 90 70', reflechit: 'M64 81 Q77 77 90 80' }[e];
    const R = { neutre: 'M110 79 Q123 74 136 80', joie: 'M110 76 Q123 70 136 78', triste: 'M110 71 Q122 79 136 80', surpris: 'M110 70 Q123 63 136 72', reflechit: 'M110 72 Q123 64 136 70' }[e];
    return `<path d="${L}" stroke="${c}" stroke-width="${w}" fill="none" stroke-linecap="round"/>` + (o.patch ? '' : `<path d="${R}" stroke="${c}" stroke-width="${w}" fill="none" stroke-linecap="round"/>`);
  }
  function mouth(e, o) {
    const lip = o.lips;
    if (e === 'joie') return `<path d="M78 122 Q100 156 122 122 Q100 128 78 122Z" fill="#7a1f2b" stroke="${lip || INK}" stroke-width="${lip ? 4 : 2.5}"/><path d="M90 136 Q100 146 110 136 Q100 131 90 136Z" fill="#ff8a9a"/><path d="M82 123 Q100 128 118 123 L117 127 Q100 131 83 127Z" fill="#fff"/>` + (o.fangs ? `<path d="M87 127 l3 8 l3 -8 M107 127 l3 8 l3 -8" fill="#fff"/>` : '');
    if (e === 'triste') return `<path d="M84 136 Q100 122 116 136" stroke="${lip || INK}" stroke-width="${lip ? 6 : 4}" fill="none" stroke-linecap="round"/>`;
    if (e === 'surpris') return `<ellipse cx="100" cy="132" rx="9" ry="12" fill="#7a1f2b" stroke="${lip || INK}" stroke-width="${lip ? 4 : 2.5}"/>`;
    if (e === 'reflechit') return `<path d="M88 132 Q100 128 114 124" stroke="${lip || INK}" stroke-width="${lip ? 6 : 4}" fill="none" stroke-linecap="round"/>`;
    return `<path d="M84 126 Q100 140 116 126" stroke="${lip || INK}" stroke-width="${lip ? 6 : 4}" fill="none" stroke-linecap="round"/>` + (o.fangs ? `<path d="M90 129 l3 7 l3 -6 M104 130 l3 6 l3 -7" fill="#fff"/>` : '');
  }

  // ---------- assemblage ----------
  let N = 0;
  function build(id, o, e, headOnly) {
    const sk = o.skin, uid = 'av' + id + (++N).toString(36);
    const defs = `<defs>
      <radialGradient id="${uid}s" cx="40%" cy="32%" r="75%"><stop offset="0" stop-color="${sh(sk, .35)}"/><stop offset=".55" stop-color="${sk}"/><stop offset="1" stop-color="${sh(sk, -.3)}"/></radialGradient>
      <linearGradient id="${uid}o" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${sh(o.outfit, .25)}"/><stop offset="1" stop-color="${sh(o.outfit, -.35)}"/></linearGradient>
      <radialGradient id="${uid}h" cx="38%" cy="25%" r="80%"><stop offset="0" stop-color="${sh(o.hair || '#333', .3)}"/><stop offset="1" stop-color="${sh(o.hair || '#333', -.3)}"/></radialGradient>
      <clipPath id="${uid}c"><ellipse cx="100" cy="95" rx="${o.headRx || 58}" ry="${o.headRy || 62}"/></clipPath>
      ${o.defs ? o.defs(uid) : ''}</defs>`;
    const body = headOnly ? '' : o.body ? o.body(uid) : `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${uid}o)"/>`;
    const neck = headOnly ? `<path d="M86 140 h28 v14 q-14 6 -28 0Z" fill="${sh(sk, -.18)}"/>` : `<path d="M84 140 h32 v28 q-16 8 -32 0Z" fill="${sh(sk, -.18)}"/>`;
    const head = o.head ? o.head(uid) : `<ellipse cx="42" cy="102" rx="11" ry="14" fill="${sh(sk, -.12)}"/><ellipse cx="158" cy="102" rx="11" ry="14" fill="${sh(sk, -.12)}"/>` +
      `<ellipse cx="100" cy="95" rx="${o.headRx || 58}" ry="${o.headRy || 62}" fill="url(#${uid}s)"/><ellipse cx="82" cy="62" rx="22" ry="12" fill="#fff" opacity=".18"/>`;
    const nose = o.nose !== undefined ? o.nose : `<ellipse cx="100" cy="114" rx="6" ry="4.5" fill="${sh(sk, -.15)}"/>`;
    const cheeks = e === 'joie' || o.blush ? `<circle cx="70" cy="118" r="9" fill="#ff6b8a" opacity=".3"/><circle cx="130" cy="118" r="9" fill="#ff6b8a" opacity=".3"/>` : '';
    const sweat = e === 'triste' || e === 'surpris' ? `<path class="sweat" d="M150 70 q6 10 0 14 q-6 -4 0 -14Z" fill="#7cc8ff" opacity=".85"/>` : '';
    return `<svg viewBox="0 0 200 222" xmlns="http://www.w3.org/2000/svg" class="avatar ex-${e}">${defs}
      ${headOnly ? '' : '<ellipse cx="100" cy="218" rx="80" ry="6" fill="#000" opacity=".25"/>'}
      ${o.back ? o.back(uid, e) : ''}${body}${neck}${head}${o.mid ? o.mid(uid, e) : ''}
      ${brows(e, o)}${eyes(e, o)}${nose}${cheeks}${mouth(e, o)}${o.front ? o.front(uid, e) : ''}${sweat}</svg>`;
  }

  // ---------- les personnages ----------
  const A = {};
  A.momie = { name: 'La Momie', skin: '#d8ccaa', outfit: '#cfc29c', hair: '#8a7b5a', noBrows: true, pupil: '#2e7d32',
    mid: u => `<g clip-path="url(#${u}c)" stroke="#a89a74" stroke-width="2" fill="#e9dfc2" opacity=".95">` +
      [[30, -12], [52, 8], [74, -6], [136, 10], [152, -8], [168, 6]].map(([y, r]) => `<rect x="30" y="${y}" width="140" height="14" transform="rotate(${r} 100 ${y + 7})"/>`).join('') + `</g>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><g stroke="#a89a74" stroke-width="2" fill="none"><path d="M30 196 Q100 176 170 200"/><path d="M26 212 Q100 192 175 214"/><path d="M60 170 L48 222"/></g>`,
    front: () => `<path d="M148 120 q12 6 20 -2" stroke="#e9dfc2" stroke-width="8" fill="none" stroke-linecap="round"/>` };
  A.pinup = { name: 'La Pin-up', skin: '#f6c9ad', outfit: '#e8384f', hair: '#7a2a1c', lips: '#d81b3c', lashes: true, blush: true,
    back: u => `<path d="M38 110 C20 60 50 20 100 22 C150 20 182 60 164 112 C176 140 160 160 148 150 C160 110 150 80 100 76 C50 80 40 110 52 150 C40 160 24 140 38 110Z" fill="url(#${u}h)"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/>` + [[50, 190], [80, 178], [120, 178], [150, 192], [70, 210], [100, 200], [132, 210]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="5" fill="#fff"/>`).join('') + `<path d="M84 162 Q100 180 116 162" fill="${'#f6c9ad'}"/>`,
    front: u => `<path d="M46 62 C60 30 140 30 154 62 C140 50 60 50 46 62Z" fill="url(#${u}h)"/><path d="M42 60 C70 36 130 36 158 60 L162 48 C130 22 70 22 38 48Z" fill="#e8384f"/>` +
      [[60, 44], [82, 36], [104, 33], [126, 37], [146, 46]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="3.5" fill="#fff"/>`).join('') + `<path d="M150 42 q18 -14 22 4 q-10 -2 -14 8Z" fill="#e8384f"/><circle cx="124" cy="124" r="2.2" fill="${INK}"/>` };
  A.catcheur = { name: 'Le Catcheur', skin: '#c98b5e', outfit: '#c98b5e', hair: '#222', noBrows: true, thickBrows: true,
    mid: u => `<g clip-path="url(#${u}c)"><rect x="30" y="20" width="140" height="102" fill="#e8384f"/><path d="M100 30 L112 70 L100 62 L88 70Z" fill="#ffc53d"/>` +
      `<path d="M60 84 Q78 66 96 86 Q78 112 60 84Z M104 86 Q122 66 140 84 Q122 112 104 86Z" fill="#ffc53d"/><path d="M74 112 Q100 104 126 112 L126 160 L74 160Z" fill="url(#${u}s)"/></g>` +
      `<path d="M66 86 Q78 72 92 87 Q78 104 66 86Z M108 87 Q122 72 134 86 Q122 104 108 87Z" fill="#fff"/>`,
    body: u => `<path d="M14 222 C16 172 54 156 100 156 C146 156 184 172 186 222Z" fill="url(#${u}s)"/><path d="M60 166 L66 222 M140 166 L134 222" stroke="#2f7bff" stroke-width="12"/><path d="M84 196 q16 -8 32 0" stroke="${sh('#c98b5e', -.3)}" stroke-width="3" fill="none"/>`};
  A.savant = { name: 'Le Savant fou', skin: '#f1d2b8', outfit: '#f4f4f6', hair: '#e9ecf2', brow: '#d8dce6', thickBrows: true,
    back: u => `<path d="M30 110 L8 84 L34 86 L14 52 L44 64 L40 24 L66 48 L80 14 L94 44 L112 10 L120 44 L144 16 L144 52 L176 34 L162 70 L194 72 L168 96 L190 118 L160 112Z" fill="url(#${u}h)"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M100 168 L76 222 M100 168 L124 222" stroke="#c9ccd6" stroke-width="3"/><path d="M84 168 L100 178 L116 168 L116 186 L100 178 L84 186Z" fill="#7b3fe4"/><rect x="128" y="196" width="22" height="16" rx="3" fill="#d6d9e2"/><path d="M132 196 v-10 M138 196 v-12" stroke="#2f7bff" stroke-width="3"/>`,
    front: () => `<path d="M44 60 Q100 44 156 60" stroke="#6b4a2b" stroke-width="7" fill="none"/><circle cx="74" cy="54" r="15" fill="#86d3ff" stroke="#6b4a2b" stroke-width="6" opacity=".9"/><circle cx="126" cy="54" r="15" fill="#86d3ff" stroke="#6b4a2b" stroke-width="6" opacity=".9"/><circle cx="70" cy="50" r="4" fill="#fff" opacity=".8"/><circle cx="122" cy="50" r="4" fill="#fff" opacity=".8"/>` };
  A.vampire = { name: 'Le Vampire', skin: '#dfe3ea', outfit: '#1c1c28', hair: '#151520', fangs: true, pupil: '#b3122e',
    back: () => `<path d="M10 222 L24 120 Q40 150 60 150 L70 222Z M190 222 L176 120 Q160 150 140 150 L130 222Z" fill="#b3122e"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M86 164 L100 222 L114 164Z" fill="#fff"/><path d="M92 170 l8 6 l8 -6 l-8 -4Z" fill="#b3122e"/>`,
    front: u => `<path d="M42 84 C40 40 70 24 100 26 C130 24 160 40 158 84 C150 60 132 46 100 66 C68 46 50 60 42 84Z" fill="url(#${u}h)"/>` };
  A.pirate = { name: 'Le Pirate', skin: '#d9a27c', outfit: '#f4f4f6', hair: '#2c1a12', patch: true,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="#f4f4f6"/>` + [178, 192, 206, 220].map(y => `<path d="M28 ${y} Q100 ${y - 14} 172 ${y}" stroke="#e8384f" stroke-width="7" fill="none"/>`).join(''),
    front: () => `<path d="M40 70 C50 26 150 26 160 70 C130 58 70 58 40 70Z" fill="#e8384f"/><circle cx="70" cy="48" r="3" fill="#fff"/><circle cx="96" cy="42" r="3" fill="#fff"/><circle cx="124" cy="46" r="3" fill="#fff"/><path d="M156 64 q22 4 26 22 q-14 -8 -24 -6Z" fill="#e8384f"/>` +
      `<path d="M50 76 L150 102" stroke="${INK}" stroke-width="3"/><ellipse cx="122" cy="98" rx="14" ry="12" fill="${INK}"/>` +
      `<path d="M58 116 C62 168 138 168 142 116 C130 140 120 136 100 138 C80 136 70 140 58 116Z" fill="#2c1a12"/><path d="M80 124 Q100 116 120 124" stroke="#2c1a12" stroke-width="6" fill="none"/><circle cx="44" cy="118" r="5" fill="none" stroke="#ffc53d" stroke-width="3"/>` };
  A.astronaute = { name: "L'Astronaute", skin: '#f0c8a8', outfit: '#eef1f6', hair: '#6b4a2b',
    back: () => `<circle cx="100" cy="98" r="88" fill="#d6dbe6"/><circle cx="100" cy="98" r="80" fill="#1b2a4a"/>`,
    body: u => `<path d="M14 222 C16 176 54 160 100 160 C146 160 184 176 186 222Z" fill="url(#${u}o)"/><rect x="58" y="186" width="30" height="20" rx="4" fill="#2f7bff"/><circle cx="73" cy="196" r="6" fill="#fff"/><rect x="118" y="186" width="24" height="10" rx="3" fill="#e8384f"/><rect x="118" y="200" width="24" height="6" rx="3" fill="#21b866"/>`,
    front: u => `<path d="M46 72 C52 34 148 34 154 72 C140 56 60 56 46 72Z" fill="url(#${u}h)"/><circle cx="100" cy="98" r="80" fill="#9fd3ff" opacity=".18"/><path d="M48 70 A60 60 0 0 1 112 30" stroke="#fff" stroke-width="7" fill="none" opacity=".55" stroke-linecap="round"/><circle cx="100" cy="98" r="84" fill="none" stroke="#c8ced9" stroke-width="8"/>` };
  A.robot = { name: 'Le Robot', skin: '#9aa7b8', outfit: '#7f8ca0', hair: '#555', eyeWhite: '#7ff3ff', pupil: '#0b3b4a', noBrows: false, brow: '#3a4352', nose: '',
    head: u => `<rect x="38" y="36" width="124" height="118" rx="26" fill="url(#${u}s)" stroke="#5d6879" stroke-width="3"/><rect x="54" y="70" width="92" height="76" rx="14" fill="#1d2633"/><rect x="26" y="80" width="14" height="36" rx="5" fill="#6d7a8d"/><rect x="160" y="80" width="14" height="36" rx="5" fill="#6d7a8d"/><path d="M100 36 V14" stroke="#5d6879" stroke-width="5"/><circle class="blink-led" cx="100" cy="12" r="8" fill="#e8384f"/>` +
      [48, 152].map(x => `<circle cx="${x}" cy="48" r="4" fill="#5d6879"/>`).join(''),
    lips: '#7ff3ff',
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><rect x="70" y="180" width="60" height="30" rx="6" fill="#1d2633"/><circle cx="84" cy="195" r="5" fill="#21b866"/><circle cx="100" cy="195" r="5" fill="#ffc53d"/><circle cx="116" cy="195" r="5" fill="#e8384f"/>` };
  A.sorciere = { name: 'La Sorcière', skin: '#a9d18e', outfit: '#5b2a86', hair: '#1d1424', lashes: true,
    back: u => `<path d="M40 80 C20 140 26 190 50 210 L70 150 Z M160 80 C180 140 174 190 150 210 L130 150Z" fill="url(#${u}h)"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M80 164 L100 186 L120 164" fill="none" stroke="#ffc53d" stroke-width="4"/>`,
    front: u => `<path d="M42 70 C60 50 140 50 158 70 C140 62 60 62 42 70Z" fill="url(#${u}h)"/><path d="M16 66 Q100 44 184 66 Q100 80 16 66Z" fill="#3b1a5a"/><path d="M56 60 L112 -8 Q120 -14 124 -2 L144 60Z" fill="#5b2a86"/><path d="M58 54 Q100 44 142 54 L144 62 Q100 52 56 62Z" fill="#ffc53d"/><circle cx="114" cy="118" r="3.5" fill="#6d9a52"/>` };
  A.viking = { name: 'Le Viking', skin: '#ebbb94', outfit: '#7a5230', hair: '#e2b23c', thickBrows: true,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M24 196 C40 170 70 168 100 172 C130 168 160 170 176 196" stroke="#d9c7a5" stroke-width="16" fill="none"/>`,
    front: u => `<path d="M56 118 C56 178 82 200 100 204 C118 200 144 178 144 118 C130 138 118 136 100 138 C82 136 70 138 56 118Z" fill="url(#${u}h)"/><path d="M84 160 L80 200 M116 160 L120 200" stroke="${sh('#e2b23c', -.35)}" stroke-width="3"/><path d="M76 126 Q100 114 124 126" stroke="url(#${u}h)" stroke-width="9" fill="none" stroke-linecap="round"/>` +
      `<path d="M38 72 C40 24 160 24 162 72Z" fill="#9aa3b2" stroke="#6f7887" stroke-width="3"/><path d="M38 72 H162" stroke="#6f7887" stroke-width="8"/><path d="M42 54 C20 50 10 26 18 8 C26 30 40 36 52 40Z M158 54 C180 50 190 26 182 8 C174 30 160 36 148 40Z" fill="#f4ecd8" stroke="#c9bfa5" stroke-width="2"/>` };
  A.clown = { name: 'Le Clown', skin: '#fff3ea', outfit: '#2f7bff', hair: '#ff7a3d', lips: '#e8384f', nose: `<circle cx="100" cy="112" r="11" fill="#e8384f"/><circle cx="96" cy="108" r="3.5" fill="#fff" opacity=".7"/>`,
    back: u => `<circle cx="38" cy="78" r="24" fill="url(#${u}h)"/><circle cx="28" cy="104" r="20" fill="url(#${u}h)"/><circle cx="162" cy="78" r="24" fill="url(#${u}h)"/><circle cx="172" cy="104" r="20" fill="url(#${u}h)"/>`,
    mid: () => `<path d="M78 80 l7 18 l-7 18 l-7 -18Z M122 80 l7 18 l-7 18 l-7 -18Z" fill="#2f7bff" opacity=".35"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M100 162 L100 222" stroke="#ffc53d" stroke-width="40"/>` + [[100, 186], [100, 210]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="6" fill="#e8384f"/>`).join('') + `<path d="M50 168 Q75 186 100 168 Q125 186 150 168 Q125 158 100 166 Q75 158 50 168Z" fill="#fff"/>`,
    front: () => `<path d="M80 46 L100 4 L120 46Z" fill="#21b866"/><circle cx="100" cy="4" r="7" fill="#ffc53d"/>` };
  A.chef = { name: 'Le Chef', skin: '#f2c19e', outfit: '#ffffff', hair: '#3b2a20',
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="#fafafa" stroke="#e0e0e6" stroke-width="2"/><path d="M76 164 L100 188 L124 164" fill="#e8384f"/>` + [[86, 200], [114, 200], [86, 214], [114, 214]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="4" fill="#cfd3dc"/>`).join(''),
    front: () => `<path d="M48 54 C30 40 34 6 60 10 C66 -8 92 -10 100 6 C110 -10 136 -8 140 10 C166 6 170 40 152 54Z" fill="#fff" stroke="#dfe2ea" stroke-width="3"/><rect x="50" y="44" width="100" height="22" rx="6" fill="#fff" stroke="#dfe2ea" stroke-width="3"/>` +
      `<path d="M100 120 C88 112 70 112 62 124 C58 112 66 106 72 108 C80 104 94 110 100 116 C106 110 120 104 128 108 C134 106 142 112 138 124 C130 112 112 112 100 120Z" fill="#2c1a12"/>` };
  A.cowboy = { name: 'Le Cowboy', skin: '#d8a07a', outfit: '#3d6aa8', hair: '#6b4a2b',
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M70 160 L100 196 L130 160 Q100 170 70 160Z" fill="#e8384f"/><circle cx="82" cy="170" r="2" fill="#fff"/><circle cx="112" cy="172" r="2" fill="#fff"/><path d="M60 200 h20 M120 200 h20" stroke="#2c4d80" stroke-width="3"/>`,
    front: () => `<path d="M6 64 Q30 74 100 72 Q170 74 194 64 Q176 92 100 88 Q24 92 6 64Z" fill="#8b5a2b"/><path d="M48 70 C44 20 70 8 88 22 Q100 30 112 22 C130 8 156 20 152 70Z" fill="#a06a35"/><path d="M50 62 Q100 72 150 62 L151 70 Q100 80 49 70Z" fill="#4a2c14"/>` +
      `<path d="M82 124 C88 118 112 118 118 124 C112 122 88 122 82 124Z" fill="#6b4a2b" stroke="#6b4a2b" stroke-width="4"/>` };
  A.alien = { name: "L'Extraterrestre", skin: '#8fe388', outfit: '#b9c3d6', hair: '#3a8a40', bigEyes: true, noBrows: true, headRx: 66, headRy: 64, nose: '',
    head: u => `<ellipse cx="100" cy="92" rx="66" ry="64" fill="url(#${u}s)"/><ellipse cx="80" cy="56" rx="24" ry="12" fill="#fff" opacity=".2"/>`,
    back: () => `<path d="M70 40 Q56 12 44 6 M130 40 Q144 12 156 6" stroke="#5cbf55" stroke-width="5" fill="none"/><circle cx="44" cy="6" r="9" fill="#ffc53d"/><circle cx="156" cy="6" r="9" fill="#ffc53d"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M100 172 l8 14 l-8 14 l-8 -14Z" fill="#a855f7"/><path d="M40 190 Q100 176 160 190" stroke="#8792a8" stroke-width="3" fill="none"/>` };
  A.rockeur = { name: 'Le Rockeur', skin: '#eec1a0', outfit: '#1f1f26', hair: '#121218',
    back: u => `<path d="M42 110 C40 140 44 150 50 156 L52 110Z M158 110 C160 140 156 150 150 156 L148 110Z" fill="url(#${u}h)"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M84 164 L100 222 L116 164Z" fill="#e8384f"/><path d="M60 172 L84 222 M140 172 L116 222" stroke="#3a3a46" stroke-width="5"/><circle cx="64" cy="196" r="3" fill="#cfd3dc"/><circle cx="136" cy="196" r="3" fill="#cfd3dc"/>`,
    front: u => `<path d="M42 92 C34 40 64 2 118 6 C164 10 176 40 152 52 C176 64 162 86 158 96 C150 62 120 56 88 62 C66 66 52 76 42 92Z" fill="url(#${u}h)"/><path d="M70 30 Q120 4 160 40" stroke="#fff" stroke-width="4" fill="none" opacity=".25"/><path d="M48 96 L50 124 M152 96 L150 124" stroke="#121218" stroke-width="8"/><path d="M152 118 l6 10 l-8 2Z" fill="#ffc53d"/>` };
  A.mamie = { name: 'La Mamie', skin: '#f3cdb5', outfit: '#e78fb3', hair: '#d9dce3', blush: true,
    back: u => `<circle cx="100" cy="30" r="26" fill="url(#${u}h)"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M70 170 Q100 196 130 170" stroke="#fff" stroke-width="0" fill="none"/>` + [0, 1, 2, 3, 4, 5, 6, 7, 8].map(i => `<circle cx="${68 + i * 8}" cy="${172 + Math.sin(i / 8 * Math.PI) * 14}" r="4.5" fill="#fffdf5" stroke="#d9d2c0"/>`).join('') + [196, 212].map(y => `<circle cx="100" cy="${y}" r="3.5" fill="#fff"/>`).join(''),
    front: u => `<path d="M42 96 C36 48 64 30 100 32 C136 30 164 48 158 96 C150 66 130 56 100 62 C70 56 50 66 42 96Z" fill="url(#${u}h)"/><circle cx="78" cy="98" r="17" fill="#cde9ff" opacity=".25" stroke="#b07a3c" stroke-width="3.5"/><circle cx="122" cy="98" r="17" fill="#cde9ff" opacity=".25" stroke="#b07a3c" stroke-width="3.5"/><path d="M95 98 Q100 94 105 98" stroke="#b07a3c" stroke-width="3" fill="none"/>` };
  A.chevalier = { name: 'Le Chevalier', skin: '#ecbf9c', outfit: '#9aa3b2', hair: '#7a4a24',
    back: () => `<path d="M100 2 C120 6 132 20 128 34 C116 22 104 18 100 18Z" fill="#e8384f"/>`,
    body: u => `<path d="M22 222 C24 182 58 162 100 162 C142 162 176 182 178 222Z" fill="url(#${u}o)"/><path d="M80 170 h40 v30 q-20 16 -40 0Z" fill="#2f7bff" stroke="#ffc53d" stroke-width="3"/><path d="M100 176 v22 M90 186 h20" stroke="#ffc53d" stroke-width="4"/>`,
    front: () => `<path d="M38 96 C34 36 66 20 100 20 C134 20 166 36 162 96 L150 96 C150 60 130 48 100 48 C70 48 50 60 50 96Z" fill="#b8c0cc" stroke="#7d8696" stroke-width="3"/><path d="M38 96 L50 96 L50 140 Q44 150 38 140Z M162 96 L150 96 L150 140 Q156 150 162 140Z" fill="#b8c0cc" stroke="#7d8696" stroke-width="3"/><path d="M60 34 Q100 22 140 34" stroke="#fff" stroke-width="4" opacity=".5" fill="none"/>` };
  window.AVATAR_LIST = Object.keys(A);
  // tête seule (sans buste) pour les personnages 3D, et description de leur tenue
  window.AVATAR_HEAD_SVG = (id, e = 'neutre') => build(id, A[id] || A.momie, ['neutre', 'joie', 'triste', 'surpris', 'reflechit'].includes(e) ? e : 'neutre', true);
  window.AVATAR_SPEC = id => { const o = A[id] || A.momie; return { skin: o.skin, outfit: o.outfit, hair: o.hair }; };
  window.AVATAR_NAME = id => (A[id] || A.momie).name;
  window.AVATAR_SVG = (id, e = 'neutre') => build(id, A[id] || A.momie, ['neutre', 'joie', 'triste', 'surpris', 'reflechit'].includes(e) ? e : 'neutre');
})();
