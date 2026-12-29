// @name Привет, SDK
// @description Шаблон плагина: тема, настройки, хранилище, события и окно.
// @version 1.0
// @author Вы
// @size 120
// @anchor top-start
// @requires sdk>=3
// @lib motion, color
// @interactive true
// @setting title toggle true Показывать заголовок
const ctx = canvas.getContext('2d');
const L = canvas.launcher;
const spring = Motion.spring(0, { stiffness: 420, damping: 0.7 });
let last = 0, taps = Number(L.storage.get('taps', 0));

canvas.addEventListener('launchertap', () => {
  taps++; L.storage.set('taps', taps); L.haptic('click'); spring.snap(1); spring.to(0);
  L.events.emit('hello.tap', { taps });
});
L.events.on('launcher.*', (data, topic) => console.log('событие лаунчера', topic, JSON.stringify(data)));

function frame(t) {
  const dt = last ? (t - last) / 1000 : 0.016; last = t;
  const th = Color.theme();
  ctx.clearRect(0, 0, 240, 240);
  ctx.fillStyle = Color.alpha(th.primary, 0.2 + 0.4 * spring.step(dt)); ctx.beginPath(); ctx.roundRect(8, 8, 224, 224, 56); ctx.fill();
  ctx.fillStyle = th.onSurface; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
  ctx.font = '600 72px sans-serif'; ctx.fillText(String(taps), 120, 110);
  if (canvas.settings.title !== false) { ctx.font = '500 24px sans-serif'; ctx.fillText('SDK ' + L.version, 120, 175); }
  requestAnimationFrame(frame);
}
requestAnimationFrame(frame);
