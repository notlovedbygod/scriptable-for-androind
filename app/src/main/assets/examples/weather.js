// Виджет погоды на данных Open-Meteo (ключ API не нужен).
// Добавьте виджет Scriptable на главный экран и выберите этот скрипт.
// В параметре виджета можно указать «широта,долгота,название», например: 59.93,30.31,Питер

let lat = 55.7558;
let lon = 37.6173;
let place = "Москва";

const param = String(app.args.parameter || "").trim();
if (param) {
  const [a, b, ...rest] = param.split(",");
  if (!isNaN(parseFloat(a)) && !isNaN(parseFloat(b))) {
    lat = parseFloat(a);
    lon = parseFloat(b);
    place = rest.join(",").trim() || "Моё место";
  }
}

const url = "https://api.open-meteo.com/v1/forecast" +
  `?latitude=${lat}&longitude=${lon}` +
  "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m" +
  "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=3";

const CODES = {
  0: ["☀️", "Ясно"], 1: ["🌤️", "Почти ясно"], 2: ["⛅", "Переменная облачность"], 3: ["☁️", "Пасмурно"],
  45: ["🌫️", "Туман"], 48: ["🌫️", "Изморозь"], 51: ["🌦️", "Морось"], 53: ["🌦️", "Морось"],
  55: ["🌦️", "Сильная морось"], 61: ["🌧️", "Небольшой дождь"], 63: ["🌧️", "Дождь"], 65: ["🌧️", "Ливень"],
  71: ["🌨️", "Небольшой снег"], 73: ["🌨️", "Снег"], 75: ["❄️", "Снегопад"], 80: ["🌦️", "Ливни"],
  81: ["🌧️", "Ливни"], 82: ["⛈️", "Сильные ливни"], 95: ["⛈️", "Гроза"], 96: ["⛈️", "Гроза с градом"],
  99: ["⛈️", "Гроза с градом"],
};
const describe = (code) => CODES[code] || ["🌡️", "Код " + code];
const DAYS = ["Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб"];
const pad = (n) => String(n).padStart(2, "0");

let data;
try {
  const res = await http.get(url, { timeoutMs: 15000 });
  if (!res.ok) throw new Error("HTTP " + res.status);
  data = res.json();
  storage.set("lastWeather", data);
} catch (e) {
  console.warn("Сеть недоступна, показываю сохранённые данные:", e.message);
  data = storage.get("lastWeather");
  if (!data) throw e;
}

const cur = data.current;
const [icon, text] = describe(cur.weather_code);
const temp = Math.round(cur.temperature_2m);

const w = widget.create({
  background: { colors: ["#1e3c72", "#2a5298"], angle: 90 },
  padding: 14,
  url: "https://open-meteo.com",
});
w.text(place, { size: 13, color: "#BBDEFB", maxLines: 1 });
w.row((r) => {
  r.text(icon, { size: 28 });
  r.text(`${temp}°`, { size: 32, weight: "bold", color: "#FFFFFF" });
}, { gap: 8, align: "center" });
w.text(text, { size: 13, color: "#E3F2FD", maxLines: 1 });

if (widget.family !== "small") {
  w.text(
    `Ощущается как ${Math.round(cur.apparent_temperature)}°, ветер ${Math.round(cur.wind_speed_10m)} км/ч`,
    { size: 12, color: "#E3F2FD", maxLines: 2 },
  );
}

if (widget.family === "large") {
  w.spacer(8);
  const d = data.daily;
  for (let i = 0; i < d.time.length; i++) {
    const day = i === 0 ? "Сегодня" : DAYS[new Date(d.time[i]).getUTCDay()];
    w.row((r) => {
      r.text(day, { size: 13, color: "#FFFFFF" });
      r.spacer();
      r.text(`${Math.round(d.temperature_2m_min[i])}° … ${Math.round(d.temperature_2m_max[i])}°`, {
        size: 13,
        color: "#FFFFFF",
      });
    });
  }
}

w.spacer();
const now = new Date();
w.text(`Обновлено в ${pad(now.getHours())}:${pad(now.getMinutes())}`, { size: 10, color: "#90CAF9" });
w.refreshAfter(30);
widget.set(w);

console.log(`${place}: ${temp}°, ${text}`);
