package com.notlovedbygod.scriptable.ui.docs

data class ApiEntry(val signature: String, val description: String, val example: String)

data class ApiSection(val title: String, val intro: String, val entries: List<ApiEntry>)

/** Встроенная справка по JS API. Синхронизирована с assets/prelude.js. */
val API_DOCS: List<ApiSection> = listOf(
    ApiSection(
        "Основы",
        "Скрипт — обычный JavaScript (ES2020+, движок QuickJS). Разрешён await на верхнем уровне. " +
            "Ошибки показываются в консоли с номером строки.",
        listOf(
            ApiEntry(
                "await sleep(ms)",
                "Пауза на ms миллисекунд. Время ожидания тоже учитывается в тайм-ауте.",
                "await sleep(1000);\nconsole.log(\"прошла секунда\");",
            ),
            ApiEntry(
                "setTimeout(fn, ms) / clearTimeout(id)",
                "Отложенный вызов. Скрипт завершится только после выполнения всех таймеров.",
                "const id = setTimeout(() => console.log(\"позже\"), 500);",
            ),
            ApiEntry(
                "Неизвестные функции",
                "Обращение к несуществующей функции API (опечатка или функция из более новой версии) бросает " +
                    "TypeError «Функция ns.имя недоступна в этой версии приложения». Для проверки элементов " +
                    "виджета используйте widget.supports(name).",
                "if (widget.supports(\"progress\")) w.progress(0.5);",
            ),
            ApiEntry(
                "await importModule(nameOrUrl)",
                "Подключает модуль в стиле CommonJS (module.exports / exports). Имя — скрипт приложения с таким " +
                    "названием или файл filesDir/modules/<имя>.js; https-URL скачивается (до 512 КБ) и кэшируется — " +
                    "без сети используется сохранённая копия. Повторный импорт за запуск возвращает тот же объект.",
                "// скрипт «utils»: module.exports = { twice: (x) => x * 2 };\nconst utils = await importModule(\"utils\");\nconsole.log(utils.twice(21));",
            ),
            ApiEntry(
                "atob(str) / btoa(str)",
                "Base64 как в браузере: btoa принимает только Latin-1. Для текста с кириллицей — base64.encode/decode.",
                "console.log(btoa(\"hello\"), atob(\"aGVsbG8=\"));",
            ),
            ApiEntry(
                "base64.encode(str, { url }) / base64.decode(str)",
                "Base64 для UTF-8 строк. { url: true } — base64url без «=»; decode понимает оба варианта.",
                "const payload = JSON.parse(base64.decode(token.split(\".\")[1]));",
            ),
        ),
    ),
    ApiSection(
        "console",
        "Вывод в консоль экрана запуска. Объекты выводятся как JSON. Хранятся последние 2000 строк.",
        listOf(
            ApiEntry("console.log(...values)", "Обычное сообщение.", "console.log(\"Привет\", { a: 1 });"),
            ApiEntry("console.info(...values)", "Информационное сообщение (выделено цветом).", "console.info(\"Готово\");"),
            ApiEntry("console.warn(...values)", "Предупреждение (жёлтый).", "console.warn(\"Медленно\");"),
            ApiEntry("console.error(...values)", "Ошибка (красный).", "console.error(new Error(\"Упс\"));"),
        ),
    ),
    ApiSection(
        "http",
        "HTTP-запросы через OkHttp. Сетевая ошибка и тайм-аут бросают исключения NetworkError / TimeoutError. " +
            "Ответ: { status, ok, url, headers, text, json() }. Размер ответа — до 20 МБ.",
        listOf(
            ApiEntry(
                "await http.get(url, { headers, timeoutMs })",
                "GET-запрос.",
                "const r = await http.get(\"https://api.github.com/zen\");\nconsole.log(r.status, r.text);",
            ),
            ApiEntry(
                "await http.post(url, body, { headers, json })",
                "POST-запрос. Объект в body (или json: true) отправляется как JSON.",
                "const r = await http.post(\"https://httpbin.org/post\", { name: \"Иван\" });\nconsole.log(r.json().json);",
            ),
            ApiEntry(
                "await http.request({ method, url, headers, body, timeoutMs })",
                "Произвольный запрос (PUT, DELETE, PATCH…). timeoutMs по умолчанию 30000.",
                "try {\n  const r = await http.request({ method: \"DELETE\", url: \"https://httpbin.org/delete\" });\n  console.log(r.ok);\n} catch (e) {\n  console.error(e.name, e.message);\n}",
            ),
            ApiEntry(
                "await fetch(url, { method, headers, body })",
                "Упрощённый fetch как в браузере: { ok, status, url, headers.get(name), text(), json() }; " +
                    "text() и json() возвращают Promise.",
                "const r = await fetch(\"https://api.github.com/zen\");\nconsole.log(await r.text());",
            ),
        ),
    ),
    ApiSection(
        "fs",
        "Файлы в песочнице приложения (filesDir/script-data), общей для всех скриптов. Выйти за её пределы " +
            "через «..» нельзя. fs.cache.* — то же самое в кэше (система может очистить его).",
        listOf(
            ApiEntry("fs.writeText(path, text)", "Записать файл (папки создаются автоматически).", "fs.writeText(\"notes/today.txt\", \"Купить хлеб\");"),
            ApiEntry("fs.readText(path)", "Прочитать файл (до 10 МБ). Нет файла — исключение NotFoundError.", "const t = fs.readText(\"notes/today.txt\");"),
            ApiEntry("fs.exists(path)", "Есть ли файл или папка.", "if (!fs.exists(\"cfg.json\")) fs.writeText(\"cfg.json\", \"{}\");"),
            ApiEntry("fs.list(path?)", "Имена в папке; у папок в конце «/».", "console.log(fs.list());"),
            ApiEntry("fs.remove(path)", "Удалить файл или папку целиком. Возвращает true, если удалено.", "fs.remove(\"notes\");"),
            ApiEntry("fs.mkdir(path)", "Создать папку.", "fs.mkdir(\"images\");"),
            ApiEntry("fs.cache.writeText(path, text)", "Те же функции для кэша.", "fs.cache.writeText(\"last.json\", JSON.stringify(data));"),
        ),
    ),
    ApiSection(
        "storage",
        "Хранилище «ключ → значение» отдельно для каждого скрипта. Значения — любые JSON-совместимые данные (до 5 МБ).",
        listOf(
            ApiEntry("storage.get(key, fallback?)", "Значение или fallback (по умолчанию null).", "const n = storage.get(\"count\", 0);"),
            ApiEntry("storage.set(key, value)", "Сохранить значение.", "storage.set(\"count\", n + 1);"),
            ApiEntry("storage.remove(key)", "Удалить ключ.", "storage.remove(\"count\");"),
            ApiEntry("storage.keys()", "Список ключей.", "console.log(storage.keys());"),
        ),
    ),
    ApiSection(
        "keychain",
        "Секреты (токены, пароли API), зашифрованные ключом Android Keystore. Общие для всех скриптов. " +
            "Отсутствующий ключ возвращает null.",
        listOf(
            ApiEntry("keychain.set(key, value)", "Сохранить строку.", "keychain.set(\"token\", \"abc123\");"),
            ApiEntry("keychain.get(key)", "Строка или null.", "const token = keychain.get(\"token\");"),
            ApiEntry("keychain.has(key)", "Есть ли ключ.", "if (!keychain.has(\"token\")) {\n  const t = await ui.prompt({ title: \"Токен\" });\n  if (t) keychain.set(\"token\", t);\n}"),
            ApiEntry("keychain.remove(key)", "Удалить ключ.", "keychain.remove(\"token\");"),
        ),
    ),
    ApiSection(
        "notify",
        "Уведомления. На Android 13+ при первом вызове из приложения появится запрос разрешения. " +
            "В фоне (виджет, плитка, расписание) запросить разрешение нельзя — тогда вернётся false.",
        listOf(
            ApiEntry(
                "await notify.show({ title, body, id, channel })",
                "Показать уведомление. id — чтобы заменять прежнее, channel — имя отдельного канала. Возвращает true/false.",
                "const ok = await notify.show({ title: \"Готово\", body: \"Скрипт завершён\", id: 1 });",
            ),
        ),
    ),
    ApiSection(
        "clipboard",
        "Буфер обмена. Android 10+ разрешает читать буфер только приложению на экране: из виджета, " +
            "плитки или по расписанию getText() вернёт null. Запись работает всегда.",
        listOf(
            ApiEntry("await clipboard.getText()", "Текст из буфера или null.", "const t = await clipboard.getText();"),
            ApiEntry("await clipboard.setText(text)", "Скопировать текст.", "await clipboard.setText(\"Привет\");"),
        ),
    ),
    ApiSection(
        "device",
        "Сведения об устройстве. batteryLevel, isCharging, isDarkMode, networkType и screen читаются заново при каждом обращении.",
        listOf(
            ApiEntry(
                "device.model / manufacturer / brand / androidVersion / sdk / locale",
                "Модель, производитель, бренд, версия Android, уровень API, язык системы.",
                "console.log(device.manufacturer, device.model, device.androidVersion);",
            ),
            ApiEntry(
                "device.batteryLevel / isCharging",
                "Заряд в процентах и идёт ли зарядка.",
                "if (device.batteryLevel < 20 && !device.isCharging) console.warn(\"Подзарядите телефон\");",
            ),
            ApiEntry(
                "device.isDarkMode / networkType / screen",
                "Тёмная тема; сеть: \"wifi\" | \"cellular\" | \"ethernet\" | \"vpn\" | \"other\" | \"none\"; screen: { width, height, density } в пикселях.",
                "console.log(device.networkType, device.screen.width);",
            ),
            ApiEntry(
                "device.timeZone / utcOffsetMinutes",
                "Часовой пояс системы (например, \"Asia/Almaty\") и текущее смещение от UTC в минутах.",
                "console.log(device.timeZone, device.utcOffsetMinutes / 60);",
            ),
        ),
    ),
    ApiSection(
        "ui",
        "Диалоги поверх экрана запуска. В фоне (виджет, плитка, расписание) ui.alert/prompt/table бросают " +
            "UiUnavailableError. Ожидание ответа пользователя не считается в тайм-ауте.",
        listOf(
            ApiEntry(
                "await ui.alert({ title, message, buttons })",
                "Возвращает индекс нажатой кнопки или -1, если диалог закрыт.",
                "const i = await ui.alert({ title: \"Удалить?\", buttons: [\"Да\", \"Нет\"] });\nif (i === 0) console.log(\"удаляем\");",
            ),
            ApiEntry(
                "await ui.prompt({ title, hint, default })",
                "Ввод строки. Возвращает строку или null при отмене.",
                "const name = await ui.prompt({ title: \"Имя\", default: \"Иван\" });",
            ),
            ApiEntry(
                "await ui.table(rows, { title })",
                "Список строк {title, subtitle} (или просто строк). Возвращает индекс выбранной или null.",
                "const i = await ui.table([\n  { title: \"Москва\", subtitle: \"55.75, 37.61\" },\n  \"Алматы\",\n], { title: \"Город\" });",
            ),
            ApiEntry("ui.toast(text)", "Короткое всплывающее сообщение (работает и в фоне).", "ui.toast(\"Сохранено\");"),
        ),
    ),
    ApiSection(
        "app",
        "Контекст запуска и действия приложения.",
        listOf(
            ApiEntry(
                "app.runSource",
                "Откуда запущен скрипт: \"app\" | \"widget\" | \"shortcut\" | \"share\" | \"schedule\" | \"tile\".",
                "if (app.runSource === \"widget\") console.log(\"тихий режим\");",
            ),
            ApiEntry(
                "app.args",
                "Параметры запуска: для виджета { parameter, widgetId }, для «Поделиться» { text, subject }.",
                "const text = app.args.text || \"\";",
            ),
            ApiEntry("app.scriptName", "Название скрипта.", "console.log(app.scriptName);"),
            ApiEntry("app.openUrl(url)", "Открыть ссылку (https:, tel:, geo:…). Из фона Android может заблокировать.", "app.openUrl(\"https://ya.ru\");"),
            ApiEntry("app.share(text)", "Системное меню «Поделиться».", "app.share(\"Смотри, что нашёл\");"),
            ApiEntry("app.exit(value?)", "Завершить скрипт досрочно; value выводится в консоль.", "if (!data) app.exit(\"нет данных\");"),
        ),
    ),
    ApiSection(
        "widget",
        "Построение виджета главного экрана. Скрипт создаёт дерево и вызывает widget.set(w). " +
            "Ограничения Android: не больше 10 элементов в одном блоке, обновление не чаще раза в 15 минут, " +
            "картинки автоматически уменьшаются. Цвета: \"#RGB\", \"#RRGGBB\", \"#AARRGGBB\".",
        listOf(
            ApiEntry(
                "widget.family",
                "Размер виджета: \"small\" (2×2) | \"medium\" (4×2) | \"large\" (4×4).",
                "const big = widget.family === \"large\";",
            ),
            ApiEntry(
                "widget.create({ background, padding, url, gap, align })",
                "background — цвет или градиент { colors: [...], angle } (0° — слева направо, 90° — сверху вниз). " +
                    "url — что открыть по нажатию (иначе откроется приложение).",
                "const w = widget.create({ background: { colors: [\"#ff512f\", \"#dd2476\"], angle: 45 }, padding: 12 });",
            ),
            ApiEntry(
                "w.text(str, { size, weight, color, maxLines, align, mono })",
                "Текст. weight: \"bold\" | \"normal\"; align: \"start\" | \"center\" | \"end\"; mono: true — моноширинный шрифт.",
                "w.text(\"Привет\", { size: 20, weight: \"bold\", color: \"#ffffff\" });",
            ),
            ApiEntry(
                "w.spacer(height?)",
                "Отступ. Без аргумента — гибкий: занимает всё свободное место (прижимает элементы к краю).",
                "w.spacer();\nw.text(\"внизу\");",
            ),
            ApiEntry(
                "w.image(urlOrBase64, { width, height, cornerRadius })",
                "Картинка по URL или base64 (можно data:image/png;base64,...). Скачивается и уменьшается на телефоне.",
                "w.image(\"https://picsum.photos/200\", { width: 48, height: 48, cornerRadius: 24 });",
            ),
            ApiEntry(
                "w.ring(progress, { size, thickness, color, track, label, labelColor, labelSize })",
                "Кольцо прогресса (progress 0…1) с подписью в центре. Рисуется картинкой на телефоне.",
                "w.ring(0.24, { size: 64, color: \"#10A37F\", label: \"24%\" });",
            ),
            ApiEntry(
                "w.progress(value, { color, track, height, width })",
                "Полоса прогресса (value 0…1) на всю ширину блока или шириной width. height по умолчанию 6. " +
                    "Цвета применяются на Android 12+, ниже — цвета системы.",
                "w.progress(0.7, { color: \"#10A37F\", track: \"#333333\", height: 8 });",
            ),
            ApiEntry(
                "w.divider({ color, thickness })",
                "Линия-разделитель: в столбце горизонтальная, в строке вертикальная. thickness по умолчанию 1.",
                "w.divider({ color: \"#33FFFFFF\" });",
            ),
            ApiEntry(
                "w.drawing(d, { width, height })",
                "Рисунок из draw.create() (см. раздел draw). По умолчанию размер равен размеру холста.",
                "const d = draw.create(100, 40);\nd.polyline([[0, 30], [50, 10], [100, 20]], { color: \"#10A37F\" });\nw.drawing(d, { width: 200, height: 80 });",
            ),
            ApiEntry(
                "w.button(label, { action, size, color, background, padding, cornerRadius })",
                "Кнопка внутри виджета, работает и в w.row()/w.column(). action: \"refresh\" (по умолчанию) — " +
                    "сразу перезапустить скрипт этого виджета, не открывая приложение и не дожидаясь планового " +
                    "обновления. Пока скрипт выполняется, на экране остаётся прежний виджет, а кнопки тускнеют и " +
                    "не реагируют на нажатия. background по умолчанию полупрозрачный белый (null — без фона), " +
                    "padding 6, cornerRadius 8 (скругление на Android 12+).",
                "w.row((r) => {\n  r.text(\"Курс\", { weight: \"bold\" });\n  r.spacer();\n  r.button(\"↻\", { action: \"refresh\", size: 14, color: \"#FFFFFF\" });\n}, { align: \"center\" });",
            ),
            ApiEntry(
                "w.row(fn, opts) / w.column(fn, opts)",
                "Горизонтальный/вертикальный блок. opts: gap, align (для row: \"top\" | \"center\" | \"bottom\"), " +
                    "background, padding, cornerRadius (скругление на Android 12+), fill: true — на всю ширину.",
                "w.row((r) => {\n  r.text(\"☀️\", { size: 24 });\n  r.spacer();\n  r.text(\"+21°\", { size: 24 });\n}, { align: \"center\", background: \"#22FFFFFF\", padding: 8, cornerRadius: 12 });",
            ),
            ApiEntry(
                "w.card(fn, { background, padding, cornerRadius, gap })",
                "Карточка: столбец на всю ширину с фоном (по умолчанию полупрозрачный белый), padding 12 и скруглением 16.",
                "w.card((c) => {\n  c.text(\"Задачи\", { weight: \"bold\" });\n  c.text(\"3 из 5\", { mono: true });\n}, { gap: 4 });",
            ),
            ApiEntry(
                "w.refreshAfter(minutes)",
                "Через сколько минут обновить виджет (15…1440, по умолчанию 30).",
                "w.refreshAfter(60);",
            ),
            ApiEntry("widget.set(w)", "Передать виджет на главный экран.", "widget.set(w);"),
            ApiEntry(
                "widget.supports(name)",
                "Есть ли в этой версии приложения элемент виджета (\"ring\", \"progress\", \"card\", \"drawing\", \"button\"…).",
                "if (!widget.supports(\"drawing\")) w.text(\"Обновите приложение\");",
            ),
        ),
    ),
    ApiSection(
        "draw",
        "Свободное рисование, как DrawContext в Scriptable: операции записываются и рендерятся в PNG на телефоне. " +
            "Координаты — dp холста (до 400×400), не больше 400 операций. Углы дуг: 0° — 12 часов, по часовой стрелке. " +
            "Для фигур color — заливка, stroke/strokeWidth — обводка; fill: false — только контур цветом color.",
        listOf(
            ApiEntry(
                "draw.create(width, height)",
                "Новый холст. d.width / d.height — его размер.",
                "const d = draw.create(120, 60);",
            ),
            ApiEntry(
                "d.rect(x, y, w, h, { color, radius, stroke, strokeWidth })",
                "Прямоугольник, radius — скругление углов.",
                "d.rect(0, 0, 120, 60, { color: \"#1C1C1C\", radius: 12 });",
            ),
            ApiEntry(
                "d.circle(cx, cy, r, { color, stroke, strokeWidth })",
                "Круг.",
                "d.circle(30, 30, 6, { color: \"#EF4444\" });",
            ),
            ApiEntry(
                "d.line(x1, y1, x2, y2, { color, width, cap })",
                "Отрезок. cap: \"butt\" (по умолчанию) | \"round\".",
                "d.line(0, 59, 120, 59, { color: \"#333333\" });",
            ),
            ApiEntry(
                "d.polyline([[x, y], ...], { color, width, cap })",
                "Ломаная (например, график-спарклайн). width по умолчанию 2, cap — \"round\".",
                "const pts = [3, 8, 5, 2, 9].map((v, i) => [i * 30, 60 - v * 6]);\nd.polyline(pts, { color: \"#10A37F\", width: 2 });",
            ),
            ApiEntry(
                "d.arc(cx, cy, r, startDeg, sweepDeg, { color, width, cap })",
                "Дуга окружности. Кольцо прогресса: дорожка на 360° и дуга на 360°·p.",
                "d.arc(30, 30, 24, 0, 360, { color: \"#333333\", width: 6 });\nd.arc(30, 30, 24, 0, 360 * 0.7, { color: \"#10A37F\", width: 6 });",
            ),
            ApiEntry(
                "d.path(svg, { color, stroke, strokeWidth, fill })",
                "SVG-путь из команд M L H V Q C Z (строчные — относительные координаты).",
                "d.path(\"M10 50 L30 10 L50 50 Z\", { color: \"#F5A524\" });",
            ),
            ApiEntry(
                "d.text(str, x, y, { size, color, bold, align, mono })",
                "Текст; y — базовая линия, align: \"left\" | \"center\" | \"right\" относительно x.",
                "d.text(\"70%\", 30, 35, { size: 14, bold: true, align: \"center\" });",
            ),
            ApiEntry(
                "await d.toBase64()",
                "PNG в base64: можно передать в w.image() или сохранить через fs.writeText().",
                "const png = await d.toBase64();\nw.image(png, { width: 120, height: 60 });",
            ),
        ),
    ),
    ApiSection(
        "format",
        "Форматирование дат и чисел. Даты — в языке и часовом поясе устройства.",
        listOf(
            ApiEntry(
                "format.date(msOrDate, pattern)",
                "Шаблон SimpleDateFormat: \"HH:mm\", \"d MMM, EEE\", \"dd.MM.yyyy\" (по умолчанию \"dd.MM.yyyy HH:mm\").",
                "console.log(format.date(Date.now(), \"d MMM, EEE HH:mm\"));",
            ),
            ApiEntry(
                "format.relative(msOrDate)",
                "Относительное время: \"через 2 ч 14 мин\", \"5 мин назад\", \"сейчас\".",
                "console.log(\"сброс \" + format.relative(resetAt));",
            ),
            ApiEntry(
                "format.number(n, digits?)",
                "Число с разделением разрядов узким пробелом и digits знаками после запятой.",
                "console.log(format.number(1234567.891, 2)); // 1 234 567,89",
            ),
        ),
    ),
)
