// Tests for card-size.mjs (dev-practices v1; from Shoebox TASK-679 and Stocker TASK-1119/1120). It reports, it never gates.
// The repo tests run with no dev-practices.json, so they test the DEFAULTS; the config test below sets one.
//
// The repo-level tests run the REAL script, as its entry point, against a throwaway git repo — no
// stubbed git — because the classification only matters through the diff it is mapped onto (the
// TASK-377 class: a unit that is correct and never reached).

import test from "node:test";
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, writeFileSync, mkdirSync, rmSync, realpathSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

import { classifyLines, languageFor, isTestPath, excludedPath, LANGUAGES } from "./card-size.mjs";

const SCRIPT = join(dirname(fileURLToPath(import.meta.url)), "card-size.mjs");

const kinds = (text, ext) => classifyLines(text, LANGUAGES[ext]);

test("TS: line, block and JSDoc comments; trailing comment is code; blanks", () => {
  const src = [
    "// a line comment",
    "/**",
    " * JSDoc",
    " */",
    "const a = 1; // why",
    "",
    "/* x */ foo();",
    "  /* one-liner */",
  ].join("\n");
  assert.deepEqual(kinds(src, "ts"), ["comment", "comment", "comment", "comment", "code", "blank", "code", "comment"]);
});

test("TS: comment tokens inside strings and template literals are code", () => {
  const src = ['const u = "http://x"; const s = "/*";', "const t = `", "// inside a template", "`;", "bar();"].join("\n");
  assert.deepEqual(kinds(src, "ts"), ["code", "code", "code", "code", "code"]);
});

test("#, -- and CSS comments", () => {
  assert.deepEqual(kinds("# c\necho '#' # x\n", "sh"), ["comment", "code", "blank"]);
  assert.deepEqual(kinds("-- c\nSELECT 1; -- x\n/* b\n b */", "sql"), ["comment", "code", "comment", "comment"]);
  assert.deepEqual(kinds("/* c */\na { color: red; }\n// not a css comment", "css"), ["comment", "code", "code"]);
});

test("docstrings count as comment (Python, Julia); an assigned triple-quoted string is code", () => {
  assert.deepEqual(kinds('def f():\n    """Doc\n    more"""\n    x = """s\n    t"""', "py"), ["code", "comment", "comment", "code", "code"]);
  assert.deepEqual(kinds('"""\n    f(x)\nDoc.\n"""\nf(x) = 1 # c\n#= b\n=#', "jl"), ["comment", "comment", "comment", "comment", "code", "comment", "comment"]);
});

test("unknown extensions have no language; test and excluded paths follow the repo's naming", () => {
  assert.equal(languageFor("a/b.weird"), null);
  assert.ok(languageFor("deploy/Dockerfile"));
  // Stocker's naming (TASK-1119): vitest/node:test/*.test.sh, test_*.py, test-*.sh, and test dirs (Julia's <pkg>/test/).
  for (const p of ["a/x.test.ts", "a/x.browser.test.tsx", "a/__tests__/y.ts", "tools/lanes/test_holds.py",
    "tools/board/test-card-lock.sh", "tools/x.test.sh", "servers/trading/test/runtests.jl", "mercury/tests/a.jl"])
    assert.ok(isTestPath(p), p);
  for (const p of ["a/test-utils.ts", "a/latest.ts", "src/e2e/x.ts", "a/attest/x.jl", "a/test_data.json", "servers/trading/src/testing.jl"])
    assert.ok(!isTestPath(p), p);
  for (const p of ["backlog/tasks/t.md", "web/dist/a.js", "servers/database/src/generated/prisma/x.ts", "package-lock.json",
    "servers/trading/Manifest.toml", "x/yarn.lock", "shared/transport/mrpc/trading.generated/trading.proto"])
    assert.ok(excludedPath(p), p);
  assert.ok(!excludedPath("docs/process/card-review.md"));
  assert.ok(!excludedPath("src/generator.ts"));
});

// ── against a real repo, through the real entry point ─────────────────────────────────────────

