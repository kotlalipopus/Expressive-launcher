// @lib ui 1.0
// Помощники для рисования интерфейса на canvas: скруглённые панели, кнопки с нажатием, подписи.
const UI = (function () {
  function panel(ctx, x, y, w, h, r, fill) { ctx.fillStyle = fill; ctx.beginPath(); ctx.roundRect(x, y, w, h, r); ctx.fill(); }
  function label(ctx, text, x, y, o) {
    o = o || {};
    ctx.font = (o.weight || 500) + ' ' + (o.size || 20) + 'px sans-serif';
    ctx.fillStyle = o.color || '#fff'; ctx.textAlign = o.align || 'center'; ctx.textBaseline = 'middle';
    let t = String(text);
    if (o.maxWidth) while (t.length > 1 && ctx.measureText(t).width > o.maxWidth) t = t.slice(0, -2) + '…';
    ctx.fillText(t, x, y);
  }
  /** Кнопка: рисует и запоминает область нажатия. Вызывайте UI.hit(x, y) из обработчика launchertap. */
  const buttons = [];
  function button(ctx, id, text, x, y, w, h, o) {
    o = o || {};
    const th = (canvas.launcherTheme || {});
    panel(ctx, x, y, w, h, h / 2, o.fill || th.accent || '#0A84FF');
    label(ctx, text, x + w / 2, y + h / 2, { size: Math.round(h * 0.45), weight: 600, color: o.color || '#fff', maxWidth: w - 12 });
    const i = buttons.findIndex(b => b.id === id);
    const rec = { id, x, y, w, h };
    if (i >= 0) buttons[i] = rec; else buttons.push(rec);
  }
  const hit = (px, py) => { const b = buttons.slice().reverse().find(b => px >= b.x && px <= b.x + b.w && py >= b.y && py <= b.y + b.h); return b ? b.id : null; };
  const clearButtons = () => { buttons.length = 0; };
  return { panel, label, button, hit, clearButtons };
})();
