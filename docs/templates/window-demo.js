// @name Окно плагина
// @description Показывает, как открыть собственное окно и обмениваться с ним сообщениями.
// @version 1.0
// @size 96
// @anchor top-end
// @interactive true
const ctx = canvas.getContext('2d');
const L = canvas.launcher;
let win = null;
canvas.addEventListener('launchertap', () => {
  if (win) { L.ui.closeWindow(win); win = null; return; }
  win = L.ui.window({
    title: 'Заметка', width: 300, height: 260, dock: 'float',
    html: '<body style="padding:14px"><textarea id="t" style="width:100%;height:150px"></textarea><br>' +
          '<button onclick="launcherWindow.send({text:document.getElementById(\'t\').value})">Отправить плагину</button>' +
          '<script>launcherWindow.onMessage(function(m){document.getElementById("t").value=m.text||""})<\/script></body>'
  });
  setTimeout(() => L.ui.post(win, { text: L.storage.get('note', '') }), 300);
});
L.ui.onMessage((id, msg) => { if (msg && msg.text != null) { L.storage.set('note', msg.text); L.toast('Сохранено'); } });
ctx.fillStyle = '#0A84FF'; ctx.beginPath(); ctx.roundRect(24, 24, 192, 192, 48); ctx.fill();
ctx.fillStyle = '#fff'; ctx.font = '600 80px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText('✎', 120, 126);
