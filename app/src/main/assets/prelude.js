// Scriptable prelude: строит удобный JS API поверх двух нативных функций,
// которые определяет Kotlin (см. NativeRegistry.kt):
//   __call(name, argsJson)        — синхронный вызов, возвращает JSON-конверт
//   __acall(name, argsJson)       — асинхронный вызов (Promise), тоже JSON-конверт
// Конверт: {"ok":true,"v":<значение>} или {"ok":false,"e":"сообщение","n":"ИмяОшибки"}.
// Kotlin никогда не бросает исключения через границу JNI: ошибки превращаются здесь
// в обычные JS-исключения, которые скрипт может поймать через try/catch.
"use strict";
(function () {
  const nativeCall = globalThis.__call;
  const nativeCallAsync = globalThis.__acall;

  function unwrap(raw) {
    const r = JSON.parse(raw);
    if (r.ok) return r.v === undefined ? null : r.v;
    const err = new Error(r.e);
    if (r.n) err.name = r.n;
    throw err;
  }

  function call(name, ...args) {
    return unwrap(nativeCall(name, JSON.stringify(args)));
  }

  async function callAsync(name, ...args) {
    return unwrap(await nativeCallAsync(name, JSON.stringify(args)));
  }

  const ctx = call("app.context");

  // Неизвестное свойство API (опечатка или функция из более новой версии приложения) бросает
  // понятную ошибку вместо «undefined is not a function». Оборачиваются только объекты API,
  // данные (дерево виджета, ответы) — никогда.
  const PASS_THROUGH = new Set(["then", "toJSON"]);
  function strict(ns, target) {
    return new Proxy(target, {
      get: function (t, prop, receiver) {
        if (typeof prop === "symbol" || PASS_THROUGH.has(prop) || prop in t) return Reflect.get(t, prop, receiver);
        throw new TypeError("Функция " + ns + "." + String(prop) + " недоступна в этой версии приложения.");
      },
    });
  }

  // ---------------------------------------------------------------- console
  function formatValue(v) {
    if (typeof v === "string") return v;
    if (v === undefined) return "undefined";
    if (v instanceof Error) {
      const head = v.name + ": " + v.message;
      return v.stack ? head + "\n" + v.stack : head;
    }
    if (typeof v === "function") return "[Function " + (v.name || "anonymous") + "]";
    if (typeof v === "object" && v !== null) {
      try {
        const seen = new WeakSet();
        return JSON.stringify(v, function (key, value) {
          if (typeof value === "object" && value !== null) {
            if (seen.has(value)) return "[Circular]";
            seen.add(value);
          }
          if (typeof value === "bigint") return value.toString();
          if (typeof value === "function") return "[Function]";
          return value;
        }, 2);
      } catch (e) {
        return String(v);
      }
    }
    return String(v);
  }

  function logger(level) {
    return function (...args) {
      call("console.log", level, args.map(formatValue).join(" "));
    };
  }

  globalThis.console = {
    log: logger("log"),
    info: logger("info"),
    debug: logger("log"),
    warn: logger("warn"),
    error: logger("error"),
  };

  // ---------------------------------------------------------------- timers
  const cancelledTimers = new Set();
  let timerSeq = 0;

  globalThis.sleep = function (ms) {
    return callAsync("timer.sleep", Number(ms) || 0);
  };

  globalThis.setTimeout = function (fn, ms, ...args) {
    const id = ++timerSeq;
    callAsync("timer.sleep", Number(ms) || 0).then(function () {
      if (cancelledTimers.delete(id)) return;
      fn(...args);
    });
    return id;
  };

  globalThis.clearTimeout = function (id) {
    if (id) cancelledTimers.add(id);
  };

  // ---------------------------------------------------------------- http
  function hasHeader(headers, name) {
    const lower = name.toLowerCase();
    return Object.keys(headers).some(function (k) { return k.toLowerCase() === lower; });
  }

  function makeResponse(r) {
    return {
      status: r.status,
      ok: r.status >= 200 && r.status < 300,
      url: r.url,
      headers: r.headers,
      text: r.text,
      json: function () { return JSON.parse(r.text); },
    };
  }

  const http = {
    request: async function (opts) {
      if (!opts || !opts.url) throw new TypeError("http.request: не указан url");
      const headers = Object.assign({}, opts.headers || {});
      let body = opts.body;
      if (body !== undefined && body !== null && (opts.json || typeof body === "object")) {
        body = JSON.stringify(body);
        if (!hasHeader(headers, "content-type")) headers["Content-Type"] = "application/json; charset=utf-8";
      }
      const r = await callAsync("http.request", {
        method: String(opts.method || "GET").toUpperCase(),
        url: String(opts.url),
        headers: headers,
        body: body === undefined || body === null ? null : String(body),
        timeoutMs: Number(opts.timeoutMs) || 30000,
      });
      return makeResponse(r);
    },
    get: function (url, opts) {
      return http.request(Object.assign({}, opts || {}, { method: "GET", url: url }));
    },
    post: function (url, body, opts) {
      return http.request(Object.assign({}, opts || {}, { method: "POST", url: url, body: body }));
    },
  };
  globalThis.http = strict("http", http);

  // fetch в стиле браузера поверх http.request.
  globalThis.fetch = async function (input, init) {
    const o = init || {};
    const r = await http.request({
      method: o.method || "GET",
      url: String(input),
      headers: o.headers || {},
      body: o.body,
      timeoutMs: o.timeoutMs,
    });
    const headers = Object.assign({}, r.headers);
    Object.defineProperty(headers, "get", {
      enumerable: false,
      value: function (name) {
        const v = r.headers[String(name).toLowerCase()];
        return v === undefined ? null : v;
      },
    });
    return {
      ok: r.ok,
      status: r.status,
      url: r.url,
      headers: headers,
      text: async function () { return r.text; },
      json: async function () { return JSON.parse(r.text); },
    };
  };

  // ---------------------------------------------------------------- fs
  function fsArea(area) {
    return {
      readText: function (path) { return call("fs.readText", area, String(path)); },
      writeText: function (path, text) { call("fs.writeText", area, String(path), String(text)); },
      exists: function (path) { return call("fs.exists", area, String(path)); },
      list: function (path) { return call("fs.list", area, path === undefined ? "" : String(path)); },
      remove: function (path) { return call("fs.remove", area, String(path)); },
      mkdir: function (path) { call("fs.mkdir", area, String(path)); },
    };
  }
  const fs = fsArea("data");
  fs.cache = strict("fs.cache", fsArea("cache"));
  globalThis.fs = strict("fs", fs);

  // ---------------------------------------------------------------- storage
  globalThis.storage = strict("storage", {
    get: function (key, fallback) {
      const v = call("storage.get", String(key));
      return v === null ? (fallback === undefined ? null : fallback) : v;
    },
    set: function (key, value) { call("storage.set", String(key), value === undefined ? null : value); },
    remove: function (key) { call("storage.remove", String(key)); },
    keys: function () { return call("storage.keys"); },
  });

  // ---------------------------------------------------------------- keychain
  globalThis.keychain = strict("keychain", {
    get: function (key) { return call("keychain.get", String(key)); },
    set: function (key, value) { call("keychain.set", String(key), String(value)); },
    remove: function (key) { call("keychain.remove", String(key)); },
    has: function (key) { return call("keychain.has", String(key)); },
  });

  // ---------------------------------------------------------------- notify
  globalThis.notify = strict("notify", {
    show: function (opts) {
      const o = opts || {};
      return callAsync("notify.show", {
        title: String(o.title === undefined ? "" : o.title),
        body: String(o.body === undefined ? "" : o.body),
        id: o.id === undefined || o.id === null ? null : Math.trunc(Number(o.id)),
        channel: o.channel === undefined || o.channel === null ? null : String(o.channel),
      });
    },
  });

  // ---------------------------------------------------------------- clipboard
  globalThis.clipboard = strict("clipboard", {
    getText: function () { return callAsync("clipboard.getText"); },
    setText: function (text) { return callAsync("clipboard.setText", String(text)); },
  });

  // ---------------------------------------------------------------- device
  const staticInfo = call("device.static");
  const device = Object.assign({}, staticInfo);
  ["batteryLevel", "isCharging", "isDarkMode", "networkType", "screen", "timeZone", "utcOffsetMinutes"].forEach(function (name) {
    Object.defineProperty(device, name, {
      enumerable: true,
      get: function () { return call("device.dynamic")[name]; },
    });
  });
  globalThis.device = strict("device", device);

  // ---------------------------------------------------------------- ui
  globalThis.ui = strict("ui", {
    alert: function (opts) {
      const o = opts || {};
      const buttons = Array.isArray(o.buttons) && o.buttons.length > 0 ? o.buttons.map(String) : ["OK"];
      return callAsync("ui.alert", {
        title: String(o.title === undefined ? "" : o.title),
        message: String(o.message === undefined ? "" : o.message),
        buttons: buttons,
      });
    },
    prompt: function (opts) {
      const o = opts || {};
      return callAsync("ui.prompt", {
        title: String(o.title === undefined ? "" : o.title),
        hint: String(o.hint === undefined ? "" : o.hint),
        defaultValue: String(o.default === undefined || o.default === null ? "" : o.default),
      });
    },
    table: function (rows, opts) {
      if (!Array.isArray(rows)) throw new TypeError("ui.table: ожидается массив строк");
      const o = opts || {};
      return callAsync("ui.table", {
        title: String(o.title === undefined ? "" : o.title),
        rows: rows.map(function (r) {
          if (typeof r === "string") return { title: r, subtitle: "" };
          return {
            title: String(r.title === undefined ? "" : r.title),
            subtitle: String(r.subtitle === undefined ? "" : r.subtitle),
          };
        }),
      });
    },
    toast: function (text) { call("ui.toast", String(text)); },
  });

  // ---------------------------------------------------------------- app
  globalThis.app = strict("app", {
    args: ctx.args,
    runSource: ctx.runSource,
    scriptName: ctx.scriptName,
    openUrl: function (url) { call("app.openUrl", String(url)); },
    share: function (text) { call("app.share", String(text)); },
    exit: function (value) { call("app.exit", value === undefined ? null : value); },
  });

  // ---------------------------------------------------------------- общие помощники
  function colorOrNull(c) {
    return c === undefined || c === null ? null : String(c);
  }

  function numOr(v, fallback) {
    const n = Number(v);
    return v === undefined || v === null || !isFinite(n) ? fallback : n;
  }

  function finite(v, what) {
    const n = Number(v);
    if (!isFinite(n)) throw new TypeError(what + ": ожидается конечное число, получено " + String(v));
    return n;
  }

  // ---------------------------------------------------------------- draw
  const MAX_DRAW_SIZE = 400;
  const MAX_DRAW_OPS = 400;

  function makeDrawing(width, height) {
    const cw = Number(width);
    const ch = Number(height);
    if (!(cw > 0) || !(ch > 0) || !isFinite(cw) || !isFinite(ch)) {
      throw new TypeError("draw.create(width, height): размеры — положительные числа (до " + MAX_DRAW_SIZE + ")");
    }
    const state = {
      canvasWidth: Math.min(cw, MAX_DRAW_SIZE),
      canvasHeight: Math.min(ch, MAX_DRAW_SIZE),
      ops: [],
    };
    let self = null;

    function push(op) {
      if (state.ops.length >= MAX_DRAW_OPS) {
        throw new RangeError("draw: не больше " + MAX_DRAW_OPS + " операций в одном рисунке");
      }
      state.ops.push(op);
      return self;
    }

    function shapeStyle(o) {
      return {
        color: colorOrNull(o.color),
        stroke: colorOrNull(o.stroke),
        strokeWidth: numOr(o.strokeWidth, 1),
        fill: o.fill !== false,
      };
    }

    function lineStyle(o, defaultWidth, defaultCap) {
      return {
        color: colorOrNull(o.color),
        strokeWidth: numOr(o.width, defaultWidth),
        cap: String(o.cap || defaultCap),
      };
    }

    const d = {
      width: state.canvasWidth,
      height: state.canvasHeight,
      rect: function (x, y, w, h, opts) {
        const o = opts || {};
        return push(Object.assign({
          op: "rect",
          x: finite(x, "d.rect x"),
          y: finite(y, "d.rect y"),
          w: finite(w, "d.rect w"),
          h: finite(h, "d.rect h"),
          radius: numOr(o.radius, 0),
        }, shapeStyle(o)));
      },
      circle: function (cx, cy, r, opts) {
        const o = opts || {};
        return push(Object.assign({
          op: "circle",
          x: finite(cx, "d.circle cx"),
          y: finite(cy, "d.circle cy"),
          r: finite(r, "d.circle r"),
        }, shapeStyle(o)));
      },
      line: function (x1, y1, x2, y2, opts) {
        const o = opts || {};
        return push(Object.assign({
          op: "line",
          x: finite(x1, "d.line x1"),
          y: finite(y1, "d.line y1"),
          x2: finite(x2, "d.line x2"),
          y2: finite(y2, "d.line y2"),
        }, lineStyle(o, 1, "butt")));
      },
      arc: function (cx, cy, r, startDeg, sweepDeg, opts) {
        const o = opts || {};
        return push(Object.assign({
          op: "arc",
          x: finite(cx, "d.arc cx"),
          y: finite(cy, "d.arc cy"),
          r: finite(r, "d.arc r"),
          start: finite(startDeg, "d.arc startDeg"),
          sweep: finite(sweepDeg, "d.arc sweepDeg"),
        }, lineStyle(o, 2, "round")));
      },
      path: function (data, opts) {
        const o = opts || {};
        return push(Object.assign({ op: "path", path: String(data) }, shapeStyle(o)));
      },
      polyline: function (points, opts) {
        if (!Array.isArray(points)) throw new TypeError("d.polyline: ожидается массив точек [[x, y], ...]");
        const o = opts || {};
        const flat = [];
        points.forEach(function (p, i) {
          const x = Array.isArray(p) ? p[0] : p && p.x;
          const y = Array.isArray(p) ? p[1] : p && p.y;
          flat.push(finite(x, "d.polyline точка " + i), finite(y, "d.polyline точка " + i));
        });
        return push(Object.assign({ op: "polyline", points: flat }, lineStyle(o, 2, "round")));
      },
      text: function (str, x, y, opts) {
        const o = opts || {};
        return push({
          op: "text",
          text: String(str),
          x: finite(x, "d.text x"),
          y: finite(y, "d.text y"),
          size: numOr(o.size, 14),
          color: colorOrNull(o.color),
          bold: o.bold === true || o.weight === "bold",
          align: String(o.align || "left"),
          mono: o.mono === true,
        });
      },
      toBase64: function () {
        return callAsync("draw.render", state);
      },
    };
    Object.defineProperty(d, "__drawing", { value: state, enumerable: false });
    self = strict("d", d);
    return self;
  }

  globalThis.draw = strict("draw", {
    create: makeDrawing,
  });

  function drawingState(d) {
    if (d === null || typeof d !== "object" || !Object.getOwnPropertyDescriptor(d, "__drawing")) return null;
    return d.__drawing;
  }

  // ---------------------------------------------------------------- widget
  function stackArgs(a, b) {
    return typeof a === "function" ? [a, b || {}] : [b, a || {}];
  }

  function makeStack(direction, opts, defaults) {
    const o = Object.assign({}, defaults || {}, opts);
    return {
      type: "stack",
      direction: direction,
      gap: Number(o.gap) || 0,
      align: String(o.align || "start"),
      background: colorOrNull(o.background),
      padding: numOr(o.padding, 0),
      cornerRadius: numOr(o.cornerRadius, 0),
      fill: o.fill === true,
      children: [],
    };
  }

  const CARD_DEFAULTS = { background: "#1FFFFFFF", padding: 12, cornerRadius: 16, fill: true };
  const BUTTON_ACTIONS = ["refresh"];
  const BUTTON_BACKGROUND = "#1FFFFFFF";

  function builderFor(node) {
    let self = null;

    function addStack(direction, a, c, defaults) {
      const [fn, opts] = stackArgs(a, c);
      if (typeof fn !== "function") throw new TypeError("Блоку нужна функция-построитель: w." + direction + "((b) => { ... })");
      const s = makeStack(direction, opts, defaults);
      node.children.push(s);
      fn(builderFor(s));
      return self;
    }

    const b = {
      text: function (str, opts) {
        const o = opts || {};
        node.children.push({
          type: "text",
          text: String(str),
          size: Number(o.size) || 14,
          bold: o.weight === "bold",
          color: colorOrNull(o.color),
          maxLines: Math.max(0, Math.trunc(Number(o.maxLines) || 0)),
          align: String(o.align || "start"),
          mono: o.mono === true,
        });
        return self;
      },
      spacer: function (height) {
        node.children.push({
          type: "spacer",
          size: height === undefined || height === null ? null : Number(height),
        });
        return self;
      },
      image: function (src, opts) {
        const o = opts || {};
        node.children.push({
          type: "image",
          src: String(src),
          width: o.width === undefined ? null : Number(o.width),
          height: o.height === undefined ? null : Number(o.height),
          cornerRadius: Number(o.cornerRadius) || 0,
        });
        return self;
      },
      ring: function (progress, opts) {
        const o = opts || {};
        const p = Number(progress);
        node.children.push({
          type: "ring",
          progress: isFinite(p) ? Math.min(1, Math.max(0, p)) : 0,
          size: Number(o.size) || 64,
          thickness: Number(o.thickness) || 6,
          color: colorOrNull(o.color),
          track: colorOrNull(o.track),
          label: String(o.label === undefined || o.label === null ? "" : o.label),
          labelColor: colorOrNull(o.labelColor),
          labelSize: Number(o.labelSize) || 14,
        });
        return self;
      },
      progress: function (value, opts) {
        const o = opts || {};
        const v = Number(value);
        node.children.push({
          type: "progress",
          value: isFinite(v) ? Math.min(1, Math.max(0, v)) : 0,
          color: colorOrNull(o.color),
          track: colorOrNull(o.track),
          height: numOr(o.height, 6),
          width: o.width === undefined || o.width === null ? null : Number(o.width),
        });
        return self;
      },
      divider: function (opts) {
        const o = opts || {};
        node.children.push({
          type: "divider",
          color: colorOrNull(o.color),
          thickness: numOr(o.thickness, 1),
        });
        return self;
      },
      drawing: function (d, opts) {
        const st = drawingState(d);
        if (!st) throw new TypeError("w.drawing: передайте объект из draw.create()");
        const o = opts || {};
        node.children.push({
          type: "drawing",
          canvasWidth: st.canvasWidth,
          canvasHeight: st.canvasHeight,
          width: o.width === undefined || o.width === null ? null : Number(o.width),
          height: o.height === undefined || o.height === null ? null : Number(o.height),
          ops: st.ops.slice(),
        });
        return self;
      },
      button: function (label, opts) {
        const o = opts || {};
        const action = o.action === undefined || o.action === null ? "refresh" : String(o.action);
        if (BUTTON_ACTIONS.indexOf(action) < 0) {
          throw new TypeError("w.button: неизвестное действие \"" + action + "\". Поддерживается: " +
            BUTTON_ACTIONS.map(function (a) { return "\"" + a + "\""; }).join(", "));
        }
        node.children.push({
          type: "button",
          text: String(label === undefined || label === null ? "" : label),
          action: action,
          size: Number(o.size) || 14,
          color: colorOrNull(o.color),
          // background: null — кнопка без фона.
          background: o.background === undefined ? BUTTON_BACKGROUND : colorOrNull(o.background),
          padding: numOr(o.padding, 6),
          cornerRadius: numOr(o.cornerRadius, 8),
        });
        return self;
      },
      row: function (a, c) { return addStack("row", a, c); },
      column: function (a, c) { return addStack("column", a, c); },
      card: function (a, c) { return addStack("column", a, c, CARD_DEFAULTS); },
    };
    self = strict("w", b);
    return self;
  }

  function parseBackground(bg) {
    if (bg === undefined || bg === null) return { color: null, gradient: null };
    if (typeof bg === "string") return { color: bg, gradient: null };
    if (Array.isArray(bg.colors)) {
      return {
        color: null,
        gradient: { colors: bg.colors.map(String), angle: Number(bg.angle) || 0 },
      };
    }
    throw new TypeError("widget.create: background — строка цвета или {colors:[...], angle}");
  }

  globalThis.widget = strict("widget", {
    family: ctx.widgetFamily,
    create: function (opts) {
      const o = opts || {};
      const root = {
        background: parseBackground(o.background),
        padding: o.padding === undefined ? 12 : Number(o.padding),
        url: o.url === undefined || o.url === null ? null : String(o.url),
        refreshAfter: null,
        gap: Number(o.gap) || 0,
        align: String(o.align || "start"),
        children: [],
      };
      const w = builderFor(root);
      // Присваивание через Proxy попадает в исходный объект построителя.
      w.refreshAfter = function (minutes) {
        root.refreshAfter = Math.trunc(Number(minutes));
        return w;
      };
      Object.defineProperty(w, "__tree", { value: root, enumerable: false });
      return w;
    },
    set: function (w) {
      const tree = w !== null && typeof w === "object" && Object.getOwnPropertyDescriptor(w, "__tree") ? w.__tree : null;
      if (!tree) throw new TypeError("widget.set: передайте объект из widget.create()");
      call("widget.set", tree);
    },
    /** Есть ли у построителя виджета такой элемент, например widget.supports("ring"). */
    supports: function (name) {
      if (typeof name !== "string") return false;
      return name === "refreshAfter" || name in builderFor({ children: [] });
    },
  });

  // ---------------------------------------------------------------- format
  const DECIMAL_COMMA = /^(ru|uk|be|kk|uz|ky|tg|az|hy|ka|de|fr|es|it|pt|pl|cs|sk|tr|nl|sv|fi|nb|nn|da|ro|bg|sr|hr|sl|hu|lt|lv|et|el|id|vi)\b/
    .test(String(staticInfo.locale || ""));

  function toMillis(value, what) {
    const ms = value instanceof Date ? value.getTime() : Number(value);
    if (!isFinite(ms)) throw new TypeError(what + ": ожидается время в мс или Date");
    return ms;
  }

  function durationParts(totalMinutes) {
    const d = Math.floor(totalMinutes / 1440);
    const h = Math.floor((totalMinutes % 1440) / 60);
    const m = totalMinutes % 60;
    if (d > 0) return h ? d + " д " + h + " ч" : d + " д";
    if (h > 0) return m ? h + " ч " + m + " мин" : h + " ч";
    return m + " мин";
  }

  globalThis.format = strict("format", {
    date: function (ms, pattern) {
      return call("format.date", toMillis(ms, "format.date"), String(pattern || "dd.MM.yyyy HH:mm"));
    },
    relative: function (ms, now) {
      const base = now === undefined ? Date.now() : toMillis(now, "format.relative");
      const diff = toMillis(ms, "format.relative") - base;
      const minutes = Math.round(Math.abs(diff) / 60000);
      if (minutes < 1) return "сейчас";
      const text = durationParts(minutes);
      return diff > 0 ? "через " + text : text + " назад";
    },
    number: function (n, digits) {
      const x = Number(n);
      if (!isFinite(x)) return String(x);
      const d = digits === undefined || digits === null
        ? (Number.isInteger(x) ? 0 : 2)
        : Math.min(20, Math.max(0, Math.trunc(Number(digits)) || 0));
      const fixed = Math.abs(x).toFixed(d);
      const parts = fixed.split(".");
      // Разряды отделяются узким неразрывным пробелом: 1 234 567.
      const grouped = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, " ");
      const sign = x < 0 && Number(fixed) !== 0 ? "-" : "";
      return sign + grouped + (parts[1] ? (DECIMAL_COMMA ? "," : ".") + parts[1] : "");
    },
  });

  // ---------------------------------------------------------------- base64
  const B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  const B64_INDEX = {};
  for (let i = 0; i < B64.length; i++) B64_INDEX[B64[i]] = i;

  function bytesToBase64(bytes) {
    let out = "";
    for (let i = 0; i < bytes.length; i += 3) {
      const n = (bytes[i] << 16) | ((bytes[i + 1] || 0) << 8) | (bytes[i + 2] || 0);
      out += B64[(n >> 18) & 63] + B64[(n >> 12) & 63];
      out += i + 1 < bytes.length ? B64[(n >> 6) & 63] : "=";
      out += i + 2 < bytes.length ? B64[n & 63] : "=";
    }
    return out;
  }

  /** Принимает обычный base64 и base64url, с паддингом и без, пробелы игнорируются. */
  function base64ToBytes(input, what) {
    const clean = String(input).replace(/[\s=]+/g, "").replace(/-/g, "+").replace(/_/g, "/");
    if (clean.length % 4 === 1 || /[^A-Za-z0-9+/]/.test(clean)) {
      const err = new Error(what + ": строка не является корректным base64");
      err.name = "InvalidCharacterError";
      throw err;
    }
    const bytes = [];
    let bits = 0;
    let value = 0;
    for (let i = 0; i < clean.length; i++) {
      value = (value << 6) | B64_INDEX[clean[i]];
      bits += 6;
      if (bits >= 8) {
        bits -= 8;
        bytes.push((value >> bits) & 0xff);
      }
    }
    return bytes;
  }

  function utf8Encode(str) {
    const bytes = [];
    for (let i = 0; i < str.length; i++) {
      let c = str.charCodeAt(i);
      if (c >= 0xd800 && c < 0xdc00 && i + 1 < str.length) {
        const next = str.charCodeAt(i + 1);
        if (next >= 0xdc00 && next < 0xe000) {
          c = 0x10000 + ((c - 0xd800) << 10) + (next - 0xdc00);
          i++;
        }
      }
      if (c < 0x80) {
        bytes.push(c);
      } else if (c < 0x800) {
        bytes.push(0xc0 | (c >> 6), 0x80 | (c & 63));
      } else if (c < 0x10000) {
        bytes.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      } else {
        bytes.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      }
    }
    return bytes;
  }

  /** Некорректные последовательности заменяются на U+FFFD, как в TextDecoder. */
  function utf8Decode(bytes) {
    let out = "";
    let i = 0;
    while (i < bytes.length) {
      const b0 = bytes[i];
      let need = 0;
      let c = 0;
      if (b0 < 0x80) {
        c = b0;
      } else if (b0 >= 0xc2 && b0 < 0xe0) {
        need = 1;
        c = b0 & 31;
      } else if (b0 >= 0xe0 && b0 < 0xf0) {
        need = 2;
        c = b0 & 15;
      } else if (b0 >= 0xf0 && b0 < 0xf5) {
        need = 3;
        c = b0 & 7;
      } else {
        out += "�";
        i++;
        continue;
      }
      let ok = true;
      for (let k = 1; ok && k <= need; k++) {
        const b = bytes[i + k];
        if (b === undefined || (b & 0xc0) !== 0x80) ok = false;
        else c = (c << 6) | (b & 63);
      }
      if (!ok || (need === 2 && c < 0x800) || (need === 3 && (c < 0x10000 || c > 0x10ffff)) || (c >= 0xd800 && c < 0xe000)) {
        out += "�";
        i++;
        continue;
      }
      out += String.fromCodePoint(c);
      i += need + 1;
    }
    return out;
  }

  globalThis.btoa = function (str) {
    const s = String(str);
    const bytes = [];
    for (let i = 0; i < s.length; i++) {
      const c = s.charCodeAt(i);
      if (c > 255) {
        const err = new Error("btoa: символ вне Latin-1 — используйте base64.encode()");
        err.name = "InvalidCharacterError";
        throw err;
      }
      bytes.push(c);
    }
    return bytesToBase64(bytes);
  };

  globalThis.atob = function (str) {
    return base64ToBytes(str, "atob").map(function (b) { return String.fromCharCode(b); }).join("");
  };

  globalThis.base64 = strict("base64", {
    /** UTF-8 → base64; { url: true } — base64url без паддинга. */
    encode: function (str, opts) {
      const out = bytesToBase64(utf8Encode(String(str)));
      if (opts && opts.url) return out.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
      return out;
    },
    decode: function (str) {
      return utf8Decode(base64ToBytes(str, "base64.decode"));
    },
  });

  // ---------------------------------------------------------------- importModule
  // Модуль выполняется как CommonJS: module.exports / exports. Повторный импорт за запуск
  // возвращает тот же объект.
  const moduleCache = new Map();
  globalThis.importModule = function (name) {
    const key = String(name).trim();
    if (!moduleCache.has(key)) {
      const loading = callAsync("module.load", key).then(function (src) {
        const module = { exports: {} };
        const factory = new Function("module", "exports", String(src) + "\n");
        factory(module, module.exports);
        return module.exports;
      });
      loading.catch(function () { moduleCache.delete(key); });
      moduleCache.set(key, loading);
    }
    return moduleCache.get(key);
  };
})();
