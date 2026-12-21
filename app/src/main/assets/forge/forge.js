(function () {
  const canvas = document.getElementById('reactor');
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    if (window.ForgeBridge && window.ForgeBridge.onWebGLFailed) {
      window.ForgeBridge.onWebGLFailed();
    }
    return;
  }

  let dpr = Math.min(window.devicePixelRatio || 1, 2);
  let w = 1, h = 1;
  let rafId = null;
  let paused = false;
  let disposed = false;
  let startTime = performance.now();
  let lastStage = -1;
  let kickEnergy = 0;
  let revealActive = false;
  let revealStart = 0;
  let revealNotified = false;
  let failedMode = false;
  let dragX = 0, dragY = 0;
  let tiltX = 0, tiltY = 0;
  let lastPointer = null;

  const theme = {
    background: '#06050E',
    backgroundTop: '#15113A',
    accent: '#FFB547',
    accentSecondary: '#FF8A3D',
    lotus: '#FF6FAE',
    lagoon: '#3FE0D0',
    text: '#EEE9FF',
    surface: '#17143A',
    reducedMotion: false
  };

  let state = {
    stageIndex: 0,
    progress: 0.05,
    sections: [],
    log: [],
    phase: 'BUILDING'
  };

  const GLYPHS = ['{','}','<','>','/','=',';','(',')','0','1','#','$','*','&','%'];
  const STAGES = ['Ignite','Blueprint','Style','Sections','Motion','Polish'];
  const particles = Array.from({ length: 240 }, (_, i) => ({
    angle: (i / 240) * Math.PI * 2 * 6,
    radius: 0.25 + (i % 17) * 0.045,
    z: (Math.sin(i * 1.9) * 0.5),
    speed: 0.35 + (i % 7) * 0.08,
    glyph: GLYPHS[i % GLYPHS.length],
    colorIdx: i % 3
  }));

  const ripples = [];
  const beams = Array.from({ length: 14 }, (_, i) => ({
    angle: (i / 14) * Math.PI * 2,
    phase: i * 0.7
  }));

  function resize() {
    w = Math.max(1, window.innerWidth);
    h = Math.max(1, window.innerHeight);
    canvas.width = Math.floor(w * dpr);
    canvas.height = Math.floor(h * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  window.addEventListener('resize', resize);
  resize();

  window.addEventListener('pointerdown', (e) => {
    lastPointer = { x: e.clientX, y: e.clientY };
  });
  window.addEventListener('pointermove', (e) => {
    if (!lastPointer) return;
    dragX = Math.max(-1, Math.min(1, dragX + (e.clientX - lastPointer.x) / 180));
    dragY = Math.max(-1, Math.min(1, dragY + (e.clientY - lastPointer.y) / 180));
    lastPointer = { x: e.clientX, y: e.clientY };
  });
  window.addEventListener('pointerup', () => { lastPointer = null; });
  window.addEventListener('deviceorientation', (e) => {
    if (theme.reducedMotion) return;
    if (typeof e.gamma === 'number') tiltX = Math.max(-1, Math.min(1, e.gamma / 40));
    if (typeof e.beta === 'number') tiltY = Math.max(-1, Math.min(1, (e.beta - 35) / 40));
  });
  document.addEventListener('visibilitychange', () => {
    paused = document.hidden;
    if (!paused && !disposed && !rafId) loop();
  });

  function hexToRgba(hex, alpha) {
    const clean = (hex || '#FFB547').replace('#', '');
    const r = parseInt(clean.substring(0, 2), 16) || 255;
    const g = parseInt(clean.substring(2, 4), 16) || 181;
    const b = parseInt(clean.substring(4, 6), 16) || 71;
    return `rgba(${r},${g},${b},${alpha})`;
  }

  function renderFrame(now) {
    const t = theme.reducedMotion ? 1.2 : (now - startTime) * 0.001;
    const flyIn = theme.reducedMotion ? 1 : Math.min(1, t / 1.8);
    const easeFly = 1 - Math.pow(1 - flyIn, 3);
    kickEnergy *= 0.92;
    dragX *= 0.96; dragY *= 0.96;

    const cx = w * 0.5 + (dragX * 26 + tiltX * 14);
    const cy = h * 0.44 + (dragY * 18 + tiltY * 10);
    const minDim = Math.min(w, h);
    const shake = kickEnergy * (theme.reducedMotion ? 0 : Math.sin(t * 50) * 4);

    // Reveal zoom
    let revealP = 0;
    if (revealActive) {
      revealP = Math.min(1, (now - revealStart) / 1450);
      if (revealP >= 1 && !revealNotified) {
        revealNotified = true;
        if (window.ForgeBridge && window.ForgeBridge.onRevealFinished) {
          window.ForgeBridge.onRevealFinished();
        }
      }
    }

    // 1. Deep indigo nebula backdrop
    const bg = ctx.createLinearGradient(0, 0, 0, h);
    bg.addColorStop(0, theme.backgroundTop);
    bg.addColorStop(1, theme.background);
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, w, h);

    // Soft nebula bloom
    const neb = ctx.createRadialGradient(cx, cy, 10, cx, cy, minDim * 0.72);
    neb.addColorStop(0, hexToRgba(failedMode ? '#FF7A85' : theme.lotus, 0.16 + kickEnergy * 0.18));
    neb.addColorStop(0.45, hexToRgba(theme.lagoon, 0.10));
    neb.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = neb;
    ctx.fillRect(0, 0, w, h);

    ctx.save();
    ctx.translate(shake, shake * 0.5);

    // 2. Perspective floor grid with expanding ripples
    const horizonY = cy + minDim * 0.25;
    ctx.strokeStyle = hexToRgba(theme.lagoon, 0.16);
    ctx.lineWidth = 1;
    for (let i = -8; i <= 8; i++) {
      ctx.beginPath();
      ctx.moveTo(cx + i * 24, horizonY);
      ctx.lineTo(cx + i * minDim * 0.24, h + 40);
      ctx.stroke();
    }
    for (let r = 0; r < 9; r++) {
      const f = ((r / 9) + (t * 0.12)) % 1;
      const y = horizonY + Math.pow(f, 2.2) * (h - horizonY + 20);
      ctx.beginPath();
      ctx.strokeStyle = hexToRgba(theme.lagoon, 0.06 + f * 0.18);
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
    }
    for (let i = ripples.length - 1; i >= 0; i--) {
      const rp = ripples[i];
      rp.r += 4.2;
      rp.a *= 0.96;
      if (rp.a < 0.02) { ripples.splice(i, 1); continue; }
      ctx.beginPath();
      ctx.strokeStyle = hexToRgba(theme.accent, rp.a);
      ctx.lineWidth = 2;
      ctx.ellipse(cx, cy + minDim * 0.28, rp.r * 1.4, rp.r * 0.34, 0, 0, Math.PI * 2);
      ctx.stroke();
    }

    // 3. Stage node ring & energy arc
    const ringR = minDim * 0.36 * (0.72 + easeFly * 0.28) * (1 + revealP * 0.45);
    ctx.beginPath();
    ctx.strokeStyle = hexToRgba(theme.text, 0.14);
    ctx.lineWidth = 1.5;
    ctx.ellipse(cx, cy, ringR, ringR * 0.42, -0.14, 0, Math.PI * 2);
    ctx.stroke();

    const activeArc = Math.max(0.05, state.progress) * Math.PI * 2;
    ctx.beginPath();
    ctx.strokeStyle = theme.accent;
    ctx.lineWidth = 2.8;
    ctx.ellipse(cx, cy, ringR, ringR * 0.42, -0.14, -Math.PI * 0.5, -Math.PI * 0.5 + activeArc);
    ctx.stroke();

    STAGES.forEach((label, idx) => {
      const a = -Math.PI * 0.5 + (idx / 6) * Math.PI * 2;
      const nx = cx + Math.cos(a) * ringR;
      const ny = cy + Math.sin(a) * ringR * 0.42;
      const active = idx <= state.stageIndex;
      ctx.beginPath();
      ctx.fillStyle = active ? theme.accent : hexToRgba(theme.text, 0.26);
      ctx.arc(nx, ny, active ? 5.5 : 3.5, 0, Math.PI * 2);
      ctx.fill();
      if (active) {
        ctx.fillStyle = hexToRgba(theme.accent, 0.28);
        ctx.beginPath();
        ctx.arc(nx, ny, 12, 0, Math.PI * 2);
        ctx.fill();
      }
    });

    // 4. Pooled data beams into the core
    beams.forEach((b) => {
      const ang = b.angle + t * 0.25;
      const outer = ringR * (0.95 + 0.15 * Math.sin(t * 2 + b.phase));
      const inner = minDim * 0.11;
      const x1 = cx + Math.cos(ang) * outer;
      const y1 = cy + Math.sin(ang) * outer * 0.42;
      const x2 = cx + Math.cos(ang) * inner;
      const y2 = cy + Math.sin(ang) * inner * 0.42;
      const grad = ctx.createLinearGradient(x1, y1, x2, y2);
      grad.addColorStop(0, 'rgba(0,0,0,0)');
      grad.addColorStop(1, hexToRgba(theme.lagoon, 0.26 + kickEnergy * 0.35));
      ctx.strokeStyle = grad;
      ctx.lineWidth = 1.4;
      ctx.beginPath();
      ctx.moveTo(x1, y1);
      ctx.lineTo(x2, y2);
      ctx.stroke();
    });

    // 5. Floating glass slabs representing generated sections
    const slabCount = Math.min(10, Math.max(1, state.sections.length || (state.stageIndex >= 1 ? 3 : 1)));
    for (let i = 0; i < slabCount; i++) {
      const angle = (i / Math.max(3, slabCount)) * Math.PI * 2 + t * 0.22;
      const drift = failedMode ? (i % 2 === 0 ? -42 : 42) : 0;
      const sx = cx + Math.cos(angle) * ringR * 0.72 + drift;
      const sy = cy + Math.sin(angle) * ringR * 0.26 - 14 + Math.sin(t * 1.4 + i) * 6;
      const sw = 58 + (i === 0 ? 18 : 0);
      const sh = 40 + (i === 0 ? 10 : 0);
      const scale = (0.72 + 0.35 * ((Math.sin(angle) + 1) * 0.5)) * (1 + revealP * 1.8);
      ctx.save();
      ctx.translate(sx, sy);
      ctx.scale(scale, scale);
      ctx.fillStyle = hexToRgba(theme.surface, 0.72);
      ctx.strokeStyle = i === 0 ? hexToRgba(theme.accent, 0.8) : hexToRgba(theme.text, 0.34);
      ctx.lineWidth = 1.2;
      ctx.beginPath();
      ctx.roundRect(-sw / 2, -sh / 2, sw, sh, 8);
      ctx.fill();
      ctx.stroke();
      // Browser dots on primary slab
      if (i === 0) {
        [theme.lotus, theme.accent, theme.lagoon].forEach((dc, d) => {
          ctx.fillStyle = dc;
          ctx.beginPath();
          ctx.arc(-sw / 2 + 10 + d * 7, -sh / 2 + 9, 2.2, 0, Math.PI * 2);
          ctx.fill();
        });
      }
      // Faux content bars after Styling stage
      if (state.stageIndex >= 2) {
        ctx.fillStyle = hexToRgba(theme.text, 0.45);
        ctx.fillRect(-sw / 2 + 8, -sh / 2 + 18, sw * 0.55, 4);
        ctx.fillStyle = hexToRgba(theme.lagoon, 0.5);
        ctx.fillRect(-sw / 2 + 8, -sh / 2 + 26, sw * 0.72, 3);
      }
      ctx.restore();
    }

    // 6. Three gyro torus rings around reactor core
    const coreR = minDim * (0.115 + kickEnergy * 0.025) * (0.6 + easeFly * 0.4) * (1 + revealP * 2.2);
    [
      { rx: coreR * 1.65, ry: coreR * 0.55, tilt: t * 0.7, col: theme.accent },
      { rx: coreR * 1.48, ry: coreR * 0.65, tilt: -t * 0.9 + 1.0, col: theme.lotus },
      { rx: coreR * 1.85, ry: coreR * 0.45, tilt: t * 0.45 + 2.1, col: theme.lagoon }
    ].forEach((g) => {
      ctx.save();
      ctx.translate(cx, cy);
      ctx.rotate(g.tilt);
      ctx.strokeStyle = hexToRgba(g.col, failedMode ? 0.25 : 0.72);
      ctx.lineWidth = 1.8;
      ctx.beginPath();
      ctx.ellipse(0, 0, g.rx, g.ry, 0, 0, Math.PI * 2);
      ctx.stroke();
      ctx.restore();
    });

    // 7. Reactor core sphere (fresnel style)
    const halo = ctx.createRadialGradient(cx, cy, coreR * 0.2, cx, cy, coreR * 2.2);
    halo.addColorStop(0, hexToRgba(failedMode ? '#FF7A85' : theme.accent, 0.88));
    halo.addColorStop(0.35, hexToRgba(theme.lotus, 0.42));
    halo.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = halo;
    ctx.beginPath();
    ctx.arc(cx, cy, coreR * 2.2, 0, Math.PI * 2);
    ctx.fill();

    const coreGrad = ctx.createRadialGradient(cx - coreR * 0.3, cy - coreR * 0.3, 4, cx, cy, coreR);
    coreGrad.addColorStop(0, '#FFFFFF');
    coreGrad.addColorStop(0.42, failedMode ? '#FF7A85' : theme.accent);
    coreGrad.addColorStop(1, theme.lotus);
    ctx.fillStyle = coreGrad;
    ctx.beginPath();
    ctx.arc(cx, cy, coreR, 0, Math.PI * 2);
    ctx.fill();

    // 8. Spiraling code glyph particles
    ctx.font = '600 11px monospace';
    ctx.textAlign = 'center';
    const colors = [theme.accent, theme.lagoon, theme.lotus];
    particles.forEach((p) => {
      const ang = p.angle + t * p.speed;
      const dist = minDim * p.radius * (0.48 + 0.52 * (1 - revealP)) + (revealP * minDim * 0.9);
      const px = cx + Math.cos(ang) * dist;
      const py = cy + Math.sin(ang) * dist * 0.48 + Math.sin(t + p.angle) * 28;
      ctx.fillStyle = hexToRgba(colors[p.colorIdx], 0.24 + (1 - revealP) * 0.52);
      ctx.fillText(p.glyph, px, py);
    });

    // 9. Reveal flash
    if (revealActive) {
      const flash = Math.max(0, 1 - Math.abs(revealP - 0.18) * 5);
      ctx.fillStyle = `rgba(255,255,255,${flash * 0.72})`;
      ctx.fillRect(0, 0, w, h);
    }

    ctx.restore();
  }

  function loop(now) {
    if (disposed || paused) { rafId = null; return; }
    renderFrame(now || performance.now());
    if (!theme.reducedMotion) {
      rafId = requestAnimationFrame(loop);
    } else {
      rafId = null;
    }
  }

  window.Forge = {
    init(configJson) {
      try {
        const cfg = typeof configJson === 'string' ? JSON.parse(configJson) : configJson;
        Object.assign(theme, cfg || {});
      } catch (_) {}
      dpr = Math.min(window.devicePixelRatio || 1, theme.lowRam ? 1.5 : 2);
      resize();
      canvas.classList.remove('failed');
      failedMode = false;
      revealActive = false;
      revealNotified = false;
      if (window.ForgeBridge && window.ForgeBridge.onReady) {
        window.ForgeBridge.onReady();
      }
      if (!rafId) loop(performance.now());
    },
    setState(stateJson) {
      try {
        const s = typeof stateJson === 'string' ? JSON.parse(stateJson) : stateJson;
        state = Object.assign(state, s || {});
        if (state.stageIndex !== lastStage && state.stageIndex >= 0) {
          lastStage = state.stageIndex;
          kickEnergy = 1;
          if (ripples.length < 6) ripples.push({ r: 24, a: 0.75 });
        }
        if (theme.reducedMotion) renderFrame(performance.now());
      } catch (_) {}
    },
    triggerStageKick() {
      kickEnergy = 1;
      if (ripples.length < 6) ripples.push({ r: 24, a: 0.85 });
      if (theme.reducedMotion) renderFrame(performance.now());
    },
    reveal() {
      revealActive = true;
      revealStart = performance.now();
      revealNotified = false;
      if (!rafId) loop(performance.now());
    },
    fail() {
      failedMode = true;
      canvas.classList.add('failed');
      if (theme.reducedMotion) renderFrame(performance.now());
    },
    dispose() {
      disposed = true;
      if (rafId) cancelAnimationFrame(rafId);
      rafId = null;
      window.removeEventListener('resize', resize);
    }
  };

  renderFrame(performance.now());
  if (!theme.reducedMotion) loop(performance.now());
})();
