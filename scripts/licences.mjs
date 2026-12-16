// Collects the licence texts of everything inside the two apps, because most licences ask for that.
// Stops the build when a Rust library or the page brings a licence that may not fit ours.
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync, readdirSync, writeFileSync } from "node:fs";
import { basename, dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const FITTING = ["MIT", "MIT-0", "Apache-2.0", "BSD-2-Clause", "BSD-3-Clause", "ISC", "Unicode-3.0", "BSL-1.0", "Unlicense", "Zlib", "0BSD"];
const TARGETS = ["aarch64-linux-android", "x86_64-linux-android"];

const read = (...path) => readFileSync(join(...path), "utf8").replaceAll("\r\n", "\n").trim();
const ours = read(root, "LICENSE");
const mit = (holder) => ours.replace(/Copyright.*/, `Copyright (c) ${holder}`);

/** Licence files of a library, also of code by others inside it. */
function files(folder) {
  return readdirSync(folder, { withFileTypes: true }).flatMap((entry) => {
    const path = join(folder, entry.name);
    if (entry.isDirectory()) return /^(tests?|benches|examples|node_modules|\..*)$/.test(entry.name) ? [] : files(path);
    return /^(un)?licen[cs]e|^copying|^copyright|^notice/i.test(entry.name) ? [path] : [];
  });
}

function rustLibraries() {
  const found = new Map();
  for (const target of TARGETS) {
    const cargo = (...args) => execFileSync("cargo", args, { cwd: join(root, "engine"), encoding: "utf8", maxBuffer: 1 << 28, stdio: ["ignore", "pipe", "inherit"] });
    const { packages } = JSON.parse(cargo("metadata", "--format-version", "1", "--filter-platform", target));
    const known = new Map(packages.map((p) => [`${p.name} v${p.version}`, p]));
    const tree = cargo("tree", "--target", target, "-e", "no-dev,no-build,no-proc-macro", "-p", "deskwizer-android", "--prefix", "none", "--format", "{p}");
    for (const line of tree.split("\n").filter(Boolean)) {
      const p = known.get(line.split(" ").slice(0, 2).join(" "));
      if (!p) throw new Error(`Unknown library: ${line}`);
      if (p.source) found.set(`${p.name} ${p.version}`, p);
    }
  }
  return [...found].sort(([a], [b]) => a.localeCompare(b)).map(([name, p]) => {
    check(name, p.license);
    const all = files(dirname(p.manifest_path));
    // Where we may choose, MIT is the shortest, and the same as ours.
    const choice = !p.license.includes("AND") && all.find((f) => /^licen[cs]e-mit/i.test(basename(f)));
    const texts = (choice ? [choice] : all).map((f) => read(f));
    if (!texts.length && !/\bMIT\b/.test(p.license)) throw new Error(`${name} brings no licence text`);
    return { name, texts: texts.length ? texts : [mit(p.authors.map((a) => a.replace(/ <.*/, "")).join(", ") || `the ${p.name} authors`)] };
  });
}

function check(name, licence) {
  const bad = (licence ?? "none").split(/\s+(?:AND|OR)\s+|\/|[()]/).map((l) => l.trim()).filter((l) => l && !FITTING.includes(l));
  if (bad.length) throw new Error(`${name} is under ${licence}. Does ${bad.join(", ")} fit our MIT licence? See docs/third-party.md`);
}

function pageLibraries() {
  const modules = join(root, "receiver/web/node_modules");
  return Object.keys(JSON.parse(read(root, "receiver/web/package.json")).dependencies).map((name) => {
    const { version, license } = JSON.parse(read(modules, name, "package.json"));
    check(name, license);
    return { name: `${name} ${version}`, texts: [read(modules, name, "LICENSE")] };
  });
}

function write(app, libraries) {
  const byText = new Map();
  for (const { name, texts } of libraries) for (const text of new Set(texts)) byText.set(text, [...(byText.get(text) ?? []), name]);
  const line = "=".repeat(24);
  const parts = [...byText].map(([text, names]) => `${line}\n\n${names.join(", ")}\n\n${text}`);
  const folder = join(root, "android", app, "src/main/assets");
  mkdirSync(folder, { recursive: true });
  writeFileSync(join(folder, "licences.txt"), [`Deskwizer\n\n${ours}`, ...parts].join("\n\n") + "\n");
  console.log(`android/${app}: licences of ${libraries.length} libraries`);
}

const rust = rustLibraries();
const apache = read(root, "scripts/apache-2.0.txt");
// Gradle's libraries bring no texts along. All of them are under Apache-2.0; see docs/third-party.md.
const kotlin = { name: "Kotlin standard library (Copyright JetBrains s.r.o. and Kotlin Programming Language contributors)", texts: [apache] };
write("tv", [kotlin]);
write("app", [
  { name: "Jetpack Compose and AndroidX (Copyright The Android Open Source Project)", texts: [apache] },
  { name: "Material Icons (Copyright Google LLC)", texts: [apache] },
  kotlin,
  { name: "Kotlin coroutines and serialization (Copyright JetBrains s.r.o. and contributors)", texts: [apache] },
  { name: "ZXing (Copyright ZXing authors)", texts: [apache] },
  { name: "Guava ListenableFuture (Copyright The Guava Authors)", texts: [apache] },
  { name: "JSpecify (Copyright The JSpecify Authors)", texts: [apache] },
  ...pageLibraries(),
  { name: "Rust standard library", texts: [mit("The Rust Project contributors")] },
  ...rust,
]);
