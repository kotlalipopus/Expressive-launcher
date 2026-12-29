// @lib motion 1.0
// Анимации в духе Material You Expressive: пружины, кривые, интерполяция.
const Motion = (function () {
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const lerp = (a, b, t) => a + (b - a) * t;
  const bezier = (x1, y1, x2, y2) => t => {
    let lo = 0, hi = 1, x = t;
    for (let i = 0; i < 24; i++) {
      const mid = (lo + hi) / 2, cx = 3 * (1 - mid) * (1 - mid) * mid * x1 + 3 * (1 - mid) * mid * mid * x2 + mid * mid * mid;
      if (cx < t) lo = mid; else hi = mid; x = mid;
    }
    return 3 * (1 - x) * (1 - x) * x * y1 + 3 * (1 - x) * x * x * y2 + x * x * x;
  };
  const easing = {
    standard: bezier(0.2, 0, 0, 1),
    emphasizedDecelerate: bezier(0.05, 0.7, 0.1, 1),
    emphasizedAccelerate: bezier(0.3, 0, 0.8, 0.15)
  };
  /** Пружина: stiffness и damping (доля критического) как в Compose. */
  function spring(initial, opts) {
    const o = Object.assign({ stiffness: 380, damping: 0.82 }, opts || {});
    let value = initial, target = initial, velocity = 0;
    const k = o.stiffness, c = 2 * o.damping * Math.sqrt(k);
    return {
      to(t) { target = t; },
      snap(v) { value = target = v; velocity = 0; },
      step(dt) {
        dt = Math.min(dt, 0.032);
        const a = -k * (value - target) - c * velocity;
        velocity += a * dt; value += velocity * dt;
        if (Math.abs(value - target) < 0.0005 && Math.abs(velocity) < 0.0005) { value = target; velocity = 0; }
        return value;
      },
      get value() { return value; },
      get settled() { return value === target && velocity === 0; }
    };
  }
  /** Разовая анимация по кривой: cb(значение) каждый кадр, возвращает функцию отмены. */
  function animate(from, to, ms, ease, cb) {
    const f = ease || easing.emphasizedDecelerate, t0 = performance.now();
    let id = 0, stop = false;
    (function frame(now) {
      if (stop) return;
      const t = clamp((now - t0) / ms, 0, 1);
      cb(lerp(from, to, f(t)));
      if (t < 1) id = requestAnimationFrame(frame);
    })(t0);
    return function () { stop = true; cancelAnimationFrame(id); };
  }
  return { clamp, lerp, bezier, easing, spring, animate };
})();
