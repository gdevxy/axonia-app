import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname } from "node:path";
import { fileURLToPath } from "node:url";

import { PUBLIC_PAGES, renderPublicHtml } from "../dist-ssr/prerender.js";

const ROOT = '<div id="root"></div>';

// The literal placeholder CONTROLLER.address ships with until a human supplies the real legal
// address (frontend/src/cloud/features/legal/domain/controller.ts). It must never reach a crawler, an
// unfurler, or a reader with JavaScript disabled - see the refusal check at the bottom of the
// loop below.
const PLACEHOLDER = "FILL IN BEFORE PUBLISHING";

const fail = (message) => {
  console.error(`prerender: ${message}`);
  process.exit(1);
};

const path = (relative) =>
  fileURLToPath(new URL(`../${relative}`, import.meta.url));

for (const page of PUBLIC_PAGES) {
  const target = {
    out: page.out,
    from: page.from,
    render: () => renderPublicHtml(page.path),
    mustContain: page.mustContain,
    title: page.head?.title,
    description: page.head?.description,
    canonical: page.head?.canonical,
  };
  const shell = readFileSync(path(target.from), "utf8");

  if (!shell.includes(ROOT)) {
    fail(
      `${target.from} does not contain ${ROOT}, so there is nowhere to inject the page.`,
    );
  }

  const markup = target.render();

  if (!markup.includes(target.mustContain)) {
    fail(
      `the rendered page for ${target.out} does not contain "${target.mustContain}". ` +
        "Refusing to ship a document no crawler can read.",
    );
  }

  // No target above is expected to contain the placeholder any more: the one page that does, the
  // imprint, is withheld from the public surface rather than merely left unprerendered. So this
  // is now a hard failure rather than a skip - if a page that IS advertised renders a placeholder
  // address, shipping the build is the wrong outcome, and nothing else in either app would catch
  // it. This guard must survive any future edit here; it is the only thing standing between a
  // placeholder and a crawler.
  if (markup.includes(PLACEHOLDER)) {
    fail(
      `the rendered page for ${target.out} contains the literal placeholder "${PLACEHOLDER}". ` +
        "CONTROLLER.address in src/cloud/features/legal/domain/controller.ts needs a real legal " +
        "address before this page can be published. Fill it in, then rebuild - or take the page " +
        "back off the public surface (see src/cloud/features/legal/domain/legal-pages.ts).",
    );
  }

  let html = shell.replace(ROOT, `<div id="root">${markup}</div>`);

  if (target.title) {
    // app.html is noindex by design, being the shell every unmatched route falls back to. A legal
    // page is the opposite: it exists to be found. Removing the tag here rather than authoring a
    // third HTML entry keeps one template and one place the asset links are injected.
    html = html
      .replace('    <meta name="robots" content="noindex" />\n', "")
      .replace("<title>axonia</title>", `<title>${target.title}</title>`)
      .replace(
        "</head>",
        `    <meta name="description" content="${target.description}" />\n` +
          `    <link rel="canonical" href="${target.canonical}" />\n  </head>`,
      );

    // Each of these is a plain String.replace() above, which is a silent no-op if its pattern
    // does not match - app.html drifting in indentation, attribute order, or self-closing style
    // would make the build print success and ship a page that is still noindex with the title
    // "axonia", and nothing else in either app would notice: Task 15's agreement test only greps
    // this script's source, not what it produces. So the post-conditions the rewrite is supposed
    // to establish are asserted explicitly, the same way mustContain asserts the render worked.
    if (
      html.includes("noindex") ||
      !html.includes(`<title>${target.title}</title>`) ||
      !html.includes(target.canonical) ||
      !html.includes(target.description)
    ) {
      fail(
        `the shell rewrite for ${target.out} did not produce the expected head (noindex, title, ` +
          `canonical, or description missing). app.html's template probably changed - check it, ` +
          "not the legal page itself.",
      );
    }
  }

  mkdirSync(dirname(path(target.out)), { recursive: true });
  writeFileSync(path(target.out), html);
  console.log(
    `prerender: wrote ${markup.length} bytes of markup into ${target.out}`,
  );
}
