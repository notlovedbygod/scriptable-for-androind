# Scriptable для Android

Android-аналог iOS-приложения Scriptable: пишите скрипты на JavaScript прямо на телефоне,
запускайте их, вызывайте нативные API Android и рисуйте виджеты главного экрана.

- Движок — QuickJS (библиотека [quickjs-kt](https://github.com/dokar3/quickjs-kt)), `await` на верхнем уровне.
- Интерфейс — Jetpack Compose, Material 3 (Material You, динамические цвета на Android 12+, светлая/тёмная тема).
- Виджеты — Jetpack Glance, обновления — WorkManager.
- Встроенный редактор кода с подсветкой, номерами строк, автоотступами, автозакрытием скобок,
  панелью символов и отменой/повтором.

## Сборка и установка

1. Установите Android Studio (Narwhal или новее) с Android SDK 36.
2. `File → Open…` и выберите папку проекта (`scriptable`). Android Studio сама создаст `local.properties`.
3. Дождитесь синхронизации Gradle (Gradle 8.14.3, AGP 8.13.0, Kotlin 2.2.10, JDK 17+).
4. Подключите телефон с включённой отладкой по USB и нажмите **Run ▶** (конфигурация `app`).

Из командной строки:

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # release с R8, подписан debug-ключом
./gradlew installDebug           # установить на подключённое устройство
```

Минимальная версия Android — 8.0 (API 26).

## Возможности

- **Список скриптов**: поиск, создание, долгое нажатие — переименовать, значок и цвет, дублировать,
  поделиться `.js`, ярлык на главный экран, расписание, удалить. Импорт `.js` через системный выбор файла
  (с предупреждением о доступе скрипта к сети, файлам и keychain).
- **Редактор**: автосохранение, кнопка ▶ запускает скрипт.
- **Экран запуска**: живая консоль (log/info/warn/error с отметками времени, до 2000 строк), кнопка «Стоп»,
  диалоги `ui.*`.
- **Виджет** (2×2, 4×2, 4×4) рисует то, что построил скрипт; параметр виджета передаётся в `app.args.parameter`.
- **Ярлыки**: последние запущенные скрипты в меню значка приложения, закрепление ярлыка скрипта на экране.
- **«Поделиться»**: выберите Scriptable в меню «Поделиться» любого приложения — текст попадёт в `app.args.text`.
- **Плитка быстрых настроек** запускает скрипт, выбранный в настройках, и присылает результат уведомлением.
- **Расписание**: фоновый запуск скрипта каждые 15 мин … раз в сутки (`app.runSource === "schedule"`).
- **Справка** по всему API прямо в приложении.

При первом запуске создаются три примера: «Привет, мир» (консоль и диалоги), «Погода (виджет)»
(Open-Meteo + виджет) и «Буфер и уведомления».

## JavaScript API

Скрипт — обычный JavaScript (ES2020+). Можно использовать `await` на верхнем уровне.
Ошибки выводятся в консоль с номером строки.

### console

```js
console.log("Привет", { a: 1 });   // объекты выводятся как JSON
console.info("инфо");
console.warn("предупреждение");
console.error(new Error("ошибка"));
```

### Таймеры

```js
await sleep(1000);
const id = setTimeout(() => console.log("позже"), 500);
clearTimeout(id);
```

### http

Ответ: `{ status, ok, url, headers, text, json() }`. Сетевые ошибки — исключения `NetworkError`/`TimeoutError`.

```js
const r = await http.get("https://api.github.com/zen", { headers: { Accept: "text/plain" } });
console.log(r.status, r.text);

const p = await http.post("https://httpbin.org/post", { name: "Иван" });   // объект → JSON
console.log(p.json().json);

try {
  await http.request({ method: "PUT", url: "https://httpbin.org/put", body: "raw", timeoutMs: 5000 });
} catch (e) {
  console.error(e.name, e.message);
}
```

### fs — файлы в песочнице

Корень — `filesDir/script-data` (общий для всех скриптов), `fs.cache.*` — то же в кэше.
Пути вида `../../` за пределы песочницы запрещены.

```js
fs.writeText("notes/today.txt", "Купить хлеб");
console.log(fs.readText("notes/today.txt"));
console.log(fs.exists("notes"), fs.list("notes"));   // у папок в конце «/»
fs.mkdir("images");
fs.remove("notes");
fs.cache.writeText("last.json", "{}");
```

### storage — данные конкретного скрипта

```js
const n = storage.get("count", 0);
storage.set("count", n + 1);
console.log(storage.keys());
storage.remove("count");
```

### keychain — секреты (Android Keystore, AES-GCM)

Общая для всех скриптов связка ключей. Нет ключа — `null`.

```js
if (!keychain.has("token")) {
  const t = await ui.prompt({ title: "API-токен" });
  if (t) keychain.set("token", t);
}
const token = keychain.get("token");
keychain.remove("old");
```

### notify — уведомления

```js
const shown = await notify.show({ title: "Готово", body: "Скрипт завершён", id: 1, channel: "Отчёты" });
```

На Android 13+ при первом вызове из приложения появится запрос разрешения. Если разрешения нет
(или скрипт запущен в фоне и спросить нельзя), вернётся `false`.

### clipboard

```js
const text = await clipboard.getText();   // null, если пусто или приложение не на экране
await clipboard.setText("Привет");
```

### device

```js
console.log(device.manufacturer, device.model, device.brand, device.androidVersion, device.sdk, device.locale);
console.log(device.batteryLevel, device.isCharging, device.isDarkMode);
console.log(device.networkType);   // "wifi" | "cellular" | "ethernet" | "vpn" | "other" | "none"
console.log(device.screen);        // { width, height, density } в пикселях
console.log(device.timeZone, device.utcOffsetMinutes);   // "Asia/Almaty", 300
```

### ui — диалоги

```js
const i = await ui.alert({ title: "Удалить?", message: "Точно?", buttons: ["Да", "Нет"] }); // индекс или -1
const name = await ui.prompt({ title: "Имя", hint: "Как вас зовут?", default: "" });       // строка или null
const row = await ui.table([{ title: "Москва", subtitle: "55.75, 37.61" }, "Алматы"], { title: "Город" }); // индекс или null
ui.toast("Сохранено");
```

В фоне (виджет, плитка, расписание) `ui.alert/prompt/table` бросают `UiUnavailableError`.
Время ожидания ответа пользователя не учитывается в тайм-ауте.

### app

```js
app.runSource;     // "app" | "widget" | "shortcut" | "share" | "schedule" | "tile"
app.args;          // виджет: { parameter, widgetId }; «Поделиться»: { text, subject }
app.scriptName;
app.openUrl("https://example.com");
app.share("текст");
app.exit("результат");   // досрочное завершение
```

### format — даты и числа

```js
format.date(Date.now(), "d MMM, EEE HH:mm");   // SimpleDateFormat, язык и часовой пояс устройства
format.relative(Date.now() + 8040000);         // "через 2 ч 14 мин"; в прошлом — "5 мин назад"
format.number(1234567.891, 2);                 // "1 234 567,89"
```

### fetch, base64, atob/btoa

```js
const r = await fetch("https://api.github.com/zen", { headers: { Accept: "text/plain" } });
console.log(r.ok, r.status, r.headers.get("content-type"), await r.text());   // и await r.json()

btoa("hello"); atob("aGVsbG8=");                // как в браузере (только Latin-1)
base64.encode("Привет");                        // UTF-8; { url: true } — base64url без «=»
base64.decode("0J_RgNC40LLQtdGC");              // понимает и base64, и base64url
```

### importModule — общий код

Модуль пишется в стиле CommonJS. Имя — другой скрипт приложения с таким названием или файл
`filesDir/modules/<имя>.js`; https-URL скачивается (до 512 КБ) и кэшируется в `filesDir/modules/`,
без сети используется сохранённая копия. Повторный импорт за один запуск возвращает тот же объект.

```js
// скрипт «utils»:
module.exports = { twice: (x) => x * 2 };

// другой скрипт:
const utils = await importModule("utils");
const lib = await importModule("https://example.com/lib.js");
console.log(utils.twice(21));
```

### Неизвестные функции

Обращение к несуществующей функции API (`w.foo()`, `http.fetchAll()`) сразу бросает
`TypeError: Функция w.foo недоступна в этой версии приложения.` Проверить, есть ли элемент виджета,
можно через `widget.supports("progress")`.

## Виджеты

1. Долгое нажатие на главном экране → «Виджеты» → **Scriptable** → перетащите на экран.
2. Выберите скрипт и (необязательно) параметр. На Android 12+ виджет можно добавить без настройки —
   он покажет «Нажмите, чтобы выбрать скрипт». Перенастроить виджет можно долгим нажатием → «Настроить».
3. Скрипт выполняется в фоне и строит виджет:

```js
const w = widget.create({
  background: { colors: ["#ff512f", "#dd2476"], angle: 45 }, // или просто "#1e1e2e"
  padding: 12,
  url: "https://example.com",       // что открыть по нажатию (иначе откроется приложение)
});

w.text("Заголовок", { size: 18, weight: "bold", color: "#ffffff", maxLines: 1 });
w.spacer(4);                                           // фиксированный отступ
w.row((r) => {
  r.image("https://picsum.photos/96", { width: 32, height: 32, cornerRadius: 16 });
  r.text("справа", { size: 14 });
}, { gap: 8, align: "center" });
if (widget.family !== "small") w.text("Только для medium/large");
w.spacer();                                            // гибкий отступ: прижимает следующее вниз
w.text("Обновлено " + new Date().toLocaleTimeString(), { size: 10, align: "end" });

w.refreshAfter(30);   // минут до следующего обновления (15…1440)
widget.set(w);
```

Дополнительные элементы и оформление блоков:

```js
w.text("12:30", { size: 20, mono: true });                     // моноширинный шрифт
w.progress(0.7, { color: "#10A37F", track: "#333333", height: 8 }); // полоса прогресса (width — фиксированная ширина)
w.divider({ color: "#33FFFFFF", thickness: 1 });              // линия (в row — вертикальная)
w.row((r) => r.text("в рамке"), { background: "#22FFFFFF", padding: 8, cornerRadius: 12, fill: true });
w.card((c) => {                                                // столбец на всю ширину с фоном
  c.text("Задачи", { weight: "bold" });
  c.text("3 из 5");
}, { gap: 4 });                                                // background, padding = 12, cornerRadius = 16
if (widget.supports("drawing")) { /* ... */ }
```

`cornerRadius` блоков работает на Android 12+, цвета полосы прогресса — тоже (ниже — цвета системы).

### Кнопки в виджете

`w.button()` добавляет кнопку прямо в виджет, в том числе внутри `w.row()` и `w.column()`.
Действие `"refresh"` сразу перезапускает скрипт этого экземпляра виджета: приложение не открывается,
планового обновления ждать не нужно.

```js
const w = widget.create({ background: "#000000" });
w.row((r) => {
  r.text("Codex", { weight: "bold" });
  r.spacer();
  r.button("↻", { action: "refresh", size: 14, color: "#FFFFFF" });
}, { align: "center" });
w.column((c) => {
  c.text("Обновлено " + new Date().toLocaleTimeString(), { size: 10 });
  c.button("Обновить", { background: "#33FFFFFF", padding: 8, cornerRadius: 12 });
}, { gap: 6 });
widget.set(w);
```

- `action` — пока только `"refresh"` (по умолчанию). Неизвестное действие бросает `TypeError`.
- `size`, `color` — размер и цвет подписи (цвет по умолчанию подбирается под фон).
- `background` — фон кнопки, по умолчанию полупрозрачный белый; `null` — без фона.
  `padding` (по умолчанию 6) и `cornerRadius` (по умолчанию 8, Android 12+).
- Пока скрипт выполняется, на экране остаётся прежний виджет, а кнопки тускнеют и не реагируют —
  повторные нажатия не запускают скрипт второй раз.
- Проверить поддержку в старых версиях приложения: `widget.supports("button")`.

- `widget.family` — `"small"` (2×2), `"medium"` (4×2) или `"large"` (4×4); при изменении размера скрипт
  перезапускается.
- Цвета: `#RGB`, `#RRGGBB`, `#AARRGGBB` или имя (`white`). Если цвет текста не задан, он подбирается
  под фон.
- Картинки: URL (скачиваются на телефоне, до 5 МБ) или base64 (`data:image/png;base64,...`).
  Они обрезаются по центру, скругляются и уменьшаются так, чтобы виджет уложился в лимит Binder.
- Кнопка «Обновить виджеты» (меню списка или настройки) перезапускает скрипты всех виджетов.
- Ошибка скрипта показывается прямо в виджете; нажатие открывает скрипт с консолью.

## Рисование (draw)

Как `DrawContext` в Scriptable: скрипт сам рисует что угодно, а телефон рендерит это в PNG.
Координаты — dp холста (до 400×400), не больше 400 операций. Углы дуг: 0° — 12 часов, по часовой стрелке.
Для фигур `color` — заливка, `stroke`/`strokeWidth` — обводка, `fill: false` — только контур цветом `color`.

```js
const d = draw.create(160, 60);
d.rect(0, 0, 160, 60, { color: "#161616", radius: 12 });

// спарклайн
const values = [3, 5, 4, 8, 6, 9, 7];
const pts = values.map((v, i) => [70 + i * 13, 50 - v * 4]);
d.polyline(pts, { color: "#10A37F", width: 2 });
d.circle(pts[pts.length - 1][0], pts[pts.length - 1][1], 3, { color: "#10A37F" });

// кольцо прогресса
d.arc(30, 30, 22, 0, 360, { color: "#333333", width: 6 });
d.arc(30, 30, 22, 0, 360 * 0.72, { color: "#FFFFFF", width: 6, cap: "round" });
d.text("72%", 30, 35, { size: 13, bold: true, color: "#FFFFFF", align: "center" });

d.line(0, 59, 160, 59, { color: "#2A2A2A" });
d.path("M150 8 L156 16 L144 16 Z", { color: "#F5A524" });      // SVG: M L H V Q C Z

const w = widget.create({ background: "#000000" });
w.drawing(d, { width: 300, height: 112 });   // по умолчанию — размер холста
widget.set(w);

const png = await d.toBase64();               // PNG в base64: для w.image() или fs.writeText()
```

## Ограничения

- **Обновление виджетов и расписание — не чаще раза в 15 минут.** Это минимум WorkManager/Android;
  в режиме Doze запуски дополнительно откладываются.
- **HiOS (Tecno, Infinix, itel), MIUI/HyperOS (Xiaomi), One UI и др. убивают фоновые приложения.**
  Виджеты перестают обновляться, а плитка/расписание не срабатывают. В приложении есть экран
  «Настройки → Батарея и фоновые ограничения» с кнопкой отключения оптимизации батареи и пошаговыми
  инструкциями (автозапуск, «Ручное управление», закрепление в недавних). Подробнее — dontkillmyapp.com.
- **Буфер обмена**: Android 10+ разрешает читать буфер только приложению на экране. В виджете, плитке
  и по расписанию `clipboard.getText()` вернёт `null` (запись работает).
- **Запуск экранов из фона** (`app.openUrl`, `app.share` из виджета/плитки) Android 10+ может заблокировать.
- **Вёрстка виджета** ограничена возможностями RemoteViews/Glance: текст, картинки, отступы, строки и
  столбцы; не больше 10 элементов в одном блоке и 6 уровней вложенности (лишнее отбрасывается
  с предупреждением в консоли); градиент рисуется картинкой.
- **Бесконечные циклы**: скрипт останавливается по тайм-ауту (по умолчанию 30 с, настраивается).
  Используемая версия quickjs-kt (1.0.5) не умеет прерывать синхронный цикл без вызовов API —
  такой скрипт продолжит занимать поток до перезапуска приложения; экран запуска предложит перезапуск.
  Циклы, вызывающие любые функции API, останавливаются сразу.
- Одновременно выполняется только один запуск каждого скрипта: следующие ждут в очереди.
- Память одного запуска ограничена 128 МБ, консоль — последними 2000 строками.

## Структура проекта

```
app/src/main/
├── assets/prelude.js          — JS-обёртка API поверх нативных функций
├── assets/examples/*.js       — примеры, создаваемые при первом запуске
└── java/com/notlovedbygod/scriptable/
    ├── ScriptableApp.kt, MainActivity.kt
    ├── data/       — скрипты (файлы + index.json), настройки (DataStore), keychain
    ├── runtime/    — ScriptRunner (QuickJS), сессии запуска, UiBridge, api/* (нативные модули)
    ├── ui/         — Compose: список, редактор, запуск, настройки, справка
    ├── widget/     — Glance-виджет, модель дерева, картинки, WorkManager, экран настройки
    ├── launch/     — RunActivity, ShareActivity, плитка, ярлыки, фоновые запуски
    └── util/       — JSON, файлы, уведомления, цвета
```
