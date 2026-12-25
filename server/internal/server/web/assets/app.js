// hoard-server setup page: plain modules, no build step. Every server value goes into the DOM as text, never as HTML.
import { ICONS } from "./icons.js";
import { STRINGS } from "./i18n.js";

const store = {
  get(k) { try { return localStorage.getItem(k); } catch { return null; } },
  set(k, v) { try { localStorage.setItem(k, v); } catch { /* private mode */ } },
};

let lang = store.get("lang") || ((navigator.language || "en").toLowerCase().startsWith("pt") ? "pt-BR" : "en");
if (!STRINGS[lang]) lang = "en";
const t = (key, vars = {}) => (STRINGS[lang][key] ?? STRINGS.en[key] ?? key).replace(/\{(\w+)\}/g, (_, k) => vars[k] ?? "");

function icon(name) {
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", "0 0 256 256");
  svg.setAttribute("fill", "currentColor");
  svg.setAttribute("class", "icon");
  svg.setAttribute("aria-hidden", "true");
  const path = document.createElementNS(ns, "path");
  path.setAttribute("d", ICONS[name]);
  svg.append(path);
  return svg;
}

// h("div.row", {onclick}, child, "text", …)
function h(tag, attrs, ...children) {
  const [name, ...classes] = tag.split(".");
  const el = document.createElement(name);
  if (classes.length) el.className = classes.join(" ");
  if (attrs && (typeof attrs !== "object" || attrs instanceof Node || Array.isArray(attrs))) { children.unshift(attrs); attrs = null; }
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
    else if (k === "icon") el.append(icon(v));
    else el.setAttribute(k, v === true ? "" : v);
  }
  for (const c of children.flat()) if (c !== null && c !== undefined && c !== false) el.append(c instanceof Node ? c : String(c));
  return el;
}

async function api(method, path, body) {
  const opts = { method, headers: { "X-Hoard-Admin": "1" }, credentials: "same-origin" };
  if (body !== undefined) { opts.headers["Content-Type"] = "application/json"; opts.body = JSON.stringify(body); }
  let res;
  try { res = await fetch("api/" + path, opts); } catch { throw new Error(t("errorNetwork")); }
  const data = await res.json().catch(() => ({}));
  if (res.status === 401 && path !== "login" && path !== "setup") { route(true); }
  if (!res.ok) {
    const e = new Error(data.error?.message || t("errorGeneric", { code: res.status }));
    e.code = data.error?.code; e.status = res.status;
    throw e;
  }
  return data;
}

function toast(msg) {
  const el = document.getElementById("toast");
  el.textContent = msg;
  el.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.remove("show"), 2600);
}

const bytes = (n) => {
  if (!n) return "0 B";
  const u = ["B", "KB", "MB", "GB", "TB"];
  const i = Math.min(u.length - 1, Math.floor(Math.log(n) / Math.log(1000)));
  return new Intl.NumberFormat(lang, { maximumFractionDigits: i ? 1 : 0 }).format(n / 1000 ** i) + " " + u[i];
};
const num = (n) => new Intl.NumberFormat(lang).format(n || 0);
const when = (ms) => (ms ? new Intl.DateTimeFormat(lang, { dateStyle: "medium", timeStyle: "short" }).format(new Date(ms)) : t("never"));

// --- shell ---------------------------------------------------------------------------------------------------
// --- grouped pages ------------------------------------------------------------------------------------------------
// The hfps kit's grouped structure (settings/GUIDE.md, as Orca Agents' phone app): every page is an intro line, then
// groups (an eyebrow, a card of rows, a footnote); destructive actions sit alone in the last group and confirm in a sheet.

const intro = (text) => h("p.intro", text);

/** A group: its eyebrow, the card of rows, footnotes under it. Nothing when it has no rows. */
function group(rows, { title, note, warn } = {}) {
  const list = [].concat(rows).flat(Infinity).filter(Boolean);
  if (!list.length) return null;
  const notes = [].concat(note || []).filter(Boolean);
  return h("section.group", title ? h("h2.eyebrow", title) : null, h("div.list", list), notes.map((n) => h("p.note" + (warn ? ".warn" : ""), n)));
}

/**
 * A row. `icon` for navigation and action rows only; `value` is the current value (muted, right); `chevron` when it
 * opens a sheet; `tone`: "danger" (red, the destructive row), "brand" (an action), "warn" (a warning icon).
 */
function row(title, o = {}) {
  const tag = o.href ? "a" : o.onclick ? "button" : "div";
  const cls = ["opt", o.icon ? "has-icon" : "", o.tone || ""].filter(Boolean).join(".");
  return h(`${tag}.${cls}`, {
    type: tag === "button" ? "button" : null, href: o.href, target: o.newTab ? "_blank" : null, rel: o.newTab ? "noopener" : null,
    onclick: o.onclick, disabled: o.disabled, "data-act": o.act,
  },
  o.icon ? icon(o.icon) : null,
  h("span.grow", h("span.label" + (o.wrap ? ".wrap" : "") + (o.mono ? ".mono" : ""), title), o.sub ? h("span.sub", o.sub) : null, o.extra || null),
  o.badge || null,
  o.value !== undefined && o.value !== null && o.value !== "" ? h("span.val" + (o.monoValue ? ".mono" : ""), o.value) : null,
  o.chevron ? mark("caret-right") : null, o.newTab ? mark("arrow-up-right") : null);
}
const mark = (name) => { const s = icon(name); s.setAttribute("class", "icon mark"); return s; };

