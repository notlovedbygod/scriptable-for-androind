// Привет! Это пример скрипта Scriptable.
// Нажмите ▶ вверху, чтобы запустить его. Документация по API — в меню «Справка».

console.log("Привет из Scriptable!");
console.info("Устройство:", device.manufacturer, device.model, "· Android", device.androidVersion);
console.warn("Батарея:", device.batteryLevel + "%", device.isCharging ? "(заряжается)" : "");

const answers = ["Отлично", "Нормально", "Так себе"];
const choice = await ui.alert({
  title: "Привет!",
  message: "Это ваш первый скрипт. Как дела?",
  buttons: answers,
});
console.log("Вы выбрали:", choice >= 0 ? answers[choice] : "ничего");

const name = await ui.prompt({
  title: "Как вас зовут?",
  hint: "Имя",
  default: storage.get("name", ""),
});
if (name) {
  storage.set("name", name);
  ui.toast(`Рад знакомству, ${name}!`);
}

const visits = storage.get("visits", 0) + 1;
storage.set("visits", visits);
console.log(`Скрипт запускался ${visits} раз(а)`);
console.log("Объекты выводятся как JSON:", { visits, name, source: app.runSource });
