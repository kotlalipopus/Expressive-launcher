# Expressive Launcher Plugin SDK 3

Плагин рисует на `canvas` 240×240 (он передаётся в скрипт как `canvas`) и живёт на рабочем столе в углу экрана.
Подробности про заголовок, настройки и события — в `PLUGINS.md`; ниже — платформа целиком.

## Форматы
| Формат | Что внутри |
|---|---|
| `.js` | Один скрипт с заголовком `// @name …` |
| `.json` | `{"format":"expressive-plugin", "name":…, "script":"…"}` или декларативный плагин `{"spec":{…}}`; `{"format":"expressive-mod","settings":{…},"plugins":[…]}` — мод |
| `.zip` | `manifest.json`, `main.js`, `libs/*.js`, `assets/*` (картинки, шрифты), необязательно `mod.json` |

Файлы пакета доступны плагину по адресу `/assets/имя` (`new Image().src = '/assets/logo.png'`).

Мод меняет оформление лаунчера: `settings` может содержать `cornerScale` (0.5–1.5), `animSpeed`, `animBounce`, `glassOpacity`,
`glassHighlightStrength`, `glassFluidity`, `blurStrength`, `iconShape` (имя формы значка).

## Песочница
- WebView без сети и файловой системы; политика CSP запрещает всё, кроме файлов самого плагина, и **`eval` / `new Function`**.
- Единственный выход наружу — `canvas.launcher`; мост сам проверяет права и лимит (400 вызовов в секунду, иначе плагин приостанавливается).
- Окна плагина (`ui.window`) работают в такой же песочнице.

## Жизненный цикл
Состояния: запущен, на паузе (скрыт), остановлен (скрыт дольше 20 с — WebView уничтожается и память освобождается),
приостановлен (слишком нагружает процессор или мост), сбой (перезапуск до трёх раз подряд), заблокирован (не выполнены зависимости).
События: `launchervisibilitychange` и `launcherlifecycle` (`resume` / `pause`), `canvas.launcher.lifecycle.on(fn)`.

## Зависимости
```
// @requires sdk>=3
// @lib motion, color, ui, charts      встроенные библиотеки (motion.js, color.js, ui.js, charts.js)
// @depends другой-плагин@1.2          другой установленный плагин нужной версии
```
Библиотеки подставляются перед скриптом и дают глобальные `Motion`, `Color`, `UI`, `Charts`.

## Права

После импорта включите плагин вручную. Одноимённые файлы получают разные идентификаторы. Права доступны только для перечисленных в манифесте действий. По умолчанию они не выданы.
`system` (данные системы), `apps` (список приложений и значки), `launch` (запуск приложений), `torch` (фонарик),
`audio` (громкость), `clipboard` (запись в буфер). Для каждого пользователь выбирает «Спрашивать / Разрешить / Запретить».
Если право не выдано, вызов возвращает `false`/`null`, а лаунчер показывает запрос; ответ приходит в `launcher.onPermission(fn)`.

## API `canvas.launcher`
```
version, has(permission), request(permission)
storage.get/set/remove/keys/getJSON/setJSON
haptic('tick'|'click'|'heavy'|'success'), toast(text)
launchApp(pkg), torch(on), system(), clipboard.write(text)
audio.volume(), audio.setVolume(0..1)
apps.list(), apps.icon(pkg, size)              // data:image/png
env()    -> { android, tablet, landscape, widthDp, heightDp, density, refreshRate, powerSave, motion, locale, dark }
theme()  -> { dark, accent, colors{primary,onPrimary,surface,…}, shapes{small,medium,large,extraLarge}, motion }
events.emit(topic, data) / on(topic, fn) / off(topic, fn)   // между плагинами, темы вида a.b; `launcher.*` — события лаунчера
ui.window({title, html, width, height, dock:'float'|'left'|'right'|'bottom'}) -> id
ui.closeWindow(id), ui.post(id, data), ui.onMessage((id, data) => …)
ui.menu([{id, label}], x, y)  -> Promise<id|null>
ui.dialog({title, message, buttons:[…]}) -> Promise<index|null>
```
В HTML окна доступен `launcherWindow.send(data)`, `launcherWindow.onMessage(fn)`, `launcherWindow.close()`.

События лаунчера для подписчиков `launcher.*`: `launcher.page` (смена страницы рабочего стола), `launcher.tablet` (режим планшета).

## События DOM на canvas
`launchertap` (x, y в системе 240×240), `launchersystem`, `launchersettings`, `launchertheme`, `launchervisibilitychange`,
`launcherlifecycle`, `launcherevent`, `launcherui`, `launcherpermission`.

## Производительность
Ограничитель кадров встроен в `requestAnimationFrame`: лаунчер сам снижает частоту при энергосбережении, нагрузке и просадках.
Плагину можно выставить предел (15/30/60) в настройках. Метрики (кадры, ЦП, куча JS, самый долгий кадр, вызовы моста) видны
в «Инструментах разработчика».

## Инструменты разработчика
Настройки → Плагины → плагин → «Инструменты разработчика»: консоль, отладчик (выражение JS выполняется в контексте canvas),
профилировщик на 10 секунд, отчёт диагностики. Для установленного из файла плагина можно включить **горячую перезагрузку**: лаунчер следит за файлом и перезагружает плагин при каждом сохранении. Данные плагина сохраняются. При замене кода разрешения запрашиваются повторно.

## Резервные копии
Настройки → Плагины → «Создать резервную копию» делает `.zip` со всеми плагинами, их данными и файлами; «Восстановить из копии» добавляет отключённые копии в свободные места. Выдайте разрешения заново. Исходные адреса документов не переносятся.
После обновления плагина прежняя версия доступна кнопкой «Откатить».

## Визуальный конструктор
«Создать плагин без кода»: слои (текст, фигура, кольцо, полоса, кнопка) с живым предпросмотром. Результат — декларативный
плагин (`spec`), его можно экспортировать в `.json` и редактировать снова.