/** On/off: the whole row toggles the switch at its end; saves on change. */
function switchRow(title, sub, checked, onchange, { disabled } = {}) {
  const el = h("button.opt", { type: "button", role: "switch", "aria-checked": String(!!checked), disabled },
    h("span.grow", h("span.label.wrap", title), sub ? h("span.sub", sub) : null), h("span.toggle", { "aria-hidden": "true" }));
  el.addEventListener("click", () => {
    const on = el.getAttribute("aria-checked") !== "true";
    el.setAttribute("aria-checked", String(on));
    onchange(on);
  });
  return el;
}

/** One option of a choice group: a check at the end of the chosen one. */
const choiceRow = (title, checked, onclick, sub) => h("button.opt", { type: "button", role: "radio", "aria-checked": String(!!checked), onclick },
  h("span.grow", h("span.label.wrap", title), sub ? h("span.sub", sub) : null), (() => { const s = icon("check"); s.setAttribute("class", "icon check"); return s; })());

/** A labelled field inside a group. */
function fieldRow(label, input, hint) {
  if (!input.id) input.id = "f-" + Math.random().toString(36).slice(2);
  return h("div.field", h("label", { for: input.id }, label), input, hint ? h("p.hint", hint) : null);
}

/** A sheet (<dialog>): title and subtitle, then `content` (groups), closed by Escape, the backdrop or close(). */
function sheet(title, subtitle, content) {
  const dlg = h("dialog.sheet", { "aria-label": title }, h("div.grab", { "aria-hidden": "true" }), h("h2", title), subtitle ? h("p.subtitle", subtitle) : null);
  const close = () => { dlg.close(); };
  dlg.addEventListener("close", () => dlg.remove());
  dlg.addEventListener("click", (e) => { if (e.target === dlg) close(); });
  dlg.append(...[].concat(typeof content === "function" ? content(close) : content).flat().filter(Boolean));
  document.body.append(dlg);
  dlg.showModal();
  close.dialog = dlg;
  return close;
}

/** Cancel first, the action last (a filled red button when it destroys something). */
function actions(close, label, run, { danger = true } = {}) {
  const go = h(`button.button.${danger ? "danger" : "primary"}`, { type: "button", "data-act": "confirm" }, label);
  go.addEventListener("click", async () => { go.disabled = true; try { await run(); } finally { close(); } });
  return h("div.acts", h("button.button", { type: "button", onclick: close }, t("cancel")), go);
}

/** A confirmation: title, what happens, Cancel and the action. */
function confirmSheet(title, body, label, run, opts) {
  sheet(title, null, (close) => [h("p.body-text", body), actions(close, label, run, opts)]);
}

// --- shell ---------------------------------------------------------------------------------------------------

const TABS = [
  ["status", "tabStatus", "pulse"], ["devices", "tabDevices", "device-mobile"],
  ["storage", "tabStorage", "hard-drives"], ["nas", "tabNas", "folder-simple"], ["backup", "tabBackup", "device-mobile"],
  ["compress", "tabCompress", "hard-drives"],
];
const page = () => document.getElementById("page");
const show = (...nodes) => page().replaceChildren(...nodes.flat(Infinity).filter(Boolean));
let timers = [];

function applyChrome() {
  document.documentElement.lang = lang;
  document.querySelectorAll("[data-t]").forEach((el) => { el.textContent = t(el.dataset.t); });
  document.querySelectorAll("[data-t-aria]").forEach((el) => { el.setAttribute("aria-label", t(el.dataset.tAria)); el.title = t(el.dataset.tAria); });
  document.querySelectorAll("[data-icon]").forEach((el) => { if (!el.firstChild) el.append(icon(el.dataset.icon)); });
  document.title = t("title");
}

function renderTabs(current, signedIn) {
  for (const id of ["tabs", "tabs-mobile"]) {
    const nav = document.getElementById(id);
    nav.hidden = !signedIn;
    nav.replaceChildren(...TABS.map(([key, label, ic]) =>
      h("a.tab", { href: "#" + key, "aria-current": key === current ? "page" : null, icon: ic }, t(label))));
  }
  document.getElementById("signout").hidden = !signedIn;
}

async function route(forceState) {
  timers.forEach(clearInterval);
  timers = [];
  let state;
  try { state = await api("GET", "state"); } catch (e) { show(h("p.error", e.message)); return; }
  if (state.setup) { renderTabs("", false); return renderSetup(); }
  if (!state.signedIn || forceState === true) { renderTabs("", false); return renderSignIn(); }
  const key = (location.hash || "#status").slice(1);
  renderTabs(key, true);
  const view = { status: renderStatus, devices: renderDevices, storage: renderStorage, nas: renderNas, backup: renderBackup, compress: renderCompress }[key] || renderStatus;
  try { await view(); } catch (e) { show(h("p.error", e.message)); }
}

