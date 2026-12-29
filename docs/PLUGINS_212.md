# Плагины рабочего стола

Плагин — один `.js` файл до 64 КБ. Скрипт выполняется в изолированном WebView без сети и хранилища; рисовать
можно на `canvas` 240×240 (он передаётся в скрипт как `canvas`).

## Заголовок
Первые 40 строк читаются как описание:

    // @name Кольцо батареи
    // @description Что делает плагин
    // @version 1.0
    // @author Имя
    // @size 104            (64–200 dp)
    // @anchor top-end      (top-end | top-start | bottom-end | bottom-start)
    // @permissions system  (плагин просит данные системы; включает пользователь)

При импорте одноимённый плагин получает новый идентификатор и номер в названии. Включите его вручную и выдайте нужные разрешения.

## Настройки плагина (`@setting`)
Плагин сам объявляет настройки, они появляются в его разделе в настройках лаунчера:

    // @setting seconds toggle true Показывать секунды
    // @setting speed number 1 0.2..3 Скорость
    // @setting color choice blue blue|green|pink Цвет

Значения лежат в `canvas.settings` (`{seconds: true, speed: 1, color: "blue"}`) и приходят в событии `launchersettings`
при каждом изменении. До 8 настроек на плагин.

## Тема
`canvas.launcherTheme` и событие `launchertheme`: `{dark: bool, accent: "#RRGGBB"}` — доступны всегда, без разрешений.

## Ошибки
Необработанные ошибки скрипта показываются в разделе плагина в настройках. Плагин можно отправить другу кнопкой «Поделиться скриптом».

## События
- `launchertap` — нажатие (если включено «Разрешить нажатия»): `detail.x`, `detail.y` в координатах 240×240.
- `launchervisibilitychange` — `detail.visible`; когда `false`, анимацию лучше остановить.
- `launchersystem` — раз в секунду, только при разрешении «Данные системы». `detail` (он же `canvas.launcherState`):

        { battery:{level, charging, temperature},
          memory:{used, total, percent}, storage:{used, total, percent},
          network:"wifi"|"cellular"|"ethernet"|"offline", theme:{dark} }

Встроенных виджетов нет. Создайте свой плагин в редакторе или импортируйте его.

## Возможности `canvas.launcher`
    canvas.launcher.storage.get(key, default) / set(key, value) / remove(key) / keys()
    canvas.launcher.storage.getJSON(key, default) / setJSON(key, value)
    canvas.launcher.haptic('tick' | 'click' | 'heavy' | 'success')
    canvas.launcher.has('system' | 'launch' | 'torch')   // выдал ли пользователь право
    canvas.launcher.launchApp('com.android.chrome')       // право launch
    canvas.launcher.torch(true)                           // право torch
    canvas.launcher.system()                              // право system: то же, что в событии launchersystem

Хранилище доступно всегда: свой набор данных у каждого плагина, до 64 ключей и 32 КБ. Данные остаются после перезапуска и удаляются вместе с плагином
или кнопкой «Очистить данные плагина». Права `launch` и `torch` запрашиваются в `@permissions` и включаются пользователем.

## Дополнительные теги заголовка
- `@permissions system, launch, torch` — какие права нужны.
- `@interactive true` — плагину нужны нажатия (включаются вручную).

## Установка
Импорт из файла (.js, .json, .zip) или вставка скрипта из буфера обмена. До 8 плагинов; размер (64–200 dp) и прозрачность задаются в настройках каждого плагина.
