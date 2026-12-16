// Лимиты Codex (подписка ChatGPT): 5-часовое окно и недельный лимит.
// Данные берутся с неофициального эндпоинта chatgpt.com/backend-api/wham/usage,
// которым пользуется сам Codex. OpenAI может его изменить — тогда скрипт сообщит об ошибке.
//
// Токен: войдите в chatgpt.com в браузере, откройте https://chatgpt.com/api/auth/session
// и скопируйте значение "accessToken". Запустите этот скрипт в приложении и вставьте его.
// Токен хранится зашифрованным в keychain и живёт примерно 1–2 недели.

const TOKEN_KEY = "chatgpt_access_token";
const CACHE_KEY = "codex_usage";
const USAGE_URL = "https://chatgpt.com/backend-api/wham/usage";
const SESSION_URL = "https://chatgpt.com/api/auth/session";

const COLORS = {
  bg: "#212121",
  text: "#ECECEC",
  muted: "#9B9B9B",
  track: "#3A3A3A",
  ok: "#ECECEC",
  warn: "#F5A524",
  full: "#EF4444",
};

// ---------- токен ----------

function base64UrlDecode(input) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  const clean = input.replace(/-/g, "+").replace(/_/g, "/").replace(/[^A-Za-z0-9+/]/g, "");
  let bits = 0, value = 0;
  const bytes = [];
  for (const ch of clean) {
    value = (value << 6) | alphabet.indexOf(ch);
    bits += 6;
    if (bits >= 8) {
      bits -= 8;
      bytes.push((value >> bits) & 0xff);
    }
  }
  // UTF-8 → строка
  return decodeURIComponent(bytes.map((b) => "%" + b.toString(16).padStart(2, "0")).join(""));
}

/** Достаёт chatgpt_account_id из JWT; без него эндпоинт иногда отвечает 403. */
function accountIdFrom(token) {
  try {
    const payload = JSON.parse(base64UrlDecode(token.split(".")[1] || ""));
    return payload["https://api.openai.com/auth"]?.chatgpt_account_id ?? null;
  } catch (e) {
    return null;
  }
}

function cleanToken(raw) {
  let t = String(raw || "").trim().replace(/^Bearer\s+/i, "");
  // Вставили весь JSON из /api/auth/session — вытащим accessToken сами.
  if (t.startsWith("{")) {
    try { t = JSON.parse(t).accessToken || ""; } catch (e) { t = ""; }
  }
  return t.replace(/^"|"$/g, "");
}

async function askToken() {
  const raw = await ui.prompt({
    title: "Токен ChatGPT",
    hint: "accessToken из chatgpt.com/api/auth/session",
  });
  if (raw === null) return null;
  const token = cleanToken(raw);
  if (token.split(".").length !== 3) {
    await ui.alert({ title: "Не похоже на токен", message: "Нужно значение accessToken (длинная строка из трёх частей через точку)." });
    return null;
  }
  keychain.set(TOKEN_KEY, token);
  return token;
}

// ---------- данные ----------

function parseWindow(w, fetchedAt) {
  if (!w || typeof w.used_percent !== "number") return null;
  const resetAt = typeof w.reset_at === "number"
    ? w.reset_at * 1000
    : fetchedAt + (Number(w.reset_after_seconds) || 0) * 1000;
  return { used: Math.max(0, Math.min(100, w.used_percent)), resetAt };
}

async function fetchUsage(token) {
  const headers = {
    Authorization: "Bearer " + token,
    Accept: "application/json",
    "User-Agent": "codex_cli_rs",
  };
  const account = accountIdFrom(token);
  if (account) headers["ChatGPT-Account-Id"] = account;

  const res = await http.get(USAGE_URL, { headers, timeoutMs: 15000 });
  if (res.status === 401 || res.status === 403) {
    const err = new Error("Токен истёк — запустите скрипт в приложении и вставьте новый");
    err.expired = true;
    throw err;
  }
  if (!res.ok) throw new Error("ChatGPT ответил HTTP " + res.status);

  const body = res.json();
  const fetchedAt = Date.now();
  const rl = body.rate_limit || {};
  const data = {
    plan: body.plan_type || "",
    session: parseWindow(rl.primary_window, fetchedAt),
    weekly: parseWindow(rl.secondary_window, fetchedAt),
    fetchedAt,
  };
  if (!data.session && !data.weekly) throw new Error("В ответе нет данных о лимитах");
  storage.set(CACHE_KEY, data);
  return data;
}

// ---------- форматирование ----------

function shortLeft(ms) {
  const min = Math.max(0, Math.round(ms / 60000));
  if (min < 60) return min + " мин";
  const h = Math.floor(min / 60);
  if (h < 24) return h + " ч";
  return Math.floor(h / 24) + " д";
}

function longLeft(ms) {
  const min = Math.max(0, Math.round(ms / 60000));
  const d = Math.floor(min / 1440), h = Math.floor((min % 1440) / 60), m = min % 60;
  if (d > 0) return h ? `${d} д ${h} ч` : `${d} д`;
  if (h > 0) return m ? `${h} ч ${m} мин` : `${h} ч`;
  return `${m} мин`;
}