function input(attrs) { return h("input.input", attrs); }

function renderSetup() {
  const err = h("p.note.warn", { role: "alert" });
  const form = h("form", {
    onsubmit: async (ev) => {
      ev.preventDefault();
      const f = new FormData(form);
      if (f.get("password") !== f.get("again")) { err.textContent = t("passwordsDiffer"); return; }
      try { await api("POST", "setup", { code: f.get("code"), password: f.get("password") }); location.hash = "#storage"; route(); } catch (e) { err.textContent = e.message; }
    },
  },
  group([
    fieldRow(t("setupCode"), input({ name: "code", required: true, autocomplete: "one-time-code", inputmode: "numeric", class: "input mono" }), t("setupCodeHint")),
    fieldRow(t("password"), input({ name: "password", type: "password", required: true, minlength: 12, autocomplete: "new-password" }), t("passwordHint")),
    fieldRow(t("passwordAgain"), input({ name: "again", type: "password", required: true, minlength: 12, autocomplete: "new-password" })),
  ]), err, h("div.acts", h("button.button.primary", { type: "submit" }, t("setupButton"))));
  show(h("h1", t("setupTitle")), intro(t("setupIntro")), form);
}

function renderSignIn() {
  const err = h("p.note.warn", { role: "alert" });
  const form = h("form", {
    onsubmit: async (ev) => {
      ev.preventDefault();
      try { await api("POST", "login", { password: new FormData(form).get("password") }); route(); } catch (e) { err.textContent = e.message; }
    },
  }, group(fieldRow(t("password"), input({ name: "password", type: "password", required: true, autocomplete: "current-password" }))), err,
  h("div.acts", h("button.button.primary", { type: "submit" }, t("signIn"))));
  show(h("h1", t("signInTitle")), intro(t("signInIntro")), form);
}

const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);
const empty = (text) => h("div.opt", h("span.grow", h("span.label.wrap.muted", text)));
const pair = (n, b) => `${num(n)} · ${bytes(b)}`;

// --- status ---------------------------------------------------------------------------------------------------

async function renderStatus() {
  const s = await api("GET", "status");
  const c = s.counts, b = s.blobs || {};
  const ca = s.compressAttention || {};
  const errors = [...(s.folderErrors || []).map((f) => `${f.folder}: ${t("state" + cap(f.state))}`),
    ...(ca.stalled ? [t("compressStalled", { n: num(ca.stalled), since: when(ca.stalledSince) })] : []),
    ...(ca.untrackedTrash ? [t("compressUntracked", { n: num(ca.untrackedTrash) })] : []),
    ...(s.errors || []).slice().reverse().map((e) => `${when(e.at)} · ${e.route} · ${e.code || "internal"}`)];
  const settingsErr = h("p.note.warn", { role: "alert" });
  const name = input({ value: s.settings.serverName, maxlength: 60 });
  const url = input({ value: s.settings.publicUrl || location.origin, type: "url" });
  let proxy = s.settings.adminViaProxy;
  const pwErr = h("p.note.warn", { role: "alert" });
  const pwForm = h("form", {
    onsubmit: async (ev) => {
      ev.preventDefault();
      const f = new FormData(pwForm);
      try { await api("PUT", "password", { current: f.get("current"), password: f.get("password") }); pwForm.reset(); pwErr.textContent = ""; toast(t("saved")); } catch (e) { pwErr.textContent = e.message; }
    },
  }, group([
    fieldRow(t("currentPassword"), input({ name: "current", type: "password", required: true, autocomplete: "current-password" })),
    fieldRow(t("newPassword"), input({ name: "password", type: "password", required: true, minlength: 12, autocomplete: "new-password" }), t("passwordHint")),
    h("button.opt.brand.has-icon", { type: "submit" }, icon("key"), h("span.grow", h("span.label", t("changePassword")))),
  ], { title: t("changePassword"), note: t("changePasswordHint") }), pwErr);

  show(
    h("h1", t("statusTitle")), intro(t("statusIntro")),
    group([
      row(t("photos"), { value: num(c.photos) }), row(t("versions"), { value: num(c.versions) }), row(t("devices"), { value: num(c.devices) }),
      row(t("originals"), { value: pair(b.originalCount, b.originalBytes) }), row(t("previews"), { value: pair(b.previewCount, b.previewBytes) }),
      row(t("nasFiles"), { value: num(c.nasFiles) }), row(t("pendingUploads"), { value: num(c.pendingUploads) }),
    ], { title: t("libraryTitle"), note: [s.indexing ? t("indexingNow") : null, s.storageConfigured ? null : t("backupNotSet")] }),
    group(errors.length ? errors.map((e) => row(e, { icon: "warning-circle", tone: "warn", wrap: true, mono: true })) : empty(t("noErrors")), { title: t("recentErrors") }),
    group([
      fieldRow(t("serverName"), name),
      fieldRow(t("publicUrl"), url, t("publicUrlHint")),
      switchRow(t("allowProxy"), s.direct ? t("allowProxyHint") : t("allowProxyLocalOnly"), proxy, (on) => { proxy = on; }, { disabled: !s.direct }),
      row(t("save"), {
        icon: "check", tone: "brand",
        onclick: async () => {
          const body = { serverName: name.value, publicUrl: url.value };
          if (s.direct) body.adminViaProxy = proxy;
          try { await api("PUT", "settings", body); settingsErr.textContent = ""; toast(t("saved")); } catch (e) { settingsErr.textContent = e.message; }
        },
      }),
    ], { title: t("settingsTitle"), note: t("settingsHint") }), settingsErr,
    pwForm,
    group([row(t("version"), { value: s.version }), row(t("serverId"), { value: s.serverId, monoValue: true })], { title: t("aboutTitle") }));
}