// TASK-680 (1): a git hook, a worktree push and tools/git/private-commit.sh export GIT_INDEX_FILE / GIT_DIR /
// GIT_WORK_TREE; inherited, they would point the throwaway repo's git at the REAL repo and commit into it.
// git's system and global config are also cut off (GIT_CONFIG_NOSYSTEM, GIT_CONFIG_GLOBAL), so the tests do
// not depend on this machine's git setup; the repos themselves live under a temporary directory.
const ENV = Object.fromEntries(Object.entries(process.env).filter(([k]) => !k.startsWith("GIT_")));
Object.assign(ENV, { GIT_CONFIG_NOSYSTEM: "1", GIT_CONFIG_GLOBAL: "/dev/null" });

function repo(t) {
  const dir = mkdtempSync(join(tmpdir(), "card-size-"));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const g = (...a) => execFileSync("git", ["-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false", ...a], { cwd: dir, encoding: "utf8", env: ENV });
  g("init", "-q", "-b", "main");
  const write = (files) => {
    for (const [p, body] of Object.entries(files)) {
      mkdirSync(join(dir, dirname(p)), { recursive: true });
      if (body === null) rmSync(join(dir, p));
      else writeFileSync(join(dir, p), body);
    }
    g("add", "-A");
    g("commit", "-q", "--allow-empty", "-m", "c");
    return g("rev-parse", "HEAD").trim();
  };
  const run = (args, sub = "") => execFileSync(process.execPath, [SCRIPT, ...args], { cwd: join(dir, sub), encoding: "utf8", env: ENV, stdio: ["ignore", "pipe", "pipe"] });
  const size = (range, sub) => JSON.parse(run(["--range", range, "--json"], sub));
  return { dir, write, size, run, g };
}

const longJsDoc = ["/**", ...Array.from({ length: 20 }, (_, i) => ` * line ${i}`), " */", "export const x = 1;", ""].join("\n");

test("PLANT: a diff of only comments reports 0 code — including a hunk that starts mid-JSDoc", (t) => {
  const { write, size } = repo(t);
  const a = write({ "src/a.ts": longJsDoc, "src/b.sh": "echo hi\n" });
  // Edit line 12 of the JSDoc: with -U0 the hunk carries no `/**`, so only whole-file classification
  // can see it is a comment.
  const b = write({
    "src/a.ts": longJsDoc.replace(" * line 10", " * line ten, reworded"),
    "src/b.sh": "# explain\necho hi\n",
  });
  const r = size(`${a}..${b}`);
  assert.equal(r.source.code, 0);
  assert.equal(r.source.comment, 3); // one removed + one added JSDoc line, one added `#` line
  assert.equal(r.band, "S");
});

test("PLANT: a diff of only tests reports 0 source code", (t) => {
  const { write, size } = repo(t);
  const a = write({ "src/a.ts": "export const x = 1;\n" });
  const b = write({ "src/a.test.ts": "// t\nimport { x } from './a';\ntest('x', () => {});\n", "pkg/test/s.jl": "@test f()\n" });
  const r = size(`${a}..${b}`);
  assert.deepEqual(r.source, { code: 0, comment: 0, blank: 0 });
  assert.deepEqual(r.test, { code: 3, comment: 1, blank: 0 });
});

test("removed lines count; a deletion-only change reports its removed code lines", (t) => {
  const { write, size } = repo(t);
  const a = write({ "src/gone.ts": "// c\nexport const a = 1;\nexport const b = 2;\n", "src/keep.ts": "/*\n doc\n*/\nfoo();\n" });
  const b = write({ "src/gone.ts": null, "src/keep.ts": "/*\n doc\n*/\n" });
  const r = size(`${a}..${b}`);
  assert.deepEqual(r.source, { code: 3, comment: 1, blank: 0 });
});

test("excluded, generated, unknown and prose files are separated from source", (t) => {
  const { write, size } = repo(t);
  const a = write({ "README.md": "x\n" });
  const b = write({
    "backlog/tasks/t.md": "card\n",
    "package-lock.json": "{}\n",
    "src/gen.ts": "// do not edit by hand\nexport const a = 1;\n",
    "src/data.weird": "stuff\n",
    "docs/x.md": "# Heading\n\nprose\n",
    "src/real.ts": "export const y = 2;\n",
  });
  const r = size(`${a}..${b}`);
  assert.equal(r.source.code, 2); // real.ts + the unknown file, which is listed
  assert.deepEqual(r.unknown, ["src/data.weird"]);
  assert.deepEqual(r.generated, ["src/gen.ts"]);
  assert.deepEqual(r.excluded.sort(), ["backlog/tasks/t.md", "package-lock.json"]);
  assert.equal(r.prose.code, 2);
});