const ringColor = (used) => (used >= 100 ? COLORS.full : used >= 80 ? COLORS.warn : COLORS.ok);
const planName = (p) => (p ? p.charAt(0).toUpperCase() + p.slice(1) : "");

// ---------- виджет ----------

function messageWidget(title, text) {
  const w = widget.create({ background: COLORS.bg, padding: 16, url: "https://chatgpt.com/codex" });
  w.text(title, { size: 15, weight: "bold", color: COLORS.text });
  w.spacer(6);
  w.text(text, { size: 12, color: COLORS.muted, maxLines: 5 });
  return w;
}

function buildWidget(data, stale) {
  const family = widget.family;
  const ringSize = family === "small" ? 56 : family === "medium" ? 64 : 92;
  const now = Date.now();

  const w = widget.create({ background: COLORS.bg, padding: family === "small" ? 14 : 16, url: "https://chatgpt.com/codex" });

  w.row((r) => {
    r.text("Codex", { size: family === "large" ? 18 : 16, weight: "bold", color: COLORS.text });
    r.spacer();
    if (family !== "small") r.text(planName(data.plan), { size: 12, color: COLORS.muted });
  }, { align: "center" });

  w.spacer();

  const column = (r, win, title, subtitle) => {
    r.column((c) => {
      if (!win) {
        c.ring(0, { size: ringSize, track: COLORS.track, label: "—", labelColor: COLORS.muted });
        c.text(title, { size: 12, color: COLORS.text, align: "center", maxLines: 1 });
        return;
      }
      const left = win.resetAt - now;
      c.ring(win.used / 100, {
        size: ringSize,
        thickness: family === "large" ? 8 : 6,
        color: ringColor(win.used),
        track: COLORS.track,
        label: Math.round(win.used) + "%",
        labelColor: COLORS.text,
        labelSize: family === "large" ? 20 : 14,
      });
      c.spacer(6);
      c.text(title, { size: family === "small" ? 11 : 12, color: COLORS.text, align: "center", maxLines: 1 });
      if (family !== "small") c.text(subtitle, { size: 11, color: COLORS.text, align: "center", maxLines: 1 });
      c.text(left > 0 ? (family === "small" ? shortLeft(left) : "сброс через " + longLeft(left)) : "сброшено",
        { size: 11, color: COLORS.muted, align: "center", maxLines: 1 });
      if (family === "large") {
        c.text("осталось " + Math.max(0, 100 - Math.round(win.used)) + "%", { size: 11, color: COLORS.muted, align: "center", maxLines: 1 });
      }
    }, { align: "center" });
  };

  w.row((r) => {
    r.spacer();
    column(r, data.session, family === "small" ? "5 часов" : "Окно 5 ч", "текущая сессия");
    r.spacer();
    column(r, data.weekly, "Неделя", "все модели");
    r.spacer();
  }, { align: "top" });

  w.spacer();

  if (stale) {
    w.text("нет связи · данные " + shortLeft(now - data.fetchedAt) + " назад", { size: 10, color: COLORS.muted, align: "center", maxLines: 1 });
  }

  w.refreshAfter(15);
  return w;
}

// ---------- запуск ----------

let token = keychain.get(TOKEN_KEY);
const interactive = app.runSource === "app";

if (interactive) {
  if (!token) {
    await ui.alert({
      title: "Нужен токен ChatGPT",
      message: "1. Войдите в chatgpt.com в браузере.\n2. Откройте chatgpt.com/api/auth/session.\n3. Скопируйте значение accessToken (можно весь текст страницы).\n\nТокен хранится зашифрованным и никуда, кроме chatgpt.com, не отправляется.",
      buttons: ["Открыть страницу", "У меня уже скопирован"],
    }).then((i) => { if (i === 0) app.openUrl(SESSION_URL); });
    token = await askToken();
    if (!token) app.exit();
  } else {
    const choice = await ui.alert({
      title: "Лимиты Codex",
      message: "Токен сохранён.",
      buttons: ["Проверить", "Заменить токен", "Удалить токен"],
    });
    if (choice === 1) {
      token = await askToken();
      if (!token) app.exit();
    } else if (choice === 2) {
      keychain.remove(TOKEN_KEY);
      ui.toast("Токен удалён");
      app.exit();
    } else if (choice < 0) {
      app.exit();
    }
  }
}

if (!token) {
  widget.set(messageWidget("Codex", "Откройте этот скрипт в приложении и вставьте токен ChatGPT."));
} else {
  try {
    const data = await fetchUsage(token);
    widget.set(buildWidget(data, false));
    const line = (name, win) => win ? `${name}: ${Math.round(win.used)}%, сброс через ${longLeft(win.resetAt - Date.now())}` : `${name}: нет данных`;
    console.log(line("5 ч", data.session));
    console.log(line("Неделя", data.weekly));
    if (interactive) {
      await ui.alert({ title: "Codex " + planName(data.plan), message: line("Окно 5 ч", data.session) + "\n" + line("Неделя", data.weekly) });
    }
  } catch (e) {
    const cached = storage.get(CACHE_KEY);
    if (e.expired || !cached) {
      widget.set(messageWidget("Codex", e.message));
    } else {
      console.warn("Показываю сохранённые данные:", e.message);
      widget.set(buildWidget(cached, true));
    }
    if (interactive) throw e;
  }
}