// --- devices ----------------------------------------------------------------------------------------------------

async function renderDevices() {
  const { devices } = await api("GET", "devices");
  const status = await api("GET", "status");
  // ADR 0017: devices (app installations) grouped by the physical device they run on.
  const groups = new Map();
  for (const d of [...devices].reverse()) {
    const id = d.physicalDeviceId || d.id;
    if (!groups.has(id)) groups.set(id, []);
    groups.get(id).push(d);
  }
  const groupName = (members) => (members.find((d) => !d.revokedAt) || members[0]).name;
  const move = async (d, to) => {
    try { await api("POST", `devices/${encodeURIComponent(d.id)}/physical`, { physicalDeviceId: to || null }); route(); }
    catch (e) { toast(e.code === "conflict" ? t("moveSameApp") : e.message); route(); }
  };
  const appName = (d) => (d.app ? `${d.app[0].toUpperCase()}${d.app.slice(1)}` : null);
  const title = (d) => [appName(d), d.name].filter(Boolean).join(" · ");
  const deviceSheet = (d) => {
    const own = d.physicalDeviceId || d.id;
    const others = [...groups.entries()].filter(([id, ms]) => id !== own && ms.some((m) => !m.revokedAt));
    const canMove = !d.revokedAt && (others.length || groups.get(own).length > 1);
    sheet(title(d), [d.platform, d.appVersion].filter(Boolean).join(" · "), (close) => [
      group([row(t("lastSync"), { value: when(d.lastSyncAt) }), row(t("added"), { value: when(d.createdAt) }),
        d.revokedAt ? row(t("revoked"), { value: when(d.revokedAt) }) : null]),
      canMove ? h("div", { role: "radiogroup" }, group([
        choiceRow(groupName(groups.get(own)), true, close),
        others.map(([id, ms]) => choiceRow(groupName(ms), false, () => { close(); move(d, id); })),
        groups.get(own).length > 1 ? choiceRow(t("moveOwn"), false, () => { close(); move(d, ""); }) : null,
      ], { title: t("moveTo"), note: t("moveHint") })) : null,
      d.revokedAt ? null : group(row(t("revoke"), {
        icon: "x", tone: "danger", act: "revoke",
        onclick: () => { close(); confirmSheet(t("revokeTitle", { name: title(d) }), t("revokeConfirm"), t("revoke"), async () => {
          try { await api("POST", `devices/${encodeURIComponent(d.id)}/revoke`); route(); } catch (e) { toast(e.message); }
        }); },
      }), { title: t("revokeGroup"), note: t("revokeHint") }),
    ]);
  };
  const deviceRow = (d) => row(title(d), {
    icon: "device-mobile", chevron: true, act: "device", onclick: () => deviceSheet(d),
    sub: [[d.platform, d.appVersion].filter(Boolean).join(" · "), `${t("lastSync")}: ${when(d.lastSyncAt)}`].filter(Boolean).join(" · "),
    badge: d.revokedAt ? h("span.badge.idle", t("revoked")) : null,
  });
  const rows = [...groups.values()].reverse().map((members) => {
    const live = members.find((d) => !d.revokedAt) || members[0];
    const model = [live.manufacturer, live.model].filter(Boolean).join(" ");
    return group(members.map(deviceRow), { title: [groupName(members), model].filter(Boolean).join(" · ") });
  });
  const url = input({ type: "url", value: status.settings.publicUrl || location.origin });
  const startPair = async () => {
    try {
      const p = await api("POST", "pairings", { url: url.value });
      const note = h("p.note", t("pairExpires", { time: new Intl.DateTimeFormat(lang, { timeStyle: "short" }).format(new Date(p.expiresAt)) }));
      const close = sheet(t("pairTitle"), t("pairScan"), (close) => [
        h("div.qr", h("img", { src: p.qr, alt: t("pairTitle"), width: 240, height: 240 })),
        group(row(t("publicUrl"), { value: url.value, monoValue: true })), note,
        h("div.acts", h("button.button", { type: "button", onclick: close }, t("close"))),
      ]);
      const stop = () => timers.forEach(clearInterval);
      close.dialog.addEventListener("close", stop);
      timers.push(setInterval(async () => {
        try {
          const st = await api("GET", `pairings/${encodeURIComponent(p.id)}`);
          if (st.used) { stop(); close(); toast(t("pairDone", { name: st.deviceName || "" })); route(); }
          else if (st.expired) { stop(); note.textContent = t("pairExpired"); }
        } catch { /* keep polling */ }
      }, 2000));
    } catch (e) { toast(e.message); }
  };
  show(
    h("h1", t("devicesTitle")), intro(t("devicesIntro")),
    rows.length ? rows : group(empty(t("noDevices"))),
    group([fieldRow(t("publicUrl"), url, t("pairUrlHint")), row(t("showQr"), { icon: "qr-code", tone: "brand", act: "pair", onclick: startPair })],
      { title: t("pairTitle") }));
}