test("A...B counts from the merge-base, not from A's tip", (t) => {
  const { write, size, g } = repo(t);
  const base = write({ "src/a.ts": "a();\n" });
  const mainTip = write({ "src/m.ts": "m1();\nm2();\nm3();\n" }); // main moves on
  g("checkout", "-q", "-b", "side", base);
  const side = write({ "src/a.ts": "a();\nb();\n" });
  assert.equal(size(`${mainTip}...${side}`).source.code, 1); // only the branch's own line
  assert.equal(size(`${mainTip}..${side}`).source.code, 4); // two-dot: also undoes main's three
});

test("the text report names the band and the size line", (t) => {
  const { write, run } = repo(t);
  const a = write({ "src/a.ts": "a();\n" });
  const b = write({ "src/a.ts": "a();\n// why\nb();\n", "src/a.test.ts": "t();\n" });
  assert.match(run(["--range", `${a}..${b}`]), /size S → 1 code \/ 1 comment \/ 1 test/);
});

test("a bad range exits 2 with a message, not a stack", (t) => {
  const { run } = repo(t);
  assert.throws(() => run(["--range", "nope...HEAD"]), (e) => e.status === 2 && /card-size:/.test(e.stderr));
});

// ── TASK-680's gaps, fixed in this copy ───────────────────────────────────────────────────────

test("TASK-680 (2): a triple-quoted call argument or value is code; a docstring at a statement boundary is comment", () => {
  // Julia: a string passed to a call, opening its own line, is an argument, not documentation.
  assert.deepEqual(kinds('foo(\n    """\n    text\n    """)', "jl"), ["code", "code", "code", "code"]);
  assert.deepEqual(kinds('x =\n    """\n    s\n    """', "jl"), ["code", "code", "code", "code"]);
  // ...while a docstring after a finished statement still is one.
  assert.deepEqual(kinds('f(x) = 1\n"""\nDoc.\n"""\ng(x) = 2', "jl"), ["code", "comment", "comment", "comment", "code"]);
  // Python: `def f():` ends with ':', and the docstring under it stays a comment; a call argument is code.
  assert.deepEqual(kinds('def f():\n    """Doc"""\n    g(\n        """arg"""\n    )', "py"), ["code", "comment", "code", "code", "code"]);
});

test("TASK-680 (3): run from a subdirectory it counts the whole repo", (t) => {
  const { write, size } = repo(t);
  const a = write({ "src/a.ts": "a();\n", "web/x/b.ts": "b();\n" });
  const b = write({ "src/a.ts": "a();\nc();\n", "web/x/b.ts": "b();\nd();\n" });
  assert.equal(size(`${a}..${b}`, "web/x").source.code, 2);
});

test("TASK-680 (4): --range=A..B is read, not ignored; a bare --range is an error", (t) => {
  const { write, run } = repo(t);
  const a = write({ "src/a.ts": "a();\n" });
  const b = write({ "src/a.ts": "a();\nb();\nc();\n" });
  assert.equal(JSON.parse(run([`--range=${a}..${b}`, "--json"])).source.code, 2);
  assert.throws(() => run(["--range"]), (e) => e.status === 2 && /needs a value/.test(e.stderr));
});

test("TASK-680 (1): an inherited GIT_INDEX_FILE / GIT_DIR cannot reach the throwaway repo", (t) => {
  const { dir, g } = repo(t);
  // ENV strips every GIT_ variable; the throwaway repo's git therefore names its own directory.
  assert.ok(!Object.keys(ENV).some((k) => /^GIT_(DIR|WORK_TREE|INDEX_FILE)$/.test(k)));
  assert.equal(realpathSync(g("rev-parse", "--show-toplevel").trim()), realpathSync(dir));
});


