// @lib charts 1.0
// Простые графики для canvas: линия, столбики, кольцо.
const Charts = (function () {
  function line(ctx, values, x, y, w, h, color, width) {
    if (!values.length) return;
    const max = Math.max.apply(null, values), min = Math.min.apply(null, values), span = Math.max(1e-6, max - min);
    ctx.strokeStyle = color; ctx.lineWidth = width || 3; ctx.lineJoin = 'round'; ctx.lineCap = 'round'; ctx.beginPath();
    values.forEach((v, i) => { const px = x + (values.length === 1 ? w / 2 : i * w / (values.length - 1)), py = y + h - (v - min) / span * h; i ? ctx.lineTo(px, py) : ctx.moveTo(px, py); });
    ctx.stroke();
  }
  function bars(ctx, values, x, y, w, h, color) {
    const max = Math.max(1e-6, Math.max.apply(null, values)), gap = 4, bw = Math.max(2, (w - gap * (values.length - 1)) / values.length);
    ctx.fillStyle = color;
    values.forEach((v, i) => { const bh = v / max * h; ctx.beginPath(); ctx.roundRect(x + i * (bw + gap), y + h - bh, bw, bh, Math.min(6, bw / 2)); ctx.fill(); });
  }
  function ring(ctx, fraction, cx, cy, r, width, color, track) {
    ctx.lineWidth = width; ctx.lineCap = 'round';
    ctx.strokeStyle = track || 'rgba(128,128,128,0.2)'; ctx.beginPath(); ctx.arc(cx, cy, r, 0, 7); ctx.stroke();
    ctx.strokeStyle = color; ctx.beginPath(); ctx.arc(cx, cy, r, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * Math.max(0, Math.min(1, fraction))); ctx.stroke();
  }
  return { line, bars, ring };
})();
