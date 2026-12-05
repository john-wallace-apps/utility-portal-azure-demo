#!/usr/bin/env node
//
// card-size.mjs — a card's size, split into code, comment and blank lines, for source and for tests
// separately. the project's plan rules holds only the SOURCE CODE count to the size band;
// comments and tests are reported beside it and never banded.
//
// dev-practices v1 (ADR-DP-001). From Shoebox scripts/card-size.mjs @9928b20a (Shoebox TASK-679) as ported
// and fixed by Stocker TASK-1119/1120 (Shoebox TASK-680's gaps, the shebang rule, the evidence row). The
// project's rules come from its dev-practices.json (the PROJECT CONFIG block below).
// Compensates for: size bands inflated by comments and tests. Sunset: planned band = actual for a quarter.
//
//   node <dev-practices>/tools/card-size/card-size.mjs                   # main...HEAD
//   node <dev-practices>/tools/card-size/card-size.mjs --range A..B      # or A...B (from their merge-base); --range=A..B too
//   node <dev-practices>/tools/card-size/card-size.mjs --json
//
// A line is an added or removed line in the diff — the same line `git diff --numstat` counts.
//
// ── how a line is classified ─────────────────────────────────────────────────────────────────
//
// Each changed file is classified WHOLE, on each side (`<base>:<path>` for removed lines, `<head>:<path>`
// for added ones), and the diff's line numbers pick lines out of that. A hunk can start in the middle
// of a `/* … */` block; read on its own, ` * text` has no context and cannot be told from code.
//
// A line is `comment` when everything on it that is not whitespace sits inside a comment (or a
// docstring); `blank` when there is nothing; otherwise `code` — so `foo(); // why` is code.
//
// ── extending it (the port to another repo) ──────────────────────────────────────────────────
//
// LANGUAGES is keyed by extension (and FILENAMES by basename). Each entry names its line-comment
// tokens, block-comment pairs, string quotes, and optional docstring openers. An extension it does
// not know counts as code and is LISTED in the output, so a gap is seen rather than assumed.
//
// Known limits, chosen: regex literals are not modelled (`/\/*/` could open a block), and a shell
// heredoc's `#` lines read as comments. Both are rare and the count is reported, never a gate.
// Also (Stocker TASK-1119 review): a quoted string is not carried across lines (a multi-line sh/Julia/SQL
// string's `#` line reads as a comment); an escaped backtick inside a JS template closes it early; a Julia
// char literal of a bracket (`'('`) moves the docstring bracket depth. JSX `{/* */}` reads as code.

