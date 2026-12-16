// Буфер обмена и уведомления.
// Важно: Android 10+ разрешает читать буфер обмена только приложению на экране,
// поэтому из виджета, плитки или по расписанию getText() вернёт null.

if (app.args.text) {
  // Скрипт запущен через «Поделиться» — текст пришёл в app.args.text.
  console.log("Получено через «Поделиться»:", app.args.text);
}

const text = app.args.text || (await clipboard.getText());

if (text) {
  const words = text.trim().split(/\s+/).filter(Boolean).length;
  const stats = `${text.length} символов, ${words} слов`;
  console.log("Текст:", text);
  console.info("Статистика:", stats);

  await clipboard.setText(text.toUpperCase());
  ui.toast("Текст скопирован в ВЕРХНЕМ РЕГИСТРЕ");

  const shown = await notify.show({ title: "Буфер обмена", body: stats, id: 1 });
  if (!shown) console.warn("Нет разрешения на уведомления — уведомление не показано");
} else {
  console.warn("Буфер обмена пуст или недоступен");
  await notify.show({ title: "Scriptable", body: "Скопируйте текст и запустите скрипт снова", id: 1 });
}
