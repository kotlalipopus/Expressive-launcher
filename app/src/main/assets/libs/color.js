// @lib color 1.0
// Цвета: разбор, смешивание, прозрачность, подбор читаемого цвета текста.
const Color = (function () {
  function parse(hex) {
    hex = String(hex || '#000000').replace('#', '');
    if (hex.length === 3) hex = hex.split('').map(c => c + c).join('');
    return { r: parseInt(hex.slice(0, 2), 16) || 0, g: parseInt(hex.slice(2, 4), 16) || 0, b: parseInt(hex.slice(4, 6), 16) || 0 };
  }
  const to2 = n => Math.round(Math.max(0, Math.min(255, n))).toString(16).padStart(2, '0');
  const hex = c => '#' + to2(c.r) + to2(c.g) + to2(c.b);
  const mix = (a, b, t) => { const x = parse(a), y = parse(b); return hex({ r: x.r + (y.r - x.r) * t, g: x.g + (y.g - x.g) * t, b: x.b + (y.b - x.b) * t }); };
  const alpha = (c, a) => { const x = parse(c); return 'rgba(' + x.r + ',' + x.g + ',' + x.b + ',' + a + ')'; };
  const luminance = c => { const x = parse(c); return (0.299 * x.r + 0.587 * x.g + 0.114 * x.b) / 255; };
  const onColor = c => luminance(c) > 0.55 ? '#141418' : '#FFFFFF';
  /** Цвета темы лаунчера (Material You) с запасными значениями. */
  const theme = () => {
    const t = (canvas.launcherTheme || {}), c = t.colors || {};
    return Object.assign({ primary: t.accent || '#0A84FF', onPrimary: '#FFFFFF', surface: t.dark ? '#1C1C1E' : '#FFFFFF', onSurface: t.dark ? '#FFFFFF' : '#141418' }, c, { dark: !!t.dark });
  };
  return { parse, hex, mix, alpha, luminance, onColor, theme };
})();
