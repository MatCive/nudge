/*
 * Renders the tutor conversation: Markdown (markdown-it) with formulas (KaTeX).
 * Called from Kotlin (ui/ChatScreen.kt):
 *   nudgeRender(json)          whole conversation: {empty, textScale, messages: [{id, role, text, thumbs, state, note}]}
 *   nudgeUpdate(id, text, st)  one message while it streams
 *   nudgeSpeaking(id)          which message is being read aloud (null = none)
 * Tapping "Listen" calls NudgeBridge.read(id) in Kotlin.
 * role: "student" | "tutor"; state: "streaming" | "done" | "error".
 */
"use strict";

const md = window.markdownit({ html: false, linkify: false, breaks: true, typographer: false });

// Links are never followed inside the chat.
md.renderer.rules.link_open = () => "<span>";
md.renderer.rules.link_close = () => "</span>";

/** Replaces formulas with placeholders, renders Markdown, then puts the formulas back as KaTeX. */
function renderMarkdown(src) {
  const formulas = [];
  const hold = (tex, display) => {
    formulas.push({ tex, display });
    return "MATHPH" + (formulas.length - 1) + "XQ";
  };
  const text = src
    .replace(/\$\$([\s\S]+?)\$\$/g, (_, tex) => hold(tex, true))
    .replace(/\\\[([\s\S]+?)\\\]/g, (_, tex) => hold(tex, true))
    .replace(/\\\(([\s\S]+?)\\\)/g, (_, tex) => hold(tex, false))
    .replace(/(^|[^\\$])\$([^\s$](?:[^$\n]*?[^\s$\\])?)\$(?!\d)/g, (_, pre, tex) => pre + hold(tex, false));
  const html = md.render(text);
  return html.replace(/MATHPH(\d+)XQ/g, (_, i) => {
    const f = formulas[Number(i)];
    try {
      return katex.renderToString(f.tex, { displayMode: f.display, throwOnError: false, output: "html" });
    } catch (e) {
      return escapeHtml(f.tex);
    }
  });
}

function escapeHtml(s) {
  return s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}

const TYPING = '<span class="typing"><span></span><span></span><span></span></span>';

function bodyHtml(role, text, state) {
  if (role === "student") return '<div class="text">' + escapeHtml(text) + "</div>";
  if (state === "streaming" && text.trim() === "") return TYPING;
  return renderMarkdown(text);
}

function nearBottom() {
  return window.innerHeight + window.scrollY >= document.body.scrollHeight - 80;
}

function scrollToBottom() {
  window.scrollTo(0, document.body.scrollHeight);
}

function messageNode(m) {
  const node = document.createElement("div");
  node.className = "msg " + m.role + (m.state === "error" ? " error" : "");
  node.id = "m-" + m.id;
  if (m.thumbs && m.thumbs.length) {
    const thumbs = document.createElement("div");
    thumbs.className = "thumbs";
    m.thumbs.forEach((src) => {
      const img = document.createElement("img");
      img.src = src;
      img.alt = "";
      thumbs.append(img);
    });
    node.append(thumbs);
  }
  const body = document.createElement("div");
  body.className = "body";
  body.innerHTML = bodyHtml(m.role, m.text, m.state);
  node.append(body);
  if (m.role === "tutor" && m.state === "done" && m.text.trim() !== "" && window.NudgeBridge) {
    const listen = document.createElement("button");
    listen.className = "listen";
    listen.dataset.id = String(m.id);
    listen.onclick = () => window.NudgeBridge.read(String(m.id));
    node.append(listen);
  }
  if (m.note) {
    const note = document.createElement("div");
    note.className = "note";
    note.textContent = m.note;
    node.append(note);
  }
  return node;
}

window.nudgeRender = function (data) {
  document.body.style.fontSize = 18 * (data.textScale || 1) + "px";
  const root = document.getElementById("messages");
  const nodes = data.messages.map(messageNode);
  if (nodes.length === 0 && data.empty) {
    const empty = document.createElement("p");
    empty.className = "empty";
    empty.textContent = data.empty;
    nodes.push(empty);
  }
  root.replaceChildren(...nodes);
  labels = { listen: data.listenLabel || "Listen", stop: data.stopLabel || "Stop" };
  window.nudgeSpeaking(data.speakingId === undefined ? null : data.speakingId);
  scrollToBottom();
};

let labels = { listen: "Listen", stop: "Stop" };
window.nudgeSpeaking = function (id) {
  document.querySelectorAll("button.listen").forEach((b) => {
    const on = id !== null && b.dataset.id === String(id);
    b.textContent = on ? "■ " + labels.stop : "🔊 " + labels.listen;
    b.classList.toggle("on", on);
  });
};

let pending = null;
window.nudgeUpdate = function (id, text, state) {
  // Coalesce fast updates into one render per frame.
  const first = pending === null;
  pending = { id, text, state };
  if (!first) return;
  requestAnimationFrame(() => {
    const p = pending;
    pending = null;
    const body = document.querySelector("#m-" + p.id + " .body");
    if (!body) return;
    const stick = nearBottom();
    body.innerHTML = bodyHtml("tutor", p.text, p.state);
    if (stick) scrollToBottom();
  });
};