test("review F1: an extensionless script is classified by its shebang; justfile by name", (t) => {
  const { write, size } = repo(t);
  const a = write({ "tools/x/claude-thing": "#!/usr/bin/env python3\nprint(1)\n", "tools/x/hook": "#!/bin/bash\necho a\n",
    "run/justfile": "run:\n\techo\n", "tools/x/blob": "data\n" });
  const b = write({ "tools/x/claude-thing": "#!/usr/bin/env python3\n# why\n\"\"\"doc\"\"\"\nprint(1)\n",
    "tools/x/hook": "#!/bin/bash\n# why\necho a\n", "run/justfile": "# why\nrun:\n\techo\n", "tools/x/blob": "data\nmore\n" });
  const r = size(`${a}..${b}`);
  assert.deepEqual(r.source, { code: 1, comment: 4, blank: 0 });   // only the unknown blob's line is code
  assert.deepEqual(r.unknown, ["tools/x/blob"]);
});

test("TASK-1120: docs/evidence/ is its own row, never source, test or unknown", (t) => {
  const { write, size, run } = repo(t);
  const a = write({ "src/a.jl": "a() = 1\n" });
  const b = write({ "src/a.jl": "a() = 1\nb() = 2\n", "docs/evidence/T-1/drive.log": "x\ny\n",
    "docs/evidence/T-1/repro.jl": "# why\nrun()\n", "docs/evidence/T-1/test_check.py": "assert 1\n",
    "docs/evidence/T-1/findings.md": "# Found\nit\n" });
  const r = size(`${a}..${b}`);
  assert.deepEqual(r.source, { code: 1, comment: 0, blank: 0 });
  assert.deepEqual(r.test, { code: 0, comment: 0, blank: 0 });
  assert.deepEqual(r.unknown, []);
  assert.equal(r.evidence.code + r.evidence.comment, 7);   // evidence wins over prose for its markdown
  assert.equal(r.prose.code, 0);
  assert.match(run(["--range", `${a}..${b}`]), /evidence\s+7 lines/);
});

test("a project's dev-practices.json replaces a rule's default (it does not merge)", (t) => {
  const { dir, write, size } = repo(t);
  writeFileSync(join(dir, "dev-practices.json"), JSON.stringify({ config: {
    cardSize: { defaultRange: "HEAD~1..HEAD" },
    paths: { tests: ["(^|/)e2e/"], exclude: ["^backlog/", "^docs/linear/"], evidence: [] } } }));
  const a = write({ "src/a.ts": "a();\n" });
  const b = write({ "e2e/s.spec.ts": "t();\n", "src/x.test.ts": "u();\n", "docs/linear/SHOE-1.md": "card\n",
    "docs/evidence/T/log.txt": "x\n", "dev-practices.json": readFileSync(join(dir, "dev-practices.json"), "utf8") });
  const r = size(`${a}..${b}`);
  assert.equal(r.test.code, 1);                       // e2e/ is a test; x.test.ts is NOT (the default was replaced)
  assert.ok(r.excluded.includes("docs/linear/SHOE-1.md"));
  assert.equal(r.evidence.code + r.evidence.comment, 0);   // no evidence rule: counted as source (unknown ext)
  assert.equal(JSON.parse(execFileSync(process.execPath, [SCRIPT, "--json"], { cwd: dir, encoding: "utf8", env: ENV })).range, "HEAD~1..HEAD");
});

test("dev-practices.json and the files a project adopted are vendored, never the card's code", (t) => {
  const { dir, write, size } = repo(t);
  const cfg = JSON.stringify({ adopt: [{ from: "tools/x.mjs", to: "vendor/x.mjs" }], config: {} });
  const a = write({ "src/a.ts": "a();\n" });
  const b = write({ "dev-practices.json": cfg, "vendor/x.mjs": "x();\ny();\n", "src/a.ts": "a();\nb();\n" });
  writeFileSync(join(dir, "dev-practices.json"), cfg);
  const r = size(`${a}..${b}`);
  assert.equal(r.source.code, 1);
  assert.ok(r.excluded.includes("vendor/x.mjs") && r.excluded.includes("dev-practices.json"));
});
