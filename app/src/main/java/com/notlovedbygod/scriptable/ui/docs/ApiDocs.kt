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
                "w.text(str, { size, weight, color, maxLines, align })",
                "Текст. weight: \"bold\" | \"normal\"; align: \"start\" | \"center\" | \"end\".",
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
                "w.row(fn, { gap, align }) / w.column(fn, { gap, align })",
                "Горизонтальный/вертикальный блок. Для row align: \"top\" | \"center\" | \"bottom\".",
                "w.row((r) => {\n  r.text(\"☀️\", { size: 24 });\n  r.spacer();\n  r.text(\"+21°\", { size: 24 });\n}, { align: \"center\" });",
            ),
            ApiEntry(
                "w.refreshAfter(minutes)",
                "Через сколько минут обновить виджет (15…1440, по умолчанию 30).",
                "w.refreshAfter(60);",
            ),
            ApiEntry("widget.set(w)", "Передать виджет на главный экран.", "widget.set(w);"),
        ),
    ),
)
