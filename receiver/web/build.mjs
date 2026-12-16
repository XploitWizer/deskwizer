// Produces one self-contained page that the Rust engine embeds.
import { buildSync } from "esbuild";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";

const { outputFiles } = buildSync({
  entryPoints: ["src/main.ts"], bundle: true, minify: true, 
  // Browsers of TVs are never updated. This is the oldest that can show the desktop at all.
  target: ["chrome69", "safari14.1", "firefox78"], write: false,
});
const html = readFileSync("src/index.html", "utf8")
  .replace("/*SCRIPT*/", () => outputFiles[0].text.replaceAll("</script", "<\\/script"));
mkdirSync("dist", { recursive: true });
writeFileSync("dist/index.html", html);
