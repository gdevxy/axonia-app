import { spawn } from "node:child_process";
import { setTimeout as delay } from "node:timers/promises";

import { chromium } from "@playwright/test";

import { renderOgCardHtml } from "../dist-ssr/prerender.js";

// Run by hand after `pnpm run build`, when the card's copy or look changes:
//   pnpm exec playwright install chromium   (once per machine)
//   pnpm run og:card
// Deliberately not part of `pnpm run build`: a browser in the build is a browser in the deploy,
// and this output changes about once a year.

const ORIGIN = "http://localhost:4173";

const waitForPreview = async () => {
  for (let attempt = 0; attempt < 60; attempt += 1) {
    try {
      const response = await fetch(ORIGIN);
      if (response.ok) return;
    } catch {
      // preview is not listening yet
    }
    await delay(500);
  }
  throw new Error(`vite preview never came up on ${ORIGIN}`);
};

const preview = spawn(
  "pnpm",
  ["exec", "vite", "preview", "--port", "4173", "--strictPort"],
  { stdio: "ignore" },
);

try {
  await waitForPreview();

  const browser = await chromium.launch({ args: ["--use-angle=metal"] });
  const page = await browser.newPage({
    viewport: { width: 1200, height: 630 },
    deviceScaleFactor: 1,
  });

  // A visitor without a session gets the front door, whose canvas draws the ring.
  await page.route("**/auth/refresh", (route) =>
    route.fulfill({ status: 401, body: "" }),
  );
  await page.addInitScript(() => localStorage.setItem("axonia-theme", "dark"));
  await page.goto(ORIGIN);
  await page.locator("h1").waitFor();

  // Only the canvas keeps being painted; the card's words go over it. These callbacks run in the
  // browser page, not in this Node script, so `document` is a real global there.
  await page.addStyleTag({
    content:
      "body>:not(#card){visibility:hidden}body canvas{visibility:visible!important}#card{position:fixed;inset:0;z-index:1}",
  });
  await page.evaluate((html) => {
    const card = document.createElement("div");
    card.id = "card";
    card.innerHTML = html;
    document.body.append(card);
  }, renderOgCardHtml());
  await page.evaluate(() => document.fonts.ready);
  await delay(5000);

  await page.screenshot({ path: "public/og-card.png" });
  await browser.close();
  console.log("og-card: wrote public/og-card.png");
} finally {
  preview.kill();
}
