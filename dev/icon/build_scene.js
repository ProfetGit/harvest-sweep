// Harvest Sweep icon scene (Blockbench, free format): a 2x2 wheat plot, a diamond hoe sweeps right to left,
// the stalks topple, drops fly forward, seedlings sprout and regrow. 60 fps loop.
//   eval(readFileSync(this file)); window.HSW = HSW; HSW.loadTextures()    // then, in a later call:
//   HSW.build(); HSW.animate(); HSW.camera(); HSW.render(0, HSW.N - 1)
var HSW = (function () {
  const fs = require('fs');
  const DIR = window.HS_ICON_DIR;   // set by render.sh / bb.sh
  const TEX = DIR + 'sprites/';
  const FPS = 60, DT = 1 / FPS, LEN = 2.5, N = Math.round(LEN * FPS);
  const RAD = Math.PI / 180;
  const CAM_TARGET = [0, 16, 0], CAM_POS = [0, 60, 104];
  const PITCH = -Math.atan2(CAM_POS[1] - CAM_TARGET[1], CAM_POS[2] - CAM_TARGET[2]) * 180 / Math.PI;
  const O = new THREE.Vector3(...CAM_TARGET);
  const q = t => Math.round(t * FPS) / FPS;
  const Z_ITEM = 44, Z_CHIP = 40;
  const H = 11, STUB = 4, TALL = 16;
  const worldToScreen = w => new THREE.Vector3(...w).sub(O).applyEuler(new THREE.Euler(-PITCH * RAD, 0, 0)).add(O);
  const plotToWorld = a => new THREE.Vector3(...a).applyEuler(new THREE.Euler(0, 45 * RAD, 0));

  // cut order: right, back, front, left (screen)
  const BLOCKS = [[8, 8], [8, -8], [-8, 8], [-8, -8]];
    const REGROW = [1.70, 1.75, 1.79, 1.84];
  const SLOT = [[15, -1], [0, -4], [-4, -4], [-15, -1]];

  const tex = {};
  const NAMES = ['farm_top', 'farm_left', 'farm_right', 'wheat', 'wheat_dim', 'seedling', 'wheat_item', 'seed_item', 'fx_spark', 'chips'];
  function loadTextures() {
    Texture.all.slice().forEach(t => t.remove(true));
    for (const n of NAMES) {
      const url = 'data:image/png;base64,' + fs.readFileSync(TEX + n + '.png').toString('base64');
      tex[n] = new Texture({ name: n + '.png' }).fromDataURL(url).add(false);
    }
    return NAMES.join(',');
  }
  function ensureTex() { if (!Object.keys(tex).length) Texture.all.forEach(t => { tex[t.name.replace('.png', '')] = t; }); }
  function pixels(name) {
    const img = tex[name].img;
    const cv = document.createElement('canvas');
    cv.width = img.naturalWidth; cv.height = img.naturalHeight;
    const ctx = cv.getContext('2d'); ctx.drawImage(img, 0, 0);
    const d = ctx.getImageData(0, 0, cv.width, cv.height).data, out = [];
    for (let y = 0; y < cv.height; y++) for (let x = 0; x < cv.width; x++) if (d[(y * cv.width + x) * 4 + 3] > 127) out.push([x, y]);
    return out;
  }
  const G = {};
  function group(name, origin, parent, rotation) {
    const g = new Group({ name, origin, rotation: rotation || [0, 0, 0] });
    g.addTo(parent); g.init(); G[name] = g;
    return g;
  }
  const FACES = ['north', 'south', 'east', 'west', 'up', 'down'];
  function cube(name, from, to, parent, faceTex) {
    const c = new Cube({ name, from, to, box_uv: false });
    c.addTo(parent); c.init();
    for (const f of FACES) {
      const spec = faceTex[f] || faceTex.all;
      if (spec) c.faces[f].extend({ texture: tex[spec[0]].uuid, uv: spec[1] });
      else c.faces[f].extend({ texture: null });
    }
    return c;
  }
  function extrude(prefix, texName, pivotPx, at, s, parent) {
    for (const [x, y] of pixels(texName)) {
      const x0 = at[0] + (x - pivotPx[0]) * s, y0 = at[1] + (pivotPx[1] - y - 1) * s;
      cube(prefix, [x0, y0, at[2] - s / 2], [x0 + s, y0 + s, at[2] + s / 2], parent, { all: [texName, [x, y, x + 1, y + 1]] });
    }
  }
  // the vanilla "#" crop: four planes; texture rows v0..v1 span heights y0..y1
  function crop(parent, cx, cz, y0, y1, v0, v1, bright, dim) {
    [-4.2, 4.2].forEach((o, i) => {
      const uv = i ? [16, v0, 0, v1] : [0, v0, 16, v1], ruv = [uv[2], v0, uv[0], v1];
      cube('cz', [cx - 8, y0, cz + o], [cx + 8, y1, cz + o], parent, { south: [dim, uv], north: [dim, ruv] });
      cube('cx', [cx + o, y0, cz - 8], [cx + o, y1, cz + 8], parent, { west: [bright, ruv], east: [bright, uv] });
    });
  }

  const CHIPS = 3;

  // the hoe itself is painted by hoe.py; this scene only keys its swing and exports it (pose.json)
  // the front end of its blade, relative to the hand: sideways toward the leading side, and up along the stick
  const HEAD = [-9, 17.25];

  // ---- the swing: the hoe turns about the hand (phi, ccw from straight up) in a plane leaned back by tau ----
  const SWEEP0 = 0.52, SWEEP1 = 0.66;
  // t, hand x, hand y, phi, tau, bend (deg at the blade end: how far the head lags or overshoots), stretch (along the stick)
  // a cartoon swing: small dip the wrong way, fast cock back, coiled hold, a whip of a few frames with a rubber
  // handle, overshoot, boing, snap back. It turns from the hand; the hand only drifts to keep the arc in frame.
  const REST = [7.6, 18.6, -45, 0, 0, 1];
  const POSE = [
    [0.00, ...REST], [0.16, ...REST],
    [0.21, 8.04, 18.21, -34, 0, -9, 0.95],
    [0.32, 2.92, 13.51, -86, 22, 20, 0.90],
    [0.38, 4.07, 11.88, -76, 26, -9, 0.87], [0.45, 3.43, 12.57, -80, 26, 4, 0.86], [SWEEP0, 3.04, 12.53, -83, 26, 8, 0.85],
    [0.553, 3.3, 11.66, -57, 30, -30, 1.04], [0.587, 9.62, 13.43, -2, 34, -40, 1.10], [0.62, 9.17, 11.35, 40, 32, -24, 1.08],
    [SWEEP1, 10.08, 3.87, 61, 31, 20, 0.94], [0.73, 9.5, 11.04, 40, 28, -15, 1.04], [0.81, 8.62, 6.83, 55, 28, 9, 0.98],
    [0.89, 8.45, 9.69, 46, 26, -4, 1.0], [0.97, 8.14, 8.72, 51, 26, 0, 1.0],
    [1.04, 8.44, 8.08, 58, 27, -8, 0.95],
    [1.15, 6.35, 17.18, -22, 12, 24, 1.0], [1.22, 7.48, 17.6, -62, 4, 4, 1.0], [1.30, 7.8, 18.39, -33, 0, -11, 0.97],
    [1.38, 7.4, 18.69, -50, 0, 6, 1.0], [1.46, 7.67, 18.57, -43, 0, -2, 1.0], [1.54, ...REST], [LEN, ...REST],
  ];
  // monotone cubic through the keys: smooth passes between them, a stop only where a value turns round
  const SLOPE = POSE.map((k, i) => k.slice(1).map((v, j) => {
    if (i === 0 || i === POSE.length - 1) return 0;
    const h0 = k[0] - POSE[i - 1][0], h1 = POSE[i + 1][0] - k[0];
    const d0 = (v - POSE[i - 1][j + 1]) / h0, d1 = (POSE[i + 1][j + 1] - v) / h1;
    if (d0 * d1 <= 0) return 0;
    const w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
    return (w0 + w1) / (w0 / d0 + w1 / d1);
  }));
  function hoePose(t) {
    let i = 0;
    while (i < POSE.length - 2 && POSE[i + 1][0] <= t) i++;
    const a = POSE[i], b = POSE[i + 1], h = b[0] - a[0];
    const u = Math.max(0, Math.min(1, (t - a[0]) / h)), u2 = u * u, u3 = u2 * u;
    const out = [1, 2, 3, 4, 5, 6].map(j => (2 * u3 - 3 * u2 + 1) * a[j] + (u3 - 2 * u2 + u) * h * SLOPE[i][j - 1]
      + (-2 * u3 + 3 * u2) * b[j] + (u3 - u2) * h * SLOPE[i + 1][j - 1]);
    // shiver while coiled
    if (t > 0.40 && t < SWEEP0) out[2] += 2.6 * Math.sin((t - 0.40) * 15 * 2 * Math.PI) * Math.min(1, (t - 0.40) / 0.04);
    return out;
  }
  // when the blade passes screen x
  function bladeAt(x) {
    const p = HEAD, R = Math.hypot(p[0], p[1]), lead = Math.atan2(-p[0], p[1]) / RAD;
    for (let t = SWEEP0; t < SWEEP1; t += 0.002) {
      const [hx, , phi, , bend] = hoePose(t);
      if (hx - R * Math.sin((phi + bend + lead) * RAD) <= x) return q(t);
    }
    return SWEEP1;
  }
  const CUT_X = [11, 1, -7, -15];

  function layout() {
    const tops = BLOCKS.map(b => worldToScreen(plotToWorld([b[0], H + 9, b[1]]).toArray()));
    const base = worldToScreen([0, 0, 0]);
    return { tops, base };
  }

  function build() {
    ensureTex();
    Animation.all.slice().forEach(a => a.remove(false));
    Outliner.root.slice().forEach(n => n.remove(false));
    for (const k in G) delete G[k];
    const plot = group('plot', [0, 0, 0], undefined, [0, 45, 0]);
    BLOCKS.forEach(([cx, cz], i) => {
      const blk = group('blk_' + i, [cx, 0, cz], plot);
      cube('farm_' + i, [cx - 8, 0, cz - 8], [cx + 8, H, cz + 8], blk, {
        up: ['farm_top', [0, 0, 16, 16]], west: ['farm_left', [0, 16 - H, 16, 16]], south: ['farm_right', [0, 16 - H, 16, 16]],
        north: ['farm_right', [0, 16 - H, 16, 16]], east: ['farm_left', [0, 16 - H, 16, 16]], down: ['farm_right', [0, 0, 16, 16]],
      });
      const full = group('crop_' + i, [cx, H, cz], blk);
      crop(full, cx, cz, H, H + TALL, 0, 16, 'wheat', 'wheat_dim');
      const stub = group('stub_' + i, [cx, H, cz], blk);
      crop(stub, cx, cz, H, H + STUB, 16 - STUB, 16, 'wheat', 'wheat_dim');
      const seed = group('seed_' + i, [cx, H, cz], blk);
      crop(seed, cx, cz, H, H + TALL, 0, 16, 'seedling', 'seedling');
      const pv = [cx, H + STUB, cz];
      const fall = group('fall_' + i, pv, blk);
      const un = group('unroll_' + i, pv, fall, [0, -45, 0]);
      const tip = group('tip_' + i, pv, un);
      const re = group('reroll_' + i, pv, tip, [0, 45, 0]);
      crop(re, cx, cz, H + STUB, H + TALL, 0, 16 - STUB, 'wheat', 'wheat_dim');
    });

    const screen = group('screen', O.toArray(), undefined, [PITCH, 0, 0]);
    const L = layout();
    BLOCKS.forEach((b, i) => {
      const s = [SLOT[i][0], L.base.y + SLOT[i][1]];
      const item = group('item_' + i, [s[0], s[1], Z_ITEM + i], screen);
      const name = 'wheat_item';
      const px = 0.85, ih = 15 * px;
      const spin = group('spin_' + i, [s[0], s[1] + ih / 2, Z_ITEM + i], item);
      if (i !== 2) extrude(name, name, [8, 15], [s[0], s[1], Z_ITEM + i], px, spin);
      const c = L.tops[i];
      for (let k = 0; k < CHIPS; k++) {
        const d = group(`chip_${i}_${k}`, [c.x, c.y, Z_CHIP + k * 0.3], screen);
        const h = [1.5, 1.2, 1.0, 1.3, 0.9][k], u = (k % 4) * 8, v = k > 2 ? 8 : 0;
        cube('chip', [c.x - h, c.y - h, Z_CHIP + k * 0.3 - h], [c.x + h, c.y + h, Z_CHIP + k * 0.3 + h], d, { all: ['chips', [u % 16, v, (u % 16) + 6, v + 6]] });
      }
      const pl = group('pling_' + i, [s[0], s[1] + 8, 52], screen);
      cube('pl', [s[0] - 5, s[1] + 3, 52], [s[0] + 5, s[1] + 13, 52], pl, { south: ['fx_spark', [0, 0, 16, 16]] });
      const gl = group('grow_' + i, [c.x, c.y + 6, 50], screen);
      cube('gl', [c.x - 4.5, c.y + 1.5, 50], [c.x + 4.5, c.y + 10.5, 50], gl, { south: ['fx_spark', [0, 0, 16, 16]] });
    });
    Canvas.updateAll();
    return Outliner.elements.length;
  }

  let A = null;
  function K(g, ch, t, v, interp) {
    const [x, y, z] = typeof v === 'number' ? [v, v, v] : v;
    A.getBoneAnimator(g).addKeyframe({ channel: ch, time: q(t), interpolation: interp || 'linear', data_points: [{ x, y, z }] });
  }
  const track = (g, ch, keys, interp) => keys.forEach(([t, v, i]) => K(g, ch, t, v, i || interp));

  function animate() {
    ensureTex();
    if (!Object.keys(G).length) Group.all.forEach(g => { G[g.name] = g; });
    Animation.all.slice().forEach(a => a.remove(false));
    A = new Animation({ name: 'icon_loop', length: LEN, loop: 'loop', snapping: FPS }).add(false);
    A.select();
    const L = layout();
    const CUT = CUT_X.map(bladeAt).reduce((a, c) => a.concat(q(Math.max(c, a.length ? a[a.length - 1] + DT : c))), []), PICK = CUT.map((c, i) => c + 0.65 + 0.035 * i);

    BLOCKS.forEach((b, i) => {
      const c = CUT[i], r = REGROW[i], blk = G['blk_' + i];
      track(blk, 'scale', [[0, 1], [c - 0.02, 1], [c + 0.035, [1.17, 0.74, 1.17]], [c + 0.10, [0.9, 1.15, 0.9]], [c + 0.17, [1.05, 0.95, 1.05]], [c + 0.24, 1],
        [r, 1], [r + 0.04, [1.12, 0.82, 1.12]], [r + 0.12, [0.92, 1.12, 0.92]], [r + 0.2, [1.03, 0.97, 1.03]], [r + 0.27, 1], [LEN, 1]]);
      // full crop: ducks while the hoe is cocked, gone at the cut, grows back with a boing
      track(G['crop_' + i], 'scale', [[0, 1], [0.24, 1], [0.34, [1.08, 0.86, 1.08]], [0.46, [1.1, 0.83, 1.1]], [c - 0.02, [1.1, 0.83, 1.1], 'step'],
        [c, 0, 'step'], [r, [0.7, 0.3, 0.7], 'linear'], [r + 0.09, [0.88, 1.38, 0.88]], [r + 0.17, [1.14, 0.76, 1.14]], [r + 0.25, [0.93, 1.12, 0.93]],
        [r + 0.33, [1.03, 0.96, 1.03]], [r + 0.4, 1], [LEN, 1]]);
      track(G['stub_' + i], 'scale', [[0, 0, 'step'], [c, 1, 'step'], [r, 0, 'step'], [LEN, 0, 'step']]);
      const s0 = c + 0.38;
      track(G['seed_' + i], 'scale', [[0, 0, 'step'], [s0, [1.1, 0.05, 1.1], 'linear'], [s0 + 0.09, [0.82, 1.5, 0.82]], [s0 + 0.17, [1.2, 0.72, 1.2]],
        [s0 + 0.26, [0.96, 1.06, 0.96]], [s0 + 0.32, 1], [r - 0.07, 1], [r - 0.02, [1.2, 0.65, 1.2], 'step'], [r, 0, 'step'], [LEN, 0, 'step']]);
      // the cut piece: shoots off stretched, tumbles, shrinks away
      track(G['fall_' + i], 'scale', [[0, 0, 'step'], [c, [0.75, 1.35, 0.75], 'linear'], [c + 0.07, [1.08, 0.92, 1.08]], [c + 0.13, 0.9], [c + 0.21, 0.6], [c + 0.28, 0, 'step'], [LEN, 0, 'step']]);
      const far = i === 3 ? 0.8 : 1;
      track(G['tip_' + i], 'position', [[0, [0, 0, 0], 'step'], [c, [0, 0, 0], 'catmullrom'], [c + 0.07, [0, 3, 0], 'catmullrom'],
        [c + 0.15, [-1 * far, 4, 0], 'catmullrom'], [c + 0.22, [-1.5 * far, 3, 0], 'catmullrom'], [c + 0.28, [-2 * far, 1, 0], 'catmullrom']]);
      track(G['tip_' + i], 'rotation', [[0, [0, 0, 0], 'step'], [c, [0, 0, 0], 'linear'], [c + 0.06, [0, 0, 40]], [c + 0.14, [0, 0, 100]],
        [c + 0.21, [0, 0, 145]], [c + 0.28, [0, 0, 175]]]);

      const top = L.tops[i];
      for (let k = 0; k < CHIPS; k++) {
        const g = G[`chip_${i}_${k}`];
        const ang = [135, 108, 72, 165, 40][k] + i * 7, sp = [70, 100, 90, 44, 56][k], grav = 480;
        const vx = Math.cos(ang * RAD) * sp, vy = Math.sin(ang * RAD) * sp;
        const n = 22, pos = [[0, [0, 0, 0], 'step']], rot = [];
        for (let f = 0; f <= n; f++) {
          const t = f * DT;
          pos.push([c + t, [vx * t, vy * t - grav * t * t / 2, 0], 'linear']);
          rot.push([c + t, [f * 15, f * 10, f * (k % 2 ? 20 : -20)]]);
        }
        track(g, 'position', pos);
        track(g, 'rotation', rot);
        track(g, 'scale', [[0, 0, 'step'], [c, 1.25, 'linear'], [c + 0.22, 1], [c + 0.36, 0, 'step'], [LEN, 0, 'step']]);
      }

      // drop: arc from the cut to its slot, two bounces, then it flies to the player
      const s = [SLOT[i][0], L.base.y + SLOT[i][1]], it = G['item_' + i], spin = G['spin_' + i];
      const start = [top.x - s[0], top.y - 4 - s[1]], t0 = c + 0.02, n = 21, Tf = n * DT;
      const Hh = [8, 10, 8, 7][i], dy = -start[1];
      const gF = Math.pow((Math.sqrt(2 * Hh) + Math.sqrt(2 * Math.max(0, Hh - dy))) / Tf, 2), vy = Math.sqrt(2 * gF * Hh), vx = -start[0] / Tf;
      const pos = [[0, [start[0], start[1], 0], 'step']], rot = [[0, [0, 0, 0], 'step']];
      for (let f = 0; f <= n; f++) {
        const t = f * DT;
        pos.push([t0 + t, [start[0] + vx * t, start[1] + vy * t - gF * t * t / 2, 0], 'linear']);
        rot.push([t0 + t, [0, 0, (vx > 0 ? -1 : 1) * 360 * (1 - f / n)], 'linear']);
      }
      let tb = t0 + Tf;
      const sc = [[0, 0, 'step'], [t0, 0.5, 'linear'], [t0 + 0.07, 1.45], [t0 + 0.14, 1.05], [tb - 0.04, [0.8, 1.28, 1]], [tb, [1.5, 0.55, 1]]];
      [[5, 11]].forEach(([h, m], j) => {
        for (let f = 1; f <= m; f++) { const u = f / m; pos.push([tb + f * DT, [0, 4 * h * u * (1 - u), 0], 'linear']); }
        sc.push([tb + m * DT * 0.45, j ? [0.95, 1.06, 1] : [0.82, 1.24, 1]]);
        tb += m * DT;
        sc.push([tb, j ? [1.1, 0.9, 1] : [1.3, 0.72, 1]]);
      });
      sc.push([tb + 0.06, 1]);
      const u = PICK[i];
      if (tb + 0.06 > u) throw new Error('drop ' + i + ' lands after its pickup: ' + tb);
      pos.push([u - 0.05, [0, 0, 0], 'linear'], [u + 0.06, [0, 8, 0]], [u + 0.12, [0, 0, 0]], [u + 0.16, [0, -4, 0]]);
      sc.push([u - 0.05, 1], [u - 0.01, [1.3, 0.7, 1]], [u + 0.06, [0.85, 1.35, 1]], [u + 0.12, 0.75], [u + 0.16, 0, 'step'], [LEN, 0, 'step']);
      if (i !== 2) { track(it, 'position', pos); track(it, 'scale', sc); track(spin, 'rotation', rot); }
      const pk = i === 2 ? 0 : 0.85;
      track(G['pling_' + i], 'scale', [[0, 0, 'step'], [u + 0.10, 0.3 * pk, 'linear'], [u + 0.17, pk], [u + 0.24, 0.6 * pk], [u + 0.30, 0, 'step'], [LEN, 0, 'step']]);
      const gk = i === 1 || i === 3 ? 0.8 : 0;
      track(G['grow_' + i], 'scale', [[0, 0, 'step'], [r + 0.08, 0.3 * gk, 'linear'], [r + 0.16, gk], [r + 0.23, 0.6 * gk], [r + 0.29, 0, 'step'], [LEN, 0, 'step']]);
    });
    Animator.preview();
    return 'animated; cuts at ' + CUT.join(' ');
  }

  function camera(zoom, panx, pany) {
    const p = Preview.selected;
    p.setProjectionMode(true);
    const pan = [panx === undefined ? 7 : panx, pany === undefined ? 4 : pany, 0];
    const pos = CAM_POS.map((v, i) => v + pan[i]), tgt = CAM_TARGET.map((v, i) => v + pan[i]);
    p.camera.position.set(...pos);
    p.controls.target.set(...tgt);
    p.camera.lookAt(...tgt);
    p.camera.zoom = zoom || HSW_ZOOM.v; p.camera.updateProjectionMatrix();
    p.controls.update();
  }
  const HSW_ZOOM = { v: 0.5 };
  function setTime(t) { Timeline.setTime(t); Animator.preview(); }
  function render(first, last, res, dir) {
    res = res || 2400;
    dir = dir || DIR + 'frames/';
    if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
    const shot = f => new Promise(done => {
      setTime(f * DT);
      Screencam.advancedScreenshot(Preview.selected, { angle_preset: 'view', resolution: [res, res], anti_aliasing: 'none', shading: false }, url => {
        fs.writeFileSync(dir + 'frame_' + String(f).padStart(3, '0') + '.png', Buffer.from(url.split(',')[1], 'base64'));
        done();
      });
    });
    return (async () => { for (let f = first; f <= last; f++) await shot(f); return `rendered ${first}..${last}`; })();
  }
  // the swing for the compositor, 4 samples per frame, in screen units; target = what the camera centres on
  function swing(path) {
    const target = worldToScreen([7, 20, 0]), poses = [];
    for (let k = 0; k <= N * 4; k++) poses.push(hoePose(k * DT / 4).map(v => Math.round(v * 1000) / 1000));
    fs.writeFileSync(path || DIR + 'pose.json', JSON.stringify({ frames: N, target: [target.x, target.y], sweep: [SWEEP0, SWEEP1], samplesPerSecond: FPS * 4, poses }));
    return 'poses ' + poses.length;
  }
  function scaleSweep() {
    const bad = [];
    for (let f = 0; f <= N; f++) {
      setTime(f * DT);
      Group.all.forEach(g => { const s = g.mesh.scale; if (s.x < -1e-6 || s.y < -1e-6 || s.z < -1e-6) bad.push(g.name + '@' + f); });
    }
    return bad.length ? bad.slice(0, 20).join(',') : 'no negative scale';
  }
  return { FPS, DT, LEN, N, DIR, G, tex, ZOOM: HSW_ZOOM, swing, loadTextures, build, animate, camera, render, setTime, scaleSweep };
})();
