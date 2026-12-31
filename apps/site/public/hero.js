// The hero: one day in one valley, a place for each module. Everything is drawn here, pixel by
// pixel, with no images: the still parts once, as colour numbers, and every frame turns the numbers
// into colours for the hour (LUT), then adds what moves. The order of the page's .day buttons is
// the order of the day.
{
  const hero = document.querySelector('.hero');
  const canvas = hero.querySelector('canvas');
  const ctx = canvas.getContext('2d');
  const buttons = [...hero.querySelectorAll('.day [data-hour]')];
  const shots = [...hero.querySelectorAll('.ph img')];
  const faces = [...hero.querySelectorAll('.wrist img')];
  const play = hero.querySelector('.play');
  const intro = hero.querySelector('.intro');
  const demo = hero.querySelector('.demo');
  const stacked = matchMedia('(max-width: 1000px)');
  const HOURS = buttons.map(b => +b.dataset.hour);
  const TRAVEL = 2.2;
  // The workout is the longest stop: the watch goes through a set, its rest and a timed hold.
  const WORKOUT = 3;
  const stay = i => i === WORKOUT ? 7.8 : 4.3;

  // ---------------------------------------------------------------- Helpers

  const hex = s => [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16));
  const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
  const mix = (a, b, k) => a + (b - a) * k;
  const mix3 = (a, b, k) => [mix(a[0], b[0], k), mix(a[1], b[1], k), mix(a[2], b[2], k)];
  const smooth = (a, b, v) => { const k = clamp((v - a) / (b - a)); return k * k * (3 - 2 * k); };
  const pack = c => (255 << 24 | clamp(c[2], 0, 255) << 16 | clamp(c[1], 0, 255) << 8 | clamp(c[0], 0, 255)) >>> 0;
  const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5].map(v => (v + .5) / 16);
  const dither = (x, y) => BAYER[(y & 3) << 2 | x & 3];
  // The same valley on every visit.
  const hash = (x, y = 0) => { let n = Math.imul(x | 0, 374761393) + Math.imul(y | 0, 668265263) | 0; n = Math.imul(n ^ n >>> 13, 1274126177); return ((n ^ n >>> 16) >>> 0) / 4294967296; };
  const noise = (x, y = 0) => {
    const i = Math.floor(x), j = Math.floor(y), u = smooth(0, 1, x - i), v = smooth(0, 1, y - j);
    return mix(mix(hash(i, j), hash(i + 1, j), u), mix(hash(i, j + 1), hash(i + 1, j + 1), u), v);
  };
  const fractal = (x, y = 0) => noise(x, y) * .55 + noise(x * 2.1, y * 2.1 + 9) * .28 + noise(x * 4.3, y * 4.3 + 31) * .17;

  // ---------------------------------------------------------------- The light of each hour

  // [hour, the sky from its top to the horizon, the light on everything]
  const NIGHT = [['#04050d', '#080b1f', '#101739', '#1d2a58', '#35497c'].map(hex), [.36, .42, .66]];
  const DAY = [
    [0, ...NIGHT], [5.4, ...NIGHT],
    [7, ['#15163a', '#3a2a5c', '#8c4468', '#ef8263', '#ffd09a'].map(hex), [1, .76, .7]],
    [9.5, ['#12305a', '#1b4a7a', '#2f6f9f', '#7fb2c4', '#ffe0b0'].map(hex), [1, .94, .84]],
    [12.5, ['#113c6b', '#185486', '#2878ab', '#6fb4d2', '#d8f0ea'].map(hex), [1, 1, .97]],
    [17.5, ['#1a2148', '#42346a', '#8e4b6c', '#ea8748', '#ffd27a'].map(hex), [1.04, .8, .56]],
    [19.5, ['#0f0c20', '#2c173a', '#722745', '#e2521f', '#ffb04a'].map(hex), [.8, .5, .45]],
    [21.4, ['#07071a', '#0f102d', '#201c47', '#43295a', '#8a4560'].map(hex), [.36, .34, .52]],
    [22.8, ...NIGHT], [24, ...NIGHT],
  ];
  const STOPS = [0, .42, .7, .9, 1];
  const SKY = 48;

  // Everything that is not sky: its colour at noon, how much of the horizon's haze is over it, and
  // the side it faces (-1 the morning sun, 1 the evening one).
  const MATS = [];
  const mat = (color, haze = 0, side = 0) => MATS.push({ c: hex(color), haze, side }) + SKY;
  const FAR = [mat('#8d96b8', .5, -1), mat('#7d86aa', .5, 1), mat('#f4f2f5', .3, -1), mat('#dfe2ee', .3, 1)];
  const NEAR = [mat('#5b6a92', .24, -1), mat('#4d5b83', .24, 1), mat('#f0eef4', .16, -1), mat('#d3d8ea', .16, 1)];
  const WOODS = [mat('#4a7466', .24), mat('#3c6257', .24), mat('#2f544a', .16), mat('#26483f', .1)];
  const GRASS = [mat('#8fae4e'), mat('#76994a'), mat('#5c8244'), mat('#44693c'), mat('#305234')];
  const PINE = [mat('#4f8152', 0, -1), mat('#467a50', 0, 1), mat('#2d5a41'), mat('#1e4334')];
  const PATH = [mat('#d9b07a'), mat('#c0935f')];
  const FLOWER = [mat('#ffd9a8'), mat('#ff9a5a'), mat('#f2a0c8')];
  const LAMP = mat('#5d6f86');
  const END = mat('#0d0d0c');
  const INKS = Object.fromEntries(Object.entries({
    h: '#43291c', s: '#eeb083', S: '#c98760', o: '#ff7a1a', O: '#cf5a10', p: '#33436c', q: '#243152', w: '#f5efe4', k: '#1d1815',
    W: '#a9683c', D: '#6f4127', L: '#cf9560', r: '#b34a34', R: '#83321f', c: '#efd9b4', C: '#c9a882', y: '#f6c445', Y: '#c99524',
    b: '#8cc8ff', n: '#f2a0c8', t: '#7ee0c6', T: '#43a890', e: '#ff6b7d', m: '#a2a7b3', M: '#6b707d', v: '#a78bfa', V: '#7a5fd0', g: '#5c9a4c', G: '#8a8a86', d: '#4f4f4d',
  }).map(([k, c]) => [k, mat(c)]));
  INKS.x = LAMP;

  const lut = new Uint32Array(SKY + 1 + MATS.length);
  let light, lamps;
  const colours = hour => {
    const h = hour % 24;
    const at = DAY.findLastIndex(d => d[0] <= h);
    const [a, b] = [DAY[at], DAY[at + 1]];
    const k = (h - a[0]) / (b[0] - a[0]);
    const sky = a[1].map((c, i) => mix3(c, b[1][i], k));
    light = mix3(a[2], b[2], k);
    lamps = 1 - smooth(6.6, 7.6, h) + smooth(17.8, 19.4, h);
    for (let i = 0; i < SKY; i++) {
      const v = i / (SKY - 1), s = Math.min(3, STOPS.findLastIndex(p => p <= v));
      lut[i + 1] = pack(mix3(sky[s], sky[s + 1], (v - STOPS[s]) / (STOPS[s + 1] - STOPS[s])));
    }
    const sun = clamp((h - 13) / 6, -1, 1) * (1 - lamps * .8);
    MATS.forEach(({ c, haze, side }, i) => {
      const lit = side ? 1 + side * sun * .3 : 1;
      lut[i + SKY + 1] = pack(mix3(c.map((v, j) => v * light[j] * lit), mix3(sky[2], sky[3], .55), haze));
    });
    lut[END] = pack(hex('#0d0d0c'));
    lut[LAMP] = pack(mix3(hex('#5d6f86').map((v, j) => v * light[j]), hex('#ffc766'), lamps));
  };

  // ---------------------------------------------------------------- What stays still

  const FH = 130; // rows of the foreground, from the bottom
  let W, H, WORLD, horizon, narrow, gap, back, front, image, out, stars, dust, places;

  const build = () => {
    const box = hero.getBoundingClientRect();
    const dpr = devicePixelRatio || 1;
    const scale = Math.max(1, Math.round(clamp(Math.min(innerHeight / 300, box.width / 190), 2, 4) * dpr)) / dpr;
    W = Math.ceil(box.width / scale);
    // Stacked, the valley ends under the words, and the phone comes after it.
    narrow = stacked.matches;
    H = Math.ceil((narrow ? intro.getBoundingClientRect().bottom - box.top : box.height) / scale);
    // Where the sun and the moon show: between the words and the day.
    gap = narrow ? W * .62 : (demo.getBoundingClientRect().left - box.left) / scale - 20;
    canvas.width = W;
    canvas.height = H;
    canvas.style.width = `${W * scale}px`;
    canvas.style.height = `${H * scale}px`;
    // A narrow window sees part of the valley and follows the person through it.
    WORLD = Math.max(W, 470);
    horizon = H - 62;
    image = ctx.createImageData(W, H);
    out = new Uint32Array(image.data.buffer);
    behind();
    foreground();
  };

  const behind = () => {
    back = new Uint8Array(W * (horizon + 1));
    const cx = W * .55;
    for (let y = 0; y <= horizon; y++) for (let x = 0; x < W; x++) {
      // The glow is round the sun's place, so the sky behind the title stays deep.
      const v = (y / horizon) ** 1.15 - .26 * ((x - cx) / (W * .55)) ** 2;
      back[y * W + x] = 1 + clamp(Math.floor(v * (SKY - 1) + dither(x, y)), 0, SKY - 1);
    }
    const range = (mats, height, seed, step, snow) => {
      const ridge = x => {
        const n = fractal(x / step + seed), away = Math.abs(x / W - .55) * 2;
        // Lower on the left, where the words are.
        return height * (.28 + (narrow ? .3 : x < cx ? .34 : .72) * smooth(.05, .85, away)) * (.45 + n * 1.05);
      };
      for (let x = 0; x < W; x++) {
        const top = ridge(x);
        for (let d = 0; d < top; d++) {
          const y = Math.round(horizon - top + d);
          if (y < 0) continue;
          // Faces run down from the ridge at a slant: which way the ridge leans above decides the side.
          const lean = x + (hash(Math.floor(d / 3), seed) - .5) * 3;
          const west = ridge(lean - d * .55 + 2) > ridge(lean - d * .55 - 2);
          const white = height - (horizon - y) < snow * (1 + 1.1 * noise(x / 5, seed)) - (west ? 0 : 3);
          back[y * W + x] = mats[(white ? 2 : 0) + (west ? 0 : 1)];
        }
      }
    };
    range(FAR, 78, 3.7, 34, 34);
    range(NEAR, 56, 21.3, 23, 13);
    // Woods down to the water: rows of small pointed trees.
    WOODS.forEach((m, row) => {
      const line = x => 5 + (3 - row) * 4.5 * (.35 + smooth(.1, .8, Math.abs(x / W - .56) * 2)) + noise(x / 26, row * 7) * 6 - row;
      for (let t = -4; t < W + 4; t += 2 + Math.floor(hash(t, row) * 3)) {
        const tall = 5 + hash(t, row + 40) * 6;
        const top = line(t) + tall * .7;
        for (let d = 0; d < top; d++) {
          const half = Math.min(3, d * .4 + (d & 1) * .4);
          for (let x = Math.ceil(t - half); x <= t + half; x++) {
            const y = Math.round(horizon - top + d);
            if (x >= 0 && x < W && y >= 0) back[y * W + x] = m;
          }
        }
      }
    });
    stars = [];
    for (let i = 0; i < W * horizon / 150; i++) {
      stars.push({ x: Math.floor(hash(i, 1) * W), y: Math.floor(hash(i, 2) * horizon * .95), size: hash(i, 3), beat: hash(i, 4) * 6.3 });
    }
    // The Milky Way, a band of dust across the sky.
    dust = [];
    for (let y = 0; y < horizon * .9; y++) for (let x = 0; x < W; x++) {
      const off = Math.abs(x - W * .78 + (y - horizon * .1) * .9) / (W * .16);
      const v = (1 - off) * (fractal(x / 26, y / 26) * 1.7 - .35);
      if (v > .08 && v * .8 > dither(x, y) * .8) dust.push(y * W + x, v);
    }
  };

  const foreground = () => {
    front = new Uint8Array(WORLD * FH);
    const set = (x, y, m) => {
      x = Math.round(x); y = Math.round(y) - (H - FH);
      if (x >= 0 && x < WORLD && y >= 0 && y < FH) front[y * WORLD + x] = m;
    };
    const rect = (x, y, w, h, m) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) set(x + i, y + j, m); };
    const I = INKS;
    const at = f => Math.round(WORLD * f);
    const base = H - 24;
    const shore = at(.845);
    const ground = x => H - 41 + Math.sin(x / 31) * 1.6 + noise(x / 9) * 2.4 + smooth(shore - 8, shore + 26, x) * 27;
    for (let x = 0; x < WORLD; x++) {
      const top = Math.round(ground(x));
      const path = base + 5 + Math.sin(x / 24) * 1.5;
      for (let y = top; y < H; y++) {
        const depth = (y - top) / 34, n = fractal(x / 7, y / 3.2);
        let m = GRASS[clamp(Math.floor((depth * 2.6 + n * 2.6 - .7) + dither(x, y) * .8), 0, 4)];
        if (y - top < 1) m = GRASS[hash(x, 5) > .4 ? 0 : 1];
        const wide = 2.6 + noise(x / 6, 3) * 1.4;
        if (x < shore + 4 && Math.abs(y - path) < wide) m = PATH[noise(x / 3, y) > .55 ? 1 : 0];
        // The last rows go into the page's own black.
        if ((y - (H - 9)) / 8 > dither(x, y)) m = END;
        set(x, y, m);
      }
      if (hash(x, 8) > .55) set(x, top - 1, GRASS[1]);
      if (hash(x, 9) > .93 && x < shore) set(x, top + 4 + hash(x, 10) * 8, FLOWER[Math.floor(hash(x, 11) * 3)]);
    }
    const tree = (x, foot, tall) => {
      rect(x - 1, foot - 4, 2, 4, I.D);
      for (let d = 0; d < tall; d++) {
        const y = foot - 3 - tall + d;
        const half = d / tall * tall * .27 + (d % 5) * .55 - .6;
        for (let i = -Math.round(half); i <= half; i++) {
          if (Math.abs(i) > half - 1 && hash(x + i, y) > .6) continue;
          const rim = d % 5 > 2 || hash(x + i, y + 3) > .62;
          set(x + i, y, rim ? (i < 0 ? PINE[0] : PINE[1]) : hash(x + i, y + 9) > .45 ? PINE[2] : PINE[3]);
        }
      }
    };
    const bush = (x, y, r) => {
      for (let j = -r; j <= r; j++) for (let i = -r * 1.5; i <= r * 1.5; i++) {
        if ((i / 1.5) ** 2 + j * j > r * r * (.72 + hash(x + i, y + j) * .4)) continue;
        const v = (j + r) / (2 * r) + hash(x + i, j + 60) * .55;
        if (y + j < H - 9 || (y + j - H + 9) / 8 < dither(x + i | 0, y + j)) set(x + i, y + j, v < .45 ? GRASS[2] : v < .85 ? PINE[2] : PINE[3]);
      }
    };

    // The woods behind the house, and one between places.
    [[.012, 46], [.036, 34], [.128, 30], [.255, 25], [.405, 28], [.418, 20], [.505, 24], [.655, 27], [.668, 19]].forEach(([f, tall]) => tree(at(f), base - 8 + hash(tall) * 3, tall));

    // Health: home, and the night's sleep.
    const hx = at(.082);
    rect(hx - 16, base - 17, 32, 17, I.c);
    for (let y = 0; y < 17; y += 4) rect(hx - 16, base - 14 + y, 32, 1, I.C);
    rect(hx - 16, base - 1, 32, 2, I.G);
    rect(hx + 8, base - 36, 5, 10, I.G);
    rect(hx + 7, base - 37, 7, 2, I.d);
    for (let d = 0; d < 15; d++) {
      const half = 7 + d * .95;
      for (let i = -Math.round(half); i <= half; i++) set(hx + i, base - 31 + d, d === 14 || (d % 3 === 2 && hash(i, d) > .25) ? I.R : I.r);
    }
    const pane = (x, y) => { rect(x - 1, y - 1, 8, 8, I.D); rect(x, y, 6, 6, I.x); rect(x, y + 3, 6, 1, I.D); set(x + 3, y + 1, I.D); set(x + 3, y + 2, I.D); set(x + 3, y + 4, I.D); set(x + 3, y + 5, I.D); };
    pane(hx - 13, base - 12);
    pane(hx + 7, base - 12);
    rect(hx - 4, base - 12, 8, 12, I.D);
    rect(hx - 3, base - 11, 6, 11, I.o);
    set(hx + 1, base - 6, I.w);

    // Tasks: the board, with its columns.
    const tx = at(.2);
    rect(tx - 13, base - 22, 2, 23, I.D);
    rect(tx + 11, base - 22, 2, 23, I.D);
    rect(tx - 15, base - 25, 30, 2, I.R);
    rect(tx - 14, base - 26, 28, 1, I.r);
    rect(tx - 12, base - 22, 24, 15, I.L);
    rect(tx - 11, base - 21, 22, 13, I.w);
    [[-10, 0, 'b'], [-10, 4, 'o'], [-10, 8, 'b'], [-3, 0, 'n'], [-3, 4, 'y'], [4, 0, 't']].forEach(([x, y, c]) => rect(tx + x, base - 20 + y, 6, 3, I[c]));

    // Meals: a table under a parasol, beside the vegetables.
    const mx = at(.325);
    for (let d = 0; d < 7; d++) {
      const half = Math.sqrt(1 - ((6 - d) / 7.2) ** 2) * 15;
      for (let i = -Math.round(half); i <= half; i++) set(mx + i, base - 29 + d, Math.floor((i / half + 1) * 3) & 1 ? I.y : I.w);
    }
    rect(mx, base - 31, 1, 31, I.D);
    rect(mx - 11, base - 10, 23, 2, I.L);
    rect(mx - 11, base - 8, 23, 1, I.D);
    rect(mx - 9, base - 7, 2, 7, I.D);
    rect(mx + 8, base - 7, 2, 7, I.D);
    rect(mx + 3, base - 14, 6, 4, I.r);
    rect(mx + 2, base - 14, 8, 1, I.R);
    rect(mx - 8, base - 11, 5, 1, I.w);
    for (let r = 0; r < 2; r++) for (let i = 0; i < 6; i++) {
      const vx = mx + 18 + i * 3, vy = base - 4 + r * 4;
      rect(vx - 1, vy + 1, 3, 1, I.D);
      set(vx, vy, I.g); set(vx, vy - 1, I.g); set(vx - 1, vy - 1, I.g); set(vx + 1, vy - 2, I.g);
      if (r) set(vx + 1, vy, I.e);
    }

    // Workout: the rack and its mat.
    const wx = at(.462);
    rect(wx - 13, base, 27, 2, I.d);
    for (const s of [-10, 9]) { rect(wx + s, base - 19, 2, 19, I.M); rect(wx + s - 1, base - 1, 4, 1, I.M); }
    rect(wx - 10, base - 20, 21, 1, I.M);
    rect(wx + 17, base - 5, 3, 5, I.o); rect(wx + 20, base - 3, 4, 1, I.m); rect(wx + 24, base - 5, 3, 5, I.o);

    // Network: a fire, and room round it.
    const fx = at(.592);
    rect(fx - 20, base - 3, 13, 3, I.W); rect(fx - 20, base - 1, 13, 1, I.D); rect(fx - 21, base - 3, 2, 3, I.L);
    rect(fx + 9, base - 3, 13, 3, I.W); rect(fx + 9, base - 1, 13, 1, I.D); rect(fx + 21, base - 3, 2, 3, I.L);
    rect(fx - 5, base + 1, 11, 1, I.G);
    [-6, -3, 3, 6].forEach(i => rect(fx + i, base, 2, 2, I.G));
    rect(fx - 4, base - 1, 9, 1, I.D); rect(fx - 2, base - 2, 6, 1, I.W);

    // Lists: a film outside.
    const lx = at(.74);
    rect(lx - 17, base - 30, 2, 31, I.D);
    rect(lx + 16, base - 30, 2, 31, I.D);
    rect(lx - 18, base - 31, 37, 23, I.k);
    rect(lx - 16, base - 29, 33, 19, I.G);
    rect(lx - 9, base - 1, 18, 1, I.W); rect(lx - 7, base, 1, 2, I.D); rect(lx + 6, base, 1, 2, I.D);

    // Mind: the end of the jetty.
    const dock = shore + 2, deck = base - 3;
    const end = Math.min(WORLD - 3, dock + 46);
    for (let x = dock + 3; x < end; x += 11) rect(x, deck + 2, 2, 11, I.D);
    rect(dock - 8, deck, end - dock + 8, 2, I.L);
    for (let x = dock - 8; x < end; x += 4) rect(x, deck, 1, 2, I.W);
    rect(dock - 8, deck + 2, end - dock + 8, 1, I.D);

    tree(WORLD - 5, H - 8, 40);
    bush(at(.004), H - 9, 9); bush(at(.036), H - 6, 6); bush(at(.27), H - 5, 4); bush(at(.665), H - 5, 5); bush(at(.985), H - 7, 9); bush(at(.94), H - 4, 5);

    places = { base, deck, hx, tx, mx, wx, fx, lx, chimney: hx + 10, stand: [hx, tx + 17, mx - 6, wx, fx - 13, lx, end - 11] };
  };

  // ---------------------------------------------------------------- What moves

  const HEAD = ['.hhhh..', 'hhhhhh.', 'hhhsss.', 'hhsksk.', '.hssss.', '..sss..'];
  const BODY = ['.oooo..', 'ooooo..', 'oOooo..', 'oOooo..', 'sOooos.'];
  const STAND = [...HEAD, ...BODY, '.pppp..', '.qqpp..', '.qqpp..', '.qqpp..', '.ww.ww.'];
  const WALK = [
    [...HEAD, ...BODY, '.pppp..', '.qqppp.', 'qq..pp.', 'qq...pp', 'ww...ww'],
    [...HEAD, ...BODY, '.pppp..', '.qpp...', '.qpp...', '..pp...', '..www..'],
  ];
  const REACH = [...HEAD, '.oooo.s', 'ooooooo', '.oooo..', '.oooo..', '.oooo..', ...STAND.slice(11)];
  const WAVE = [...HEAD.slice(0, 4), '.hsssss', '..sss.o', '.oooooo', ...STAND.slice(7)];
  const SIT = [...HEAD, '.oooo..', '.ooooo.', '.oOooss', '.oOoo..', '.qpppp.', '.qqqpp.', '....pp.', '....ww.'];
  const AWAY = ['.hhhh..', 'hhhhhh.', 'hhhhhh.', 'hhhhhh.', '.hhhh..', '..ss...', '.oooo..', 'oooooo.', 'oooooo.', 'oOooOo.', '.pppp..'];
  const LOTUS = ['...hhhh...', '..hhhhhh..', '..hssssh..', '..hssssh..', '...ssss...', '....ss....', '..oooooo..', '.oooooooo.', '.oOooooOo.', '.oO.oo.Oo.', 'ssOooooOss', '.pppsspppp', 'pppqqqqppp'];
  const UP = ['..hhhh..', '..hhhhh.', '..hsssk.', '..ssss..', 's..ss..s', 'oooooooo', '.oooooo.', '..oooo..', '..oooo..', '..pppp..', '..pppp..', '..pp.pp.', '..ss.ss.', '..ss.ss.', '..ww.ww.'];
  const DOWN = ['..hhhh..', '..hhhhh.', '..hsssk.', '..ssss..', 's..ss..s', 'oooooooo', '.oooooo.', '..oooo..', '.pppppp.', 'pp.pp.pp', 'ss....ss', 'ww....ww'];
  const dress = (map, o, O, h = 'h') => map.map(r => r.replace(/[oOh]/g, c => ({ o, O, h })[c]));
  const FRIENDS = [dress(SIT, 't', 'T', 'k'), dress(SIT, 'v', 'V', 'D')];

  let cam = 0, now = 3;
  const put = (x, y, c) => { x = Math.round(x); y = Math.round(y); if (x >= 0 && x < W && y >= 0 && y < H) out[y * W + x] = c; };
  const add = (i, r, g, b) => {
    const c = out[i];
    out[i] = (255 << 24 | Math.min(255, (c >> 16 & 255) + b) << 16 | Math.min(255, (c >> 8 & 255) + g) << 8 | Math.min(255, (c & 255) + r)) >>> 0;
  };
  const draw = (map, x, foot, { flip = false, solid = 1 } = {}) => {
    const wide = map[0].length;
    map.forEach((row, j) => {
      for (let i = 0; i < wide; i++) {
        const c = row[flip ? wide - 1 - i : i];
        const px = Math.round(x) - (wide >> 1) + i, py = Math.round(foot) - map.length + j;
        if (c !== '.' && solid > dither(px, py)) put(px - cam, py, lut[INKS[c]]);
      }
    });
  };
  const box = (x, y, w, h, c) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) put(x + i - cam, y + j, c); };
  const glow = (x, y, r, colour, power) => {
    x = Math.round(x) - cam; y = Math.round(y);
    if (power <= .01) return;
    for (let j = Math.max(-r, -y); j <= r && y + j < H - 9; j++) for (let i = Math.max(-r, -x); i <= r && x + i < W; i++) {
      const v = 1 - Math.hypot(i, j * 1.25) / r;
      if (v <= 0) continue;
      // Steps, not a smooth fade: this is pixel art.
      const k = Math.floor(v * 5 + dither(x + i, y + j)) / 5 * power;
      if (k > 0) add((y + j) * W + x + i, colour[0] * k, colour[1] * k, colour[2] * k);
    }
  };
  const isSky = i => back[i] <= SKY;
  const inSky = (x, y, c) => { x = Math.round(x); y = Math.round(y); if (x >= 0 && x < W && y >= 0 && y < horizon && isSky(y * W + x)) out[y * W + x] = c; };

  const heavens = hour => {
    const h = hour % 24;
    const night = clamp(1 - smooth(5.2, 6.6, h) + smooth(19.6, 22, h));
    if (night > 0) {
      for (let i = 0; i < dust.length; i += 2) if (isSky(dust[i])) add(dust[i], 46 * dust[i + 1] * night, 34 * dust[i + 1] * night, 62 * dust[i + 1] * night);
      for (const s of stars) {
        const i = s.y * W + s.x;
        const v = night * (.35 + .65 * s.size) * (.72 + .28 * Math.sin(now * 1.7 + s.beat)) * 215;
        if (!isSky(i)) continue;
        add(i, v, v * .95, v);
        if (s.size > .965 && s.x > 0 && s.x < W - 1 && s.y > 0) for (const n of [i - 1, i + 1, i - W, i + W]) add(n, v * .3, v * .32, v * .45);
      }
    }
    const arc = narrow ? 34 : horizon * .74;
    const disc = (part, r, colour, halo, power, crescent) => {
      if (part < 0 || part > 1) return;
      const x = Math.round(gap + (part - .5) * 12), y = Math.round(horizon + 3 - Math.sin(part * Math.PI) * arc);
      const reach = r * 5;
      for (let j = -reach; j <= reach; j++) for (let i = -reach; i <= reach; i++) {
        const px = x + i, py = y + j, d = Math.hypot(i, j);
        if (px < 0 || px >= W || py < 0 || py >= horizon || d > reach || !isSky(py * W + px)) continue;
        const k = (1 - d / reach) ** 2 * power;
        const step = Math.floor(k * 9 + dither(px, py)) / 9;
        add(py * W + px, halo[0] * step, halo[1] * step, halo[2] * step);
        if (d <= r && !(crescent && Math.hypot(i - r * .55, j + r * .3) < r * .92)) out[py * W + px] = colour;
      }
    };
    const low = 1 - Math.sin(clamp((h - 6.2) / 14, 0, 1) * Math.PI);
    disc((h - 6.2) / 14, 10, pack(mix3([255, 250, 226], [255, 214, 140], low)), [255, mix(200, 120, low), mix(140, 50, low)], .8);
    disc((((h + 24 - 19.8) % 24) / 9.4), 8, pack([244, 238, 220]), [120, 130, 190], .45 * night, true);
    // Clouds, lit by the horizon.
    const top = lut[SKY - 1], under = lut[Math.round(SKY * .8)];
    for (let c = 0; c < 7; c++) {
      const wide = 24 + hash(c, 70) * 44, tall = 2 + hash(c, 71) * 4;
      const x = ((hash(c, 72) * (W + 160) + now * (.7 + hash(c, 73))) % (W + 160)) - 80;
      const y = horizon - 24 - hash(c, 74) * (narrow ? 8 : Math.min(horizon * .42, 90));
      for (let j = -tall; j <= tall; j++) for (let i = -wide; i <= wide; i++) {
        const v = 1 - (i / wide) ** 2 - (j / tall) ** 2 - fractal((i + c * 90) / 9, j / 2.4) * .95 + .12;
        // Not behind the words: a cloud there reads as a line through them.
        if (v > dither(i & 3, j & 3) * .35 + (narrow ? 0 : 1 - smooth(gap, gap + 10, x + i))) inSky(x + i, y + j, j < 0 ? top : under);
      }
    }
    // Birds while it is light.
    if (night < .1) for (let b = 0; b < 5; b++) {
      const x = (now * 9 + b * 8 + (b & 1) * 5) % (W + 60) - 30, y = horizon - (narrow ? 34 : 62) + Math.abs(b - 2) * 5 + Math.sin(now + b) * 2, up = Math.sin(now * 7 + b) > 0 ? -1 : 0;
      for (const [i, j] of [[-2, up], [-1, 0], [0, 0], [1, 0], [2, up]]) if ((i || up) && (narrow || x > gap)) inSky(x + i, y + j, lut[INKS.k]);
    }
  };

  const lake = () => {
    const cool = light.map((v, j) => v * [4, 16, 30][j]);
    for (let y = horizon; y < H; y++) {
      const d = y - horizon, from = Math.max(0, Math.round(horizon - 1 - d * 1.5));
      const sway = Math.round(Math.sin(d * 1.1 - now * 1.6) * (.6 + d * .07) + Math.sin(d * .43 + now * .9) * d * .05);
      for (let x = 0; x < W; x++) {
        const c = out[from * W + clamp(x + sway, 0, W - 1)];
        // Short glints that come and go along each row.
        const wave = noise((x + d * 13) / (4 + d * .35), d * 3.1 + Math.floor(now * 2.5) * .21);
        const k = wave > .78 ? 1.12 : wave < .2 ? .6 : .76;
        out[y * W + x] = pack([(c & 255) * k + cool[0], (c >> 8 & 255) * k + cool[1], (c >> 16 & 255) * k + cool[2]]);
      }
    }
  };

  const film = (hour, on) => {
    const { lx, base } = places;
    if (on < .02) return;
    const scene = Math.floor(now / 2.4) % 3, sky = [[242, 160, 200], [255, 168, 88], [110, 190, 225]][scene], land = [[110, 52, 110], [120, 42, 34], [26, 70, 104]][scene];
    for (let j = 0; j < 19; j++) for (let i = 0; i < 33; i++) {
      const x = lx - 16 + i, y = base - 29 + j;
      const hill = 12 - noise((i + now * 5) / 7, scene * 5) * 6;
      let c = Math.hypot(i - 22, j - 6) < 3.4 ? [255, 244, 214] : mix3(sky, [255, 255, 255], (18 - j) / 60);
      if (j > hill) c = land;
      if (j < 2 || j > 16) c = [16, 12, 14];
      if (on > dither(x, y)) put(x - cam, y, pack(c));
    }
    glow(lx, base - 12, 38, sky, .3 * on * (.9 + .1 * Math.sin(now * 9)));
  };

  const fire = on => {
    const { fx, base } = places;
    if (on < .02) return;
    const flick = Math.floor(now * 9);
    for (let i = -4; i <= 4; i++) {
      const tall = (10 - i * i * .55) * (.6 + hash(i, flick) * .55) * on;
      for (let j = 0; j < tall; j++) {
        const v = j / tall + Math.abs(i) * .09;
        put(fx + i - cam + (j > 5 ? Math.round(Math.sin(now * 8 + j)) : 0), base - 2 - j, pack(v < .35 ? [255, 244, 190] : v < .65 ? [255, 190, 70] : [255, 106, 26]));
      }
    }
    for (let s = 0; s < 6; s++) {
      const life = (now * .5 + hash(s, 90)) % 1;
      put(fx - cam + Math.sin(life * 7 + s) * 4, base - 10 - life * 26, pack([255, 170 - life * 90, 60]));
    }
    glow(fx, base - 4, 44, [255, 120, 40], .5 * on * (.88 + .12 * hash(flick, 3)));
  };

  const puffs = (x, y, colour, n, rise) => {
    for (let s = 0; s < n; s++) {
      const life = (now * .22 + s / n) % 1, r = 1 + life * 2.6;
      for (let j = -r; j <= r; j++) for (let i = -r; i <= r; i++) {
        const px = Math.round(x + Math.sin(life * 5 + s) * 2 + life * 7 + i), py = Math.round(y - life * rise + j);
        if (i * i + j * j <= r * r && (1 - life) * .75 > dither(px, py)) put(px - cam, py, colour);
      }
    }
  };

  // ---------------------------------------------------------------- The day

  // Where the day is: from one place and hour to the next.
  let stop = 0, clock = TRAVEL, from = { hour: HOURS[0], x: 0 }, hour = HOURS[0];

  const person = () => {
    const { base, deck, stand, wx } = places;
    const to = stand[stop];
    const k = clamp(clock / TRAVEL);
    // Back to the start of the path is too far to walk: the person is gone from one and there in the other.
    const jump = Math.abs(to - from.x) > WORLD * .3 || to < from.x;
    const x = jump ? (k < .5 ? from.x : to) : mix(from.x, to, k * k * (3 - 2 * k));
    const solid = jump ? Math.abs(k * 2 - 1) : 1;
    const ramp = smooth(stand[6] - 40, stand[6] - 28, x);
    const foot = mix(base + 5, deck, ramp);
    cam = Math.round(clamp(x - W * .5, 0, WORLD - W));
    const act = () => {
      if (!jump && k < 1) return draw(WALK[Math.floor(clock * 7) & 1], x, foot);
      const at = jump && k < .5 ? -1 : stop;
      const beat = now * 1.1 % 2;
      switch (at) {
        case 0: return draw(beat < 1 ? WAVE : STAND, x, foot, { solid });
        case 1: return draw(beat < 1.3 ? REACH : STAND, x, foot, { flip: true, solid });
        case 2: return draw(SIT, x, base + 2, { solid });
        case 3: {
          const down = now * .55 % 1 > .5, y = base - (down ? 7 : 10);
          draw(down ? DOWN : UP, wx, base, { solid });
          if (solid < .5) return;
          box(wx - 13, y, 27, 1, lut[INKS.m]);
          for (const s of [-13, 11]) { box(wx + s, y - 4, 2, 9, lut[INKS.o]); box(wx + s + (s < 0 ? -1 : 2), y - 2, 1, 5, lut[INKS.O]); }
          return;
        }
        case 4: return draw(SIT, x, base + 1, { solid });
        case 5: return draw(AWAY, x, base, { solid });
        case 6: {
          // Four seconds in, four out: the exercise on the phone.
          const breath = .5 - .5 * Math.cos(now * Math.PI / 4);
          glow(x, foot - 7, Math.round(13 + breath * 14), [255, 150, 70], (.34 + breath * .34) * solid);
          draw(LOTUS, x, foot - (breath > .5 ? 1 : 0), { solid });
          return glow(x, foot - 7, 11, [255, 150, 70], .3 * solid);
        }
        default: return draw(STAND, x, foot, { solid });
      }
    };
    return act;
  };

  const frame = () => {
    const { base, fx, mx, chimney, hx } = places;
    const h = hour % 24;
    colours(hour);
    const act = person();
    for (let i = 0; i < W * horizon; i++) out[i] = lut[back[i]];
    heavens(hour);
    // Darker towards the words, in steps.
    if (!narrow) for (let x = 0; x < gap; x++) {
      const v = .62 * (1 - smooth(.5, 1, x / gap)) * 8;
      for (let y = 0; y < horizon; y++) {
        const k = 1 - Math.floor(v * smooth(.1, .62, y / horizon) + dither(x, y)) / 8, i = y * W + x, c = out[i];
        if (k < 1) out[i] = (255 << 24 | (c >> 16 & 255) * k << 16 | (c >> 8 & 255) * k << 8 | (c & 255) * k) >>> 0;
      }
    }
    // The neighbours' lights, across the water.
    if (lamps > .3) for (let i = 0; i < 9; i++) if (hash(i, 50) < lamps) put(W * (.4 + hash(i, 51) * .34), horizon - 2 - hash(i, 52) * 4, pack([255, 205, 120]));
    lake();
    for (let y = 0; y < FH; y++) {
      const row = (H - FH + y) * W, src = y * WORLD + cam;
      for (let x = 0; x < W; x++) { const c = front[src + x]; if (c) out[row + x] = lut[c]; }
    }
    if (h > 6 && h < 11) puffs(chimney, base - 39, lut[INKS.w], 5, 26);
    if (h > 11.5 && h < 15) puffs(mx + 6, base - 16, lut[INKS.w], 3, 9);
    film(hour, smooth(20, 21.2, h) * (1 - smooth(22.9, 23.6, h)));
    const evening = smooth(17.9, 19.2, h) * (1 - smooth(22.2, 23, h));
    if (evening > 0) {
      draw(FRIENDS[0], fx + 12, base + 1, { flip: true, solid: evening });
      draw(FRIENDS[1], fx + 21, base + 1, { flip: true, solid: evening });
    }
    act();
    fire(evening);
    if (lamps > .05) for (const s of [-10, 10]) glow(hx + s, base - 9, 17, [255, 160, 70], .32 * lamps);
    // Fireflies once it is dark.
    const dark = smooth(19.8, 21.4, h) + 1 - smooth(5, 6.4, h);
    if (dark > .1) for (let i = 0; i < 26; i++) {
      const on = Math.sin(now * 1.3 + hash(i, 60) * 9);
      if (on < .2) continue;
      const x = hash(i, 61) * WORLD + Math.sin(now * .5 + i) * 6 - cam, y = H - 14 - hash(i, 62) * 30 + Math.sin(now * .8 + i * 2) * 3;
      put(x, y, pack([225, 235, 120]));
    }
    ctx.putImageData(image, 0, 0);
  };

  const show = i => {
    stop = i;
    buttons.forEach((b, n) => b.setAttribute('aria-pressed', n === i));
    shots.forEach((s, n) => s.classList.toggle('on', n === i));
  };
  // The workout on the wrist: waiting before it, step by step during it, finished after it.
  const wrist = () => {
    const on = stop < WORKOUT ? 0 : stop > WORKOUT ? 4 : 1 + clamp(Math.floor((clock - TRAVEL) / 2.6), 0, 2);
    faces.forEach((f, n) => f.classList.toggle('on', n === on));
  };
  const go = i => {
    from = { hour: hour % 24, x: places.stand[stop] };
    clock = 0;
    show(i);
    if (!running) { clock = TRAVEL; tick(0); }
  };
  const tick = dt => {
    now += dt;
    clock += dt;
    if (clock > TRAVEL + stay(stop)) return go((stop + 1) % HOURS.length);
    const to = HOURS[stop] + (HOURS[stop] < from.hour ? 24 : 0);
    hour = mix(from.hour, to, smooth(0, TRAVEL, clock));
    hero.style.setProperty('--done', clamp(clock / (TRAVEL + stay(stop))));
    wrist();
    frame();
  };

  const still = matchMedia('(prefers-reduced-motion: reduce)');
  let wanted = !still.matches, seen = true, running = false, last = 0;
  const loop = t => {
    if (!running) return;
    requestAnimationFrame(loop);
    // Fifteen frames a second: the look of the thing, and kind to a battery.
    if (t - last < 62) return;
    tick(Math.min(.2, (t - last) / 1000));
    last = t;
  };
  const run = () => {
    const should = wanted && seen && !document.hidden;
    if (should && !running) { running = true; last = performance.now(); requestAnimationFrame(loop); }
    running = should;
    hero.classList.toggle('paused', !wanted);
    play.setAttribute('aria-label', wanted ? 'Pause the day' : 'Play the day');
  };
  buttons.forEach((b, i) => b.addEventListener('click', () => go(i)));
  play.addEventListener('click', () => { wanted = !wanted; run(); });
  still.addEventListener('change', () => { wanted = !still.matches; run(); });
  document.addEventListener('visibilitychange', run);
  new IntersectionObserver(([e]) => { seen = e.isIntersecting; run(); }).observe(hero);
  let size = '';
  new ResizeObserver(() => {
    const next = `${hero.clientWidth} ${hero.clientHeight} ${devicePixelRatio}`;
    if (next === size) return;
    size = next;
    build();
    tick(0);
  }).observe(hero);
  build();
  show(0);
  tick(0);
  run();
}