// --- storage ----------------------------------------------------------------------------------------------------

async function renderStorage() {
  const s = await api("GET", "storage");
  const b = s.blobs || {};
  const usedByServer = (b.originalBytes || 0) + (b.previewBytes || 0);
  const bar = s.totalBytes ? h("div.bar", h("span")) : null;
  if (bar) bar.firstChild.style.width = `${Math.round(((s.totalBytes - s.freeBytes) / s.totalBytes) * 100)}%`; // CSSOM: the CSP has no inline styles
  const current = s.backupRoot
    ? group(row(s.backupRoot, {
      icon: "hard-drives", mono: true, wrap: true,
      sub: s.totalBytes ? `${t("free", { free: bytes(s.freeBytes), total: bytes(s.totalBytes) })} · ${t("used")}: ${bytes(usedByServer)}` : null,
      badge: s.available ? null : h("span.badge.bad", t("unavailable")), extra: bar,
    }), { title: t("current"), note: s.locked ? t("storageLocked") : null })
    : group(row(t("backupNotSet"), { icon: "warning-circle", tone: "warn", wrap: true }), { title: t("current") });
  const choose = (c) => confirmSheet(t("chooseTitle"), `${c.path}\n\n${t("chooseBody")}`, t("choose"), async () => {
    try { await api("PUT", "storage", { path: c.path }); route(); } catch (e) { toast(e.message); }
  }, { danger: false });
  const rows = (s.candidates || []).map((c) => {
    const isCurrent = c.path === s.backupRoot;
    const usable = c.writable && !(s.locked && s.backupRoot) && !isCurrent;
    return row(c.path, {
      icon: "folder-simple", mono: true, wrap: true, onclick: usable ? () => choose(c) : null, chevron: usable,
      sub: [c.writable ? "" : t("readOnly"), c.totalBytes ? t("free", { free: bytes(c.freeBytes), total: bytes(c.totalBytes) }) : ""].filter(Boolean).join(" · "),
      badge: isCurrent ? h("span.badge.ok", t("current")) : null,
    });
  });
  show(
    h("h1", t("storageTitle")), intro(t("storageIntro")), current,
    s.previews ? renderPreviews(s.previews) : null,
    s.edits ? renderEdits(s.edits) : null,
    group(rows.length ? rows : empty(t("noCandidates")), { title: t("available"), note: rows.length ? t("availableHint") : null }));
}

// Gallery previews (ADR 0015): what is made, its size, the queue.
function renderPreviews(p) {
  const img = p.jobs.image || {}, proxy = p.jobs.proxy || {};
  const queued = (img.pending || 0) + (img.running || 0) + (proxy.pending || 0) + (proxy.running || 0);
  const failed = (img.failed || 0) + (proxy.failed || 0);
  return group([
    p.toolsAvailable ? null : row(t("previewsNoTools"), { icon: "warning-circle", tone: "warn" }),
    row(t("previewsImages"), { value: pair(img.ready, img.bytes), sub: img.stale ? t("previewsStale", { n: num(img.stale) }) : null }),
    row(t("previewsProxies"), { value: pair(proxy.ready, proxy.bytes), sub: proxy.stale ? t("previewsStale", { n: num(proxy.stale) }) : null }),
    row(t("previewsQueue"), { value: num(queued), sub: t("previewsRunning", { n: num((img.running || 0) + (proxy.running || 0)) }) }),
    row(t("previewsFailed"), { value: num(failed) }),
    Object.entries(p.errors || {}).map(([e, n]) => row(`${num(n)} · ${e}`, { icon: "warning-circle", tone: "warn", mono: true, wrap: true })),
  ], { title: t("previewsTitle"), note: [t("previewsIntro"), `${p.dir}${p.totalBytes ? ` · ${t("free", { free: bytes(p.freeBytes), total: bytes(p.totalBytes) })}` : ""}`] });
}

// Reveal's edited previews (ADR 0020): the uploads, the previews made from them.
function renderEdits(e) {
  const st = e.stats || {};
  return group([
    row(t("editsCount"), { value: num(st.edits || 0), sub: t("editsItems", { n: num(st.items || 0), c: num(st.virtualCopies || 0) }) }),
    row(t("editsUploads"), { value: pair(st.images || 0, st.bytes || 0) }),
    row(t("editsPreviews"), { value: pair(st.previews || 0, st.previewBytes || 0), sub: st.pending ? t("editsPending", { n: num(st.pending) }) : null }),
    row(t("previewsFailed"), { value: num(st.failed || 0) }),
  ], { title: t("editsTitle"), note: [t("editsIntro"), `${e.dir} · ${bytes(e.diskBytes || 0)}`] });
}

// --- NAS ---------------------------------------------------------------------------------------------------------

