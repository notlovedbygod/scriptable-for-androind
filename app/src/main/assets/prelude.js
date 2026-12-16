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
  globalThis.http = http;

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
  fs.cache = fsArea("cache");
  globalThis.fs = fs;

  // ---------------------------------------------------------------- storage
  globalThis.storage = {
    get: function (key, fallback) {
      const v = call("storage.get", String(key));
      return v === null ? (fallback === undefined ? null : fallback) : v;
    },
    set: function (key, value) { call("storage.set", String(key), value === undefined ? null : value); },
    remove: function (key) { call("storage.remove", String(key)); },
    keys: function () { return call("storage.keys"); },
  };

  // ---------------------------------------------------------------- keychain
  globalThis.keychain = {
    get: function (key) { return call("keychain.get", String(key)); },
    set: function (key, value) { call("keychain.set", String(key), String(value)); },
    remove: function (key) { call("keychain.remove", String(key)); },
    has: function (key) { return call("keychain.has", String(key)); },
  };

  // ---------------------------------------------------------------- notify
  globalThis.notify = {
    show: function (opts) {
      const o = opts || {};
      return callAsync("notify.show", {
        title: String(o.title === undefined ? "" : o.title),
        body: String(o.body === undefined ? "" : o.body),
        id: o.id === undefined || o.id === null ? null : Math.trunc(Number(o.id)),
        channel: o.channel === undefined || o.channel === null ? null : String(o.channel),
      });
    },
  };

  // ---------------------------------------------------------------- clipboard
  globalThis.clipboard = {
    getText: function () { return callAsync("clipboard.getText"); },
    setText: function (text) { return callAsync("clipboard.setText", String(text)); },
  };

  // ---------------------------------------------------------------- device
  const staticInfo = call("device.static");
  const device = Object.assign({}, staticInfo);
  ["batteryLevel", "isCharging", "isDarkMode", "networkType", "screen"].forEach(function (name) {
    Object.defineProperty(device, name, {
      enumerable: true,
      get: function () { return call("device.dynamic")[name]; },
    });
  });
  globalThis.device = device;

  // ---------------------------------------------------------------- ui
  globalThis.ui = {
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
  };

  // ---------------------------------------------------------------- app
  globalThis.app = {
    args: ctx.args,
    runSource: ctx.runSource,
    scriptName: ctx.scriptName,
    openUrl: function (url) { call("app.openUrl", String(url)); },
    share: function (text) { call("app.share", String(text)); },
    exit: function (value) { call("app.exit", value === undefined ? null : value); },
  };

  // ---------------------------------------------------------------- widget
  function stackArgs(a, b) {
    return typeof a === "function" ? [a, b || {}] : [b, a || {}];
  }

  function makeStack(direction, opts) {
    return {
      type: "stack",
      direction: direction,
      gap: Number(opts.gap) || 0,
      align: String(opts.align || "start"),
      children: [],
    };
  }

  function builderFor(node) {
    const b = {
      text: function (str, opts) {
        const o = opts || {};
        node.children.push({
          type: "text",
          text: String(str),
          size: Number(o.size) || 14,
          bold: o.weight === "bold",
          color: o.color === undefined || o.color === null ? null : String(o.color),
          maxLines: Math.max(0, Math.trunc(Number(o.maxLines) || 0)),
          align: String(o.align || "start"),
        });
        return b;
      },
      spacer: function (height) {
        node.children.push({
          type: "spacer",
          size: height === undefined || height === null ? null : Number(height),
        });
        return b;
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
        return b;
      },
      ring: function (progress, opts) {
        const o = opts || {};
        const p = Number(progress);
        node.children.push({
          type: "ring",
          progress: isFinite(p) ? Math.min(1, Math.max(0, p)) : 0,
          size: Number(o.size) || 64,
          thickness: Number(o.thickness) || 6,
          color: o.color === undefined || o.color === null ? null : String(o.color),
          track: o.track === undefined || o.track === null ? null : String(o.track),
          label: String(o.label === undefined || o.label === null ? "" : o.label),
          labelColor: o.labelColor === undefined || o.labelColor === null ? null : String(o.labelColor),
          labelSize: Number(o.labelSize) || 14,
        });
        return b;
      },
      row: function (a, c) {
        const [fn, opts] = stackArgs(a, c);
        const s = makeStack("row", opts);
        node.children.push(s);
        fn(builderFor(s));
        return b;
      },
      column: function (a, c) {
        const [fn, opts] = stackArgs(a, c);
        const s = makeStack("column", opts);
        node.children.push(s);
        fn(builderFor(s));
        return b;
      },
    };
    return b;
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

  globalThis.widget = {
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
      w.refreshAfter = function (minutes) {
        root.refreshAfter = Math.trunc(Number(minutes));
        return w;
      };
      Object.defineProperty(w, "__tree", { value: root, enumerable: false });
      return w;
    },
    set: function (w) {
      if (!w || !w.__tree) throw new TypeError("widget.set: передайте объект из widget.create()");
      call("widget.set", w.__tree);
    },
  };
})();