import { execFileSync } from "node:child_process";
import { realpathSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

const C = { line: ["//"], block: [["/*", "*/"]], quotes: ['"', "'"], multiline: ["`"] };
const HASH = { line: ["#"], block: [], quotes: ['"', "'"], multiline: [] };
const PY = { ...HASH, multiline: ['"""', "'''"], docstring: ['"""', "'''"] };
const JULIA = { line: ["#"], block: [["#=", "=#"]], quotes: ['"'], multiline: ['"""'], docstring: ['"""'] };
const SQL = { line: ["--"], block: [["/*", "*/"]], quotes: ["'", '"'], multiline: [] };
const CSS = { line: [], block: [["/*", "*/"]], quotes: ['"', "'"], multiline: [] };
const SCSS = { ...CSS, line: ["//"] };
const MARKUP = { line: [], block: [["<!--", "-->"]], quotes: [], multiline: [] };
const NONE = { line: [], block: [], quotes: [], multiline: [] };

export const LANGUAGES = {
  ...Object.fromEntries(
    ["ts", "tsx", "mts", "cts", "js", "jsx", "mjs", "cjs", "prisma", "graphql", "go", "rs", "swift", "java", "kt", "c", "h"]
      .map((e) => [e, C]),
  ),
  sh: HASH, bash: HASH, zsh: HASH, yml: HASH, yaml: HASH, toml: HASH, rb: HASH, conf: HASH, env: HASH,
  py: PY,
  jl: JULIA,
  sql: SQL,
  css: CSS, scss: SCSS,
  html: MARKUP, svg: MARKUP, xml: MARKUP, astro: MARKUP,
  json: NONE, txt: NONE,
};
export const FILENAMES = {
  Dockerfile: HASH, Makefile: HASH, Caddyfile: HASH, ".gitignore": HASH, ".dockerignore": HASH,
  ".gitattributes": HASH, ".npmrc": HASH, ".nvmrc": NONE, justfile: HASH,
};
// Prose is reported in its own row: it is neither code nor a comment on code (John to rule, TASK-679).
export const PROSE = new Set(["md", "mdx"]);

export function languageFor(path) {
  const base = path.split("/").pop();
  if (FILENAMES[base]) return FILENAMES[base];
  if (/^\.env(\.|$)/.test(base)) return HASH;
  if (/^Dockerfile\./.test(base)) return HASH;
  const ext = base.includes(".") ? base.split(".").pop() : "";
  return LANGUAGES[ext] ?? null;
}

// An extensionless script (claude-lane, card-lock, the githooks) is named by its shebang (TASK-1119 review F1).
export function languageFromShebang(text) {
  const m = /^#!\s*(?:\S*\/)?(?:env\s+(?:-\S+\s+)*)?(\S+)/.exec(text);
  if (!m) return null;
  const prog = m[1].replace(/[\d.]+$/, "");   // python3 -> python, bash -> bash
  return prog === "python" ? PY : ["sh", "bash", "zsh", "dash", "ksh"].includes(prog) ? HASH : prog === "node" ? C : null;
}

export function isProse(path) {
  return PROSE.has(path.split(".").pop());
}

// ── PROJECT CONFIG: `config.cardSize` and `config.paths` in the project's dev-practices.json ──────────
// (dev-practices ADR-DP-001). Every rule below has a default; a project's config REPLACES that rule's
// default (it does not merge), so a project states its whole rule in one place. Patterns are regexes.
//   { "config": { "cardSize": { "defaultRange": "origin/main...HEAD" },
//                 "paths": { "tests": [...], "exclude": [...], "evidence": [...] } } }
export const DEFAULTS = {
  defaultRange: "main...HEAD",
  tests: ["\\.test\\.[^/]+$", "(^|/)test_[^/]*\\.py$", "(^|/)test-[^/]*\\.sh$", "(^|/)(test|tests|__tests__)/"],
  exclude: ["^backlog/", "(^|/)(dist|generated|[^/]+\\.generated)/"],
  evidence: ["^docs/evidence/"],
};
const LOCKFILES = new Set(["package-lock.json", "npm-shrinkwrap.json", "yarn.lock", "pnpm-lock.yaml", "Manifest.toml", "Cargo.lock"]);
let config = null;
let adoptedPaths = [];
export function setConfig(c, adopted = []) { config = c; adoptedPaths = adopted; compiled = null; }   // tests; and loadConfig
let compiled = null;
function rules() {
  if (compiled) return compiled;
  const c = config ?? {};
  const pick = (k) => (c.paths && Array.isArray(c.paths[k]) ? c.paths[k] : DEFAULTS[k]).map((p) => new RegExp(p));
  compiled = { tests: pick("tests"), exclude: pick("exclude"), evidence: pick("evidence"),
    defaultRange: c.cardSize?.defaultRange ?? DEFAULTS.defaultRange,
    // Files copied in from dev-practices (an upgrade re-syncs them): vendored, not this card's code.
    adopted: new Set(adoptedPaths) };
  return compiled;
}
export function loadConfig(topDir) {
  try {
    const j = JSON.parse(readFileSync(join(topDir, "dev-practices.json"), "utf8"));
    setConfig(j.config ?? {}, (j.adopt ?? []).map((a) => a.to).filter((p) => typeof p === "string"));
  } catch (e) {
    if (e.code !== "ENOENT") throw new Error(`dev-practices.json: ${e.message}`);   // absent = defaults
    setConfig({});
  }
}
export function isTestPath(path) { return rules().tests.some((r) => r.test(path)); }
export function excludedPath(path) {
  return rules().exclude.some((r) => r.test(path)) || LOCKFILES.has(path.split("/").pop()) ||
    path.split("/").pop() === "dev-practices.json" || rules().adopted.has(path);
}
export function isEvidence(path) { return rules().evidence.some((r) => r.test(path)); }
export function defaultRange() { return rules().defaultRange; }
// ── end PROJECT CONFIG ──
const GENERATED = /do not edit by hand|@generated|auto-?generated|generated by /i;
export function isGenerated(text) {
  return GENERATED.test(text.split("\n", 5).join("\n"));
}

// Classify every line of a file: "code" | "comment" | "blank".
export function classifyLines(text, lang) {
  const lines = text.split("\n");
  if (!lang) return lines.map((l) => (l.trim() ? "code" : "blank"));
  const out = [];
  let open = null; // { close, kind: "comment" | "code" } carried across lines
  // TASK-680 (2): a triple quote is a docstring only at a statement boundary, never as a call argument
  // or a value: so track bracket depth and the last code character across lines.
  let depth = 0, last = "";
  for (const line of lines) {
    let code = false, comment = false, i = 0;
    while (i < line.length) {
      if (open) {
        const end = line.indexOf(open.close, i);
        const stop = end < 0 ? line.length : end + open.close.length;
        if (line.slice(i, stop).trim()) open.kind === "code" ? (code = true) : (comment = true);
        if (end < 0) break;
        i = stop;
        open = null;
        continue;
      }
      const rest = line.slice(i);
      if (/^\s/.test(rest)) { i++; continue; }
      // Block before line: Julia's `#=` also starts with its line token `#`.
      const block = lang.block.find(([o]) => rest.startsWith(o));
      if (block) { open = { close: block[1], kind: "comment" }; i += block[0].length; comment = true; continue; }
      if (lang.line.some((t) => rest.startsWith(t))) { comment = true; break; }
      const boundary = depth <= 0 && !/[=,([{+]/.test(last);
      const doc = !code && boundary && (lang.docstring ?? []).find((q) => rest.startsWith(q));
      if (doc) { open = { close: doc, kind: "comment" }; i += doc.length; comment = true; continue; }
      const multi = lang.multiline.find((q) => rest.startsWith(q));
      if (multi) { open = { close: multi, kind: "code" }; i += multi.length; code = true; last = multi[0]; continue; }
      const q = lang.quotes.find((t) => rest.startsWith(t));
      code = true;
      if (q) {
        let j = i + 1;
        while (j < line.length && line[j] !== q) j += line[j] === "\\" ? 2 : 1;
        i = j + 1;
        last = q;
      } else {
        const ch = line[i];
        if ("([{".includes(ch)) depth++;
        else if (")]}".includes(ch)) depth--;
        last = ch;
        i++;
      }
    }
    out.push(code ? "code" : comment ? "comment" : "blank");
  }
  return out;
}

// TASK-680 (3): every git call runs at the repo's top level, where --numstat's paths are rooted; run from a
// subdirectory, `git diff -- <path>` would resolve the path against the subdirectory and count 0.
let top = null;
const git = (args) => {
  top ??= execFileSync("git", ["rev-parse", "--show-toplevel"], { encoding: "utf8" }).trim();
  return execFileSync("git", ["-c", "core.quotePath=false", ...args], { cwd: top, encoding: "utf8", maxBuffer: 1 << 28 });
};

function resolveRange(range) {
  const sym = range.match(/^(.*)\.\.\.(.*)$/);
  if (sym) {
    const head = git(["rev-parse", "--verify", `${sym[2] || "HEAD"}^{commit}`]).trim();
    return { base: git(["merge-base", sym[1] || "HEAD", head]).trim(), head };
  }
  const two = range.match(/^(.*)\.\.(.*)$/);
  if (!two) throw new Error(`--range must be A..B or A...B, got ${range}`);
  return {
    base: git(["rev-parse", "--verify", `${two[1] || "HEAD"}^{commit}`]).trim(),
    head: git(["rev-parse", "--verify", `${two[2] || "HEAD"}^{commit}`]).trim(),
  };
}

// Changed files with their old and new paths; `-z` keeps non-ASCII paths unquoted.
function changedFiles(base, head) {
  const parts = git(["diff", "--numstat", "-z", "-M", base, head]).split("\0");
  const files = [];
  for (let k = 0; k < parts.length - 1; ) {
    const [added, removed, path] = parts[k].split("\t");
    if (path === "") { files.push({ binary: added === "-", from: parts[k + 1], to: parts[k + 2] }); k += 3; }
    else { files.push({ binary: added === "-" && removed === "-", from: path, to: path }); k += 1; }
  }
  return files;
}

// Old and new line numbers the diff touches.
function changedLineNumbers(base, head, file) {
  const paths = file.from === file.to ? [file.to] : [file.from, file.to];
  const diff = git(["diff", "-U0", "--no-color", "--no-ext-diff", "-M", base, head, "--", ...paths]);
  const removed = [], added = [];
  for (const m of diff.matchAll(/^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@/gm)) {
    const [os, oc = "1", ns, nc = "1"] = m.slice(1);
    for (let n = 0; n < +oc; n++) removed.push(+os + n);
    for (let n = 0; n < +nc; n++) added.push(+ns + n);
  }
  return { removed, added };
}

const show = (rev, path) => git(["cat-file", "blob", `${rev}:${path}`]);

export function cardSize(range = defaultRange()) {
  const { base, head } = resolveRange(range);
  const zero = () => ({ code: 0, comment: 0, blank: 0 });
  const totals = { source: zero(), test: zero(), prose: zero(), evidence: zero() };
  const excluded = [], generated = [], binary = [], unknown = [];
  for (const file of changedFiles(base, head)) {
    if (excludedPath(file.to) || excludedPath(file.from)) { excluded.push(file.to); continue; }
    if (file.binary) { binary.push(file.to); continue; }
    const { removed, added } = changedLineNumbers(base, head, file);
    const oldText = removed.length ? show(base, file.from) : "";
    const newText = added.length ? show(head, file.to) : "";
    if (isGenerated(newText || oldText)) { generated.push(file.to); continue; }
    const lang = languageFor(file.to) ?? (file.to.split("/").pop().includes(".") ? null : languageFromShebang(newText || oldText));
    const prose = isProse(file.to);
    const evidence = isEvidence(file.to);
    if (!lang && !prose && !evidence) unknown.push(file.to);
    const row = evidence ? totals.evidence : prose ? totals.prose : isTestPath(file.to) ? totals.test : totals.source;
    const tally = (text, numbers) => {
      const kinds = prose ? text.split("\n").map((l) => (l.trim() ? "code" : "blank")) : classifyLines(text, lang);
      for (const n of numbers) row[kinds[n - 1] ?? "blank"]++;
    };
    tally(oldText, removed);
    tally(newText, added);
  }
  const code = totals.source.code;
  // A project that also writes these thresholds in its plan rules keeps its own test that the two agree
  // (Stocker: tools/board/card-size-bands.test.mjs). The shared test does not check a project's docs.
  const band = code <= 100 ? "S" : code <= 300 ? "M" : code <= 1000 ? "L" : "over L — goes to John";
  return { range, base, head, ...totals, band, excluded, generated, binary, unknown };
}

export function formatReport(r) {
  const row = (name, t) => `  ${name.padEnd(8)}${String(t.code).padStart(7)}${String(t.comment).padStart(9)}${String(t.blank).padStart(7)}`;
  const test = r.test.code + r.test.comment;
  const lines = [
    `card-size: ${r.range} (base ${r.base.slice(0, 10)}, head ${r.head.slice(0, 10)}) — added + removed lines`,
    "              code  comment  blank",
    row("source", r.source),
    row("test", r.test),
    `  prose   ${String(r.prose.code).padStart(6)} lines (markdown; reported, not banded)`,
    `  evidence ${String(r.evidence.code + r.evidence.comment).padStart(5)} lines (the project's evidence paths; reported, not banded)`,
    `size ${r.band} → ${r.source.code} code / ${r.source.comment} comment / ${test} test`,
    `  only "code" is held to the band (the project's plan rules); comment and test are reported, never banded`,
  ];
  if (r.unknown.length) lines.push(`  unknown extension, counted as code: ${r.unknown.join(", ")}`);
  for (const [label, list] of [["excluded", r.excluded], ["generated", r.generated], ["binary", r.binary]])
    if (list.length) lines.push(`  ${label} (${list.length}): ${list.slice(0, 8).join(", ")}${list.length > 8 ? ", …" : ""}`);
  return lines.join("\n");
}

function isEntry() {
  try {
    return import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href;
  } catch {
    return false;
  }
}

if (isEntry()) {
  const args = process.argv.slice(2);
  // TASK-680 (4): `--range=X` as well as `--range X`; a bare `--range` is an error, never the default.
  const eq = args.find((a) => a.startsWith("--range="));
  const at = args.indexOf("--range");
  const range = eq ? eq.slice("--range=".length) : at >= 0 ? args[at + 1] : undefined;
  try {
    if ((at >= 0 && !args[at + 1]) || (eq && !range)) throw new Error("--range needs a value (A..B or A...B)");
    loadConfig(execFileSync("git", ["rev-parse", "--show-toplevel"], { encoding: "utf8" }).trim());
    const r = cardSize(range ?? defaultRange());
    console.log(args.includes("--json") ? JSON.stringify(r, null, 2) : formatReport(r));
  } catch (err) {
    console.error(`card-size: ${err.message.split("\n")[0]}`);
    process.exit(2);
  }
}