async function renderNas() {
  const s = await api("GET", "nas");
  const badge = (st) => h("span.badge." + ({ ready: "ok", indexing: "warn", pending: "idle", error: "bad", unavailable: "bad" }[st] || "idle"), t("state" + cap(st)));
  const indexedPaths = new Set(s.folders.map((f) => f.path));
  const folderSheet = (f) => sheet(f.name, f.path, (close) => [
    group([row(t("filesLabel"), { value: num(f.fileCount) }), row(t("indexedAt"), { value: when(f.indexedAt) }), row(t("stateLabel"), { badge: badge(f.state) })]),
    group(row(t("remove"), {
      icon: "x", tone: "danger", act: "remove",
      onclick: () => { close(); confirmSheet(t("removeTitle", { name: f.name }), t("removeConfirm"), t("remove"), async () => {
        try { await api("DELETE", `nas/${encodeURIComponent(f.id)}`); route(); } catch (e) { toast(e.message); }
      }); },
    }), { title: t("removeGroup"), note: t("removeConfirm") }),
  ]);
  const rows = s.folders.map((f) => row(f.name, {
    icon: "folder-simple", chevron: true, act: "folder", onclick: () => folderSheet(f),
    sub: `${f.path} · ${t("files", { n: num(f.fileCount) })} · ${when(f.indexedAt)}`, badge: badge(f.state),
  }));
  const candidates = (s.candidates || []).filter((c) => !indexedPaths.has(c.path)).map((c) => row(c.path, {
    icon: "plus", tone: "brand", mono: true, wrap: true, sub: c.writable ? null : t("readOnly"),
    onclick: async () => { try { await api("POST", "nas", { path: c.path }); route(); } catch (e) { toast(e.message); } },
  }));
  show(
    h("h1", t("nasTitle")), intro(t("nasIntro")),
    group([rows.length ? rows : empty(t("noFolders")),
      row(t("reindex"), { icon: "arrows-clockwise", tone: "brand", sub: t("reindexHint"), onclick: async () => { await api("POST", "nas/reindex"); toast(t("indexingNow")); setTimeout(route, 1500); } })],
    { title: t("indexed") }),
    group(candidates.length ? candidates : empty(t("noCandidates")), { title: t("available"), note: candidates.length ? t("addHint") : null }));
  if (s.indexing || s.folders.some((f) => f.state === "indexing" || f.state === "pending")) timers.push(setInterval(route, 3000));
}

// --- phone backups (ADR 0024) -------------------------------------------------------------------------------------

async function renderBackup() {
  const s = await api("GET", "backup");
  const phones = s.phones.map((p) => {
    const u = p.usage || {};
    const roots = p.roots.map((r) => {
      const st = r.stats || {};
      const state = r.stopped ? ["idle", "backupStopped"] : r.paused ? ["warn", "backupPaused"] : r.active ? ["ok", "backupActive"] : ["idle", "backupInactive"];
      return row((r.volume === "primary" ? "" : `SD card ${r.volume}/`) + (r.path || "/"), {
        icon: "folder-simple", mono: true, badge: h("span.badge." + state[0], t(state[1])),
        sub: `${t("backupRootFiles", { n: num(st.files), stored: num(st.stored), nas: num(st.nas), waiting: num(st.waiting) })} · ${bytes(st.bytes)} · ${t("backupLastReport")}: ${when(r.lastReportAt)}`,
      });
    });
    const rename = () => {
      const name = input({ value: p.folder, maxlength: 120 });
      sheet(t("backupRename"), p.name, (close) => [
        group(fieldRow(t("backupFolder"), name), { note: t("backupRenamePrompt") }),
        actions(close, t("save"), async () => {
          if (!name.value || name.value === p.folder) return;
          try { await api("PUT", `backup/${encodeURIComponent(p.physicalDeviceId)}/folder`, { folder: name.value }); route(); } catch (e) { toast(e.message); }
        }, { danger: false }),
      ]);
    };
    const purge = () => {
      if (p.compressJournals) { toast(t("backupPurgeJournal")); return; }
      let msg = t("backupPurgeConfirm", { name: p.name, entries: num(u.entries) });
      if (u.pinned) msg += "\n\n" + t("backupPurgePinned", { pinned: num(u.pinned) });
      if (p.compressedKept) msg += "\n\n" + t("backupPurgeCompressed", { n: num(p.compressedKept) });
      msg += "\n\n" + t("backupPurgeForeign", { folder: p.folder });
      confirmSheet(t("backupPurge"), msg, t("backupPurge"), async () => {
        try {
          const res = await api("POST", `backup/${encodeURIComponent(p.physicalDeviceId)}/purge`, { confirmPinned: u.pinned || 0, confirmCompressed: p.compressedKept || 0 });
          toast(res.keptFiles ? t("backupPurgedKept", { n: num(res.keptFiles), folder: p.folder }) : t("backupPurged"));
          route();
        } catch (e) { toast(e.message); route(); }
      });
    };
    const manage = () => sheet(p.name, `${t("backupFolder")}: ${p.folder}`, (close) => [
      group(row(t("backupRename"), { icon: "pencil-simple", sub: t("backupRenameHint"), act: "rename", onclick: () => { close(); rename(); } })),
      group(row(t("backupPurge"), { icon: "trash", tone: "danger", act: "purge", onclick: () => { close(); purge(); } }),
        { title: t("backupPurgeGroup"), note: t("backupPurgeHint", { folder: p.folder }) }),
    ]);
    return group([
      row(p.folder, { icon: "hard-drives", mono: true, sub: t("backupFolder"), chevron: true, act: "phone", onclick: manage,
        badge: h("span.badge." + (p.live ? "ok" : "idle"), t(p.live ? "backupLive" : "backupNotLive")) }),
      row(t("backupOwn"), { value: pair(u.ownFiles, u.ownBytes) }),
      row(t("backupShared"), { value: pair(u.sharedFiles, u.sharedBytes), sub: t("backupSharedHint") }),
      row(t("backupNas"), { value: pair(u.nasFiles, u.nasBytes) }),
      row(t("backupPinned"), { value: num(u.pinned), sub: u.pinned ? t("backupPinnedHint") : null }),
      row(t("backupDeleted"), { value: num(u.deletedFromPhone) }),
      row(t("backupWaiting"), { value: num(u.waiting) }),
      roots,
    ], { title: p.name });
  });
  show(
    h("h1", t("backupTitle")), intro(t("backupIntro")),
    s.available ? null : group(row(t("backupNotSet"), { icon: "warning-circle", tone: "warn", wrap: true })),
    s.lost ? group(row(t("backupLost", { n: num(s.lost) }), { icon: "warning-circle", tone: "warn", wrap: true })) : null,
    phones.length ? phones : group(empty(t("backupNone"))),
    group(switchRow(t("backupKeepNas"), t("backupKeepNasHint"), s.keepNasCopies, async (on) => {
      try { await api("PUT", "backup/settings", { keepNasCopies: on }); toast(t("saved")); } catch (e) { toast(e.message); route(); }
    }), { title: t("settingsTitle") }));
}

