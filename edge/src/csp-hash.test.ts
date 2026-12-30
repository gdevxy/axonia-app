import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { fileURLToPath, URL } from "node:url";

import { describe, expect, it } from "vitest";
import { THEME_SCRIPT_HASH } from "./theme-script";

// The policy admits exactly one inline script by digest. If the theme bootstrap is edited without
// updating the digest, the browser silently refuses to run it and every dark-mode visitor sees a
// flash of light - a regression no other test in either app would notice, because the script
// lives in an HTML template rather than in a module.
describe.each(["index.html", "app.html"])("theme script hash in %s", (document) => {
  const html = readFileSync(
    fileURLToPath(new URL(`../../frontend/${document}`, import.meta.url)),
    "utf8",
  );

  const inlineScripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1] ?? "");

  it("finds exactly one bare inline script", () => {
    expect(inlineScripts).toHaveLength(1);
  });

  it("matches the digest the policy admits", () => {
    const digest = createHash("sha256").update(inlineScripts[0] ?? "", "utf8").digest("base64");
    expect(THEME_SCRIPT_HASH).toBe(`sha256-${digest}`);
  });
});