// --- video compression (ADR 0025) ----------------------------------------------------------------------------------

// targetWhy words why a compression target (or the feature) is off.
function targetWhy(r) {
  if (r === "no_gpu" || r === "no_tools") return t("compressNoGpu_" + r);
  if (r === "no_backup_root") return t("compressNoBackupRoot");
  return t("compressWrite_" + (r || "no_write_mount"));
}

async function renderCompress() {
  const s = await api("GET", "compress");
  const g = s.gpu || {};
  const a = s.accounting || {};
  const att = s.attention || {};
  const save = async (body) => { try { await api("PUT", "compress/settings", body); toast(t("saved")); } catch (e) { toast(e.message); route(); } };
  const windowText = input({ value: s.window || "01:00-08:00", maxlength: 11, disabled: !s.window, class: "input mono" });
  windowText.addEventListener("change", () => save({ window: windowText.value }));
  const days = input({ type: "number", min: 1, max: 3650, value: s.trashDays });
  days.addEventListener("change", () => save({ trashDays: Number(days.value) }));
  const reason = (r) => t("compressReason_" + r) === "compressReason_" + r ? r : t("compressReason_" + r);
  const counts = (m) => Object.entries(m || {}).map(([k, v]) => `${reason(k)}: ${num(v)}`).join(" · ") || "—";
  const ok = (yes) => h("span.badge." + (yes ? "ok" : "warn"), t(yes ? "compressAvailable" : "compressUnavailable"));
  const jobs = (s.jobs || []).map((j) => row(`${j.name || (j.auto ? t("compressAuto") : t("compressJob"))} · ${j.profile}`, {
    icon: j.auto ? "arrows-clockwise" : "folder-simple",
    sub: `${when(j.createdAt)} · ${t("compressDone", { done: num(j.progress.done), all: num(j.progress.done + j.progress.toDo) })} · ${t("compressSaved")}: ${bytes(j.bytes.saved)} · ${t("compressInTrash")}: ${bytes(j.bytes.inTrash)}`,
    badge: h("span.badge." + (j.state === "active" ? "ok" : j.state === "paused" ? "warn" : "idle"), t("compressJob_" + j.state)),
  }));
  const items = (s.items || []).map((it) => row(it.name || it.itemId, {
    icon: it.logAvailable ? "file-text" : null, mono: true,
    href: it.logAvailable ? `api/compress/items/${encodeURIComponent(it.id)}/log` : null, newTab: it.logAvailable,
    sub: [it.state, it.reason ? reason(it.reason) : null, it.outSize ? `${bytes(it.size)} → ${bytes(it.outSize)}` : bytes(it.size),
      it.q ? `cq ${it.q}` : null, it.vmaf ? `VMAF ${it.vmaf.mean} (${it.vmaf.mode})` : null, it.decoder || null].filter(Boolean).join(" · "),
  }));
  const force = (it) => {
    const name = it.name || it.itemId;
    const msg = it.state === "ready" ? t("compressForceReady", { name }) : t("compressForceRestore", { name, days: num(s.trashDays) });
    confirmSheet(t("compressForceTitle", { name }), msg, t("compressForce"), async () => {
      try { await api("POST", `compress/items/${encodeURIComponent(it.id)}/force-cancel`); toast(t("compressForced")); }
      catch (e) { toast(e.message); }
      route();
    });
  };
  const waiting = (s.waiting || []).map((it) => row(it.name || it.itemId, {
    icon: "warning-circle", tone: "warn", mono: true, chevron: true, act: "force", onclick: () => force(it),
    sub: [it.state, it.direction || null, it.stalledAt ? `${t("compressOldest")}: ${when(it.stalledAt)}` : null].filter(Boolean).join(" · "),
  }));
  show(
    h("h1", t("compressTitle")), intro(t("compressIntro")),
    group([
      row(s.feature ? t("compressFeatureOn") : t("compressFeatureOff", { why: targetWhy(s.featureReason || g.reason || "no_gpu") }),
        { icon: s.feature ? "check" : "warning-circle", tone: s.feature ? null : "warn", wrap: true }),
      att.stalled ? row(t("compressStalled", { n: num(att.stalled), since: when(att.stalledSince) }), { icon: "warning-circle", tone: "warn", wrap: true }) : null,
      att.untrackedTrash ? row(t("compressUntracked", { n: num(att.untrackedTrash) }), { icon: "warning-circle", tone: "warn", wrap: true }) : null,
      row(g.available ? `${g.gpu || "GPU"} · ${t("compressDriver")} ${g.driver || "?"}` : t("compressNoGpu_" + (g.reason || "no_gpu")), {
        wrap: true, badge: ok(g.available),
        sub: `${t("compressCodecs")}: ${(g.codecs || []).join(", ") || "—"} · VMAF ${g.vmaf ? "✓" : "✗"} · CUDA ${g.cudaDecode ? "✓" : "✗"} · exiftool ${g.exiftool ? "✓" : "✗"} · ${t("compressChecked")} ${when(g.checkedAt)}`,
      }),
      row(t("compressWriteMount"), { wrap: true, sub: t(s.nasWrite ? "compressWriteMountOk" : "compressWriteMountMissing"), badge: ok(s.nasWrite) }),
      ["nas", "phone", "backup"].map((k) => {
        const tg = (s.targets || {})[k] || {};
        return row(t("compressTarget_" + k), { wrap: true, sub: tg.ok ? t("compressTargetOk") : targetWhy(tg.reason), badge: ok(tg.ok) });
      }),
      row(t("compressCheck"), { icon: "arrows-clockwise", tone: "brand", onclick: async () => { await api("POST", "compress/detect").catch(() => {}); route(); } }),
    ], { title: t("compressServerTitle"), note: t("compressHoardRule") }),
    group([
      row(t("compressSessions"), { value: num(s.sessions) }),
      row(t("compressSaved"), { value: bytes(a.saved) }),
      row(t("compressInTrash"), { value: pair(a.inTrash, a.inTrashBytes), sub: a.oldestInTrash ? `${t("compressOldest")}: ${when(a.oldestInTrash)}` : null }),
      row(t("compressGpuTime"), { value: `${num(Math.round((a.gpuMs || 0) / 60000))} min` }),
      row(t("compressSkipped"), { sub: counts(a.skipped) }),
      row(t("compressFailed"), { sub: counts(a.failed) }),
    ], { title: t("compressTotalsTitle") }),
    group([
      switchRow(t("compressPause"), t("compressPauseHint"), s.pauseWhileBusy, (on) => save({ pauseWhileBusy: on })),
      switchRow(t("compressWindow"), t("compressWindowHint"), !!s.window, (on) => { windowText.disabled = !on; save({ window: on ? windowText.value : "" }); }),
      fieldRow(t("compressWindowTimes"), windowText),
      switchRow(t("compressAv1"), t("compressAv1Hint"), s.offerAv1, (on) => save({ offerAv1: on })),
      fieldRow(t("compressTrashDays"), days, t("compressTrashDaysHint")),
    ], { title: t("settingsTitle") }),
    waiting.length ? group(waiting, { title: t("compressWaiting"), note: t("compressWaitingHint") }) : null,
    group(jobs.length ? jobs : empty(t("compressNoJobs")), { title: t("compressJobs") }),
    group(items.length ? items : empty(t("compressNoJobs")), { title: t("compressItems") }));
  if ((s.jobs || []).some((j) => j.state === "active" && j.progress.toDo > 0)) timers.push(setInterval(route, 5000));
}

// --- boot ---------------------------------------------------------------------------------------------------------

function applyTheme(v) {
  const root = document.documentElement;
  root.classList.toggle("light", v === "light");
  root.classList.toggle("dark", v === "dark");
}

const langSelect = document.getElementById("lang");
const themeSelect = document.getElementById("theme");
langSelect.value = lang;
themeSelect.value = store.get("theme") || "system";
applyTheme(themeSelect.value);
langSelect.addEventListener("change", () => { lang = langSelect.value; store.set("lang", lang); applyChrome(); route(); });
themeSelect.addEventListener("change", () => { store.set("theme", themeSelect.value); applyTheme(themeSelect.value); });
document.getElementById("signout").addEventListener("click", async () => { await api("POST", "logout").catch(() => {}); route(); });
window.addEventListener("hashchange", () => route());
applyChrome();
route();
