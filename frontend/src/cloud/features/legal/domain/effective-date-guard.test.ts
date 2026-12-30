/// <reference types="node" />
import { execFileSync } from "node:child_process";
import { existsSync, readdirSync } from "node:fs";
import { join } from "node:path";

import { describe, expect, it } from "vitest";

import { effectiveDateOf } from "./effective-dates";

// Not new URL(..., import.meta.url): under this repo's jsdom vitest setup, import.meta.url is a
// dev-server URL, so any relative resolution against it lands on http://localhost:3000/... rather
// than the real file. import.meta.dirname is the actual filesystem directory. See
// src/cloud/public-assets.test.ts for the same convention.
const CONTENT_DIR = join(import.meta.dirname, "../content");

// A fixed absolute path rather than the bare command name: resolving "git" through PATH would let
// whatever comes first on it decide what actually runs (sonarjs/no-os-command-from-path). Covers
// every environment this suite runs in: macOS development and the ubuntu-latest CI runner both
// install git at /usr/bin/git; Homebrew's own prefixes are the fallback for a machine that does
// not.
const GIT_BINARY = [
  "/usr/bin/git",
  "/usr/local/bin/git",
  "/opt/homebrew/bin/git",
].find((candidate) => existsSync(candidate));

/**
 * True when a document last touched at `commitDateIso` is newer than `effectiveDate`. The commit
 * timestamp carries the committer's own offset, so it is normalised to its UTC calendar date
 * before the lexical comparison against the plain `YYYY-MM-DD` effective date - a commit at
 * 23:00 in a positive offset must not read as the next UTC day by accident.
 *
 * Exercised directly below with fabricated dates, so this guard's own comparison is provably able
 * to fail - not only demonstrated through a real git history this suite does not control.
 */
const isNewerThanEffectiveDate = (
  commitDateIso: string,
  effectiveDate: string,
): boolean =>
  new Date(commitDateIso).toISOString().slice(0, 10) > effectiveDate;

const requireGitBinary = (): string => {
  if (GIT_BINARY === undefined) {
    throw new Error("No git binary found at any known absolute path");
  }
  return GIT_BINARY;
};

const git = (args: readonly string[]): string =>
  execFileSync(requireGitBinary(), args, {
    cwd: CONTENT_DIR,
    encoding: "utf8",
  });

/**
 * True in a shallow clone (for example `actions/checkout` without `fetch-depth: 0`), where the
 * single grafted commit at HEAD has no parents. In that state `git log -- <path>` lists only
 * HEAD for every path regardless of that path's real history, so the effective-date comparison
 * would silently compare a value that means nothing rather than each file's actual last change.
 * Callers must check this before trusting {@link lastReaderFacingChangeDate}'s result.
 */
const isShallowClone = (): boolean =>
  git(["rev-parse", "--is-shallow-repository"]).trim() === "true";

// Exactly the lines a date move produces: the import of the per-document dates, and the Effective
// line reading either the old shared date or a document's own. Moving where a document's date is
// read from changes its source, not what it says, so such a commit must not count as a revision
// made after the date. Anything else, another import or prose inside the braces, is content.
const DATE_PLUMBING = [
  /^import \{ effectiveDateOf \} from "\.\.\/domain\/effective-dates";$/,
  /^<p>Effective \{(CONTROLLER\.effectiveDate|effectiveDateOf\("[\w-]+"\))\}\.<\/p>$/,
];

const MOVED_UNCHANGED = /^similarity index 100%$/m;

/**
 * True when a commit's diff of one document, as `git log --patch --unified=0` prints it, adds or
 * removes any line other than date plumbing. Only lines after the first hunk header count, so the
 * file header's own `---` and `+++` lines are never mistaken for content. A diff with no hunk at
 * all (binary, or a mode change) is counted, so a diff this guard cannot read never passes
 * silently; the one exception is a move that keeps every byte, which git reports as
 * `similarity index 100%`.
 *
 * Exercised directly below with fabricated diffs, for the same reason as
 * {@link isNewerThanEffectiveDate}.
 */
const changesWhatAReaderSees = (diff: string): boolean => {
  const lines = diff.split("\n");
  const firstHunk = lines.findIndex((line) => line.startsWith("@@"));
  if (firstHunk === -1) {
    return !MOVED_UNCHANGED.test(diff);
  }
  return lines
    .slice(firstHunk)
    .filter((line) => line.startsWith("+") || line.startsWith("-"))
    .some(
      (line) => !DATE_PLUMBING.some((pattern) => pattern.test(line.slice(1))),
    );
};

/**
 * Every commit that touched this file, newest first and followed across moves, as its author date
 * and its diff. One `git log` for the whole history rather than one `git show` per commit. The
 * repository's first commit has no parent and is left out: it adds every document at once,
 * whenever each was last revised.
 */
const historyOf = (
  fileName: string,
): ReadonlyArray<readonly [string, string]> =>
  git([
    "log",
    "--follow",
    "--min-parents=1",
    "--patch",
    "--unified=0",
    "--no-color",
    "--no-ext-diff",
    "--diff-merges=first-parent",
    "--format=%x1e%aI",
    "--",
    fileName,
  ])
    .split("\u001e")
    .filter((entry) => entry.length > 0)
    .map((entry) => {
      const [authorDate = "", ...diff] = entry.split("\n");
      return [authorDate, diff.join("\n")] as const;
    });

/**
 * The author date of the most recent commit that changed what a reader sees in this file, or null
 * when git has no such history for it (not yet committed, or unchanged since the first commit). Reads real git history via a child
 * process rather than the filesystem mtime, which a plain checkout can rewrite without the content
 * changing. The author date, not the committer date: this repo's integration convention is
 * rebase, and a squash-merge lands the same way, and both rewrite the committer date on content
 * nobody touched, whereas the author date survives both. A shallow clone rewrites what this
 * function itself reads, not just the filesystem mtime - see {@link isShallowClone}, which is
 * checked first rather than trusting a date read from a grafted history.
 */
const lastReaderFacingChangeDate = (fileName: string): string | null => {
  if (isShallowClone()) {
    throw new Error(
      "This checkout is a shallow clone (a single grafted commit with no parents), so `git log` " +
        "reports HEAD's own date for every path instead of each file's real history - the " +
        "effective-date guard cannot tell whether the legal content actually changed. Fix: fetch " +
        "full history, e.g. `fetch-depth: 0` on the checkout step in .github/workflows/ci.yml, " +
        "or `git fetch --unshallow` locally.",
    );
  }
  for (const [authorDate, diff] of historyOf(fileName)) {
    if (changesWhatAReaderSees(diff)) {
      return authorDate;
    }
  }
  return null;
};

describe("the legal content's git history against each document's own effective date", () => {
  const mdxFiles = readdirSync(CONTENT_DIR).filter((name) =>
    name.endsWith(".mdx"),
  );

  // Guards the guard: an empty listing would make every it.each below vacuously pass.
  it("finds at least one legal document to check", () => {
    expect(mdxFiles.length).toBeGreaterThan(0);
  });

  it.each(mdxFiles)(
    "%s carries no committed change after the effective date printed on it",
    (name) => {
      const commitDate = lastReaderFacingChangeDate(name);
      // Not committed yet, or unchanged since the repository's first commit: there is no
      // revision whose date could be compared.
      if (commitDate === null) {
        return;
      }
      expect(
        isNewerThanEffectiveDate(
          commitDate,
          effectiveDateOf(name.replace(/\.mdx$/, "")),
        ),
      ).toBe(false);
    },
  );

  it("treats a commit dated after the effective date as newer", () => {
    expect(isNewerThanEffectiveDate("2026-08-15T00:00:00Z", "2026-08-14")).toBe(
      true,
    );
  });

  it("treats a commit dated on the effective date, in a positive offset, as not newer", () => {
    expect(
      isNewerThanEffectiveDate("2026-08-14T23:30:00+02:00", "2026-08-14"),
    ).toBe(false);
  });

  it("treats a commit dated before the effective date as not newer", () => {
    expect(isNewerThanEffectiveDate("2026-08-13T09:00:00Z", "2026-08-14")).toBe(
      false,
    );
  });

  it("counts a changed sentence as a change a reader sees", () => {
    // given
    const diff = [
      "--- a/terms.mdx",
      "+++ b/terms.mdx",
      "@@ -9 +9 @@",
      "-They are written to be read once.",
      "+They are written to be read twice.",
    ].join("\n");

    // when
    const actual = changesWhatAReaderSees(diff);

    // then
    expect(actual).toBe(true);
  });

  it.each([
    [
      "moving where the printed date is read from",
      [
        "--- a/terms.mdx",
        "+++ b/terms.mdx",
        "@@ -1,0 +2 @@",
        '+import { effectiveDateOf } from "../domain/effective-dates";',
        "@@ -5 +6 @@",
        "-<p>Effective {CONTROLLER.effectiveDate}.</p>",
        '+<p>Effective {effectiveDateOf("terms")}.</p>',
      ],
    ],
    [
      "moving the document to another directory with every byte kept",
      [
        "diff --git a/features/legal/content/terms.mdx b/cloud/features/legal/content/terms.mdx",
        "similarity index 100%",
        "rename from features/legal/content/terms.mdx",
        "rename to cloud/features/legal/content/terms.mdx",
      ],
    ],
  ])("does not count %s", (_, lines) => {
    // when
    const actual = changesWhatAReaderSees(lines.join("\n"));

    // then
    expect(actual).toBe(false);
  });

  it("counts a sentence changed beside the date plumbing", () => {
    // given
    const diff = [
      "@@ -5 +5 @@",
      '-<p>Effective {effectiveDateOf("terms")}.</p>',
      '+<p>Effective {effectiveDateOf("terms")}.</p>',
      "@@ -9 +9,0 @@",
      "-They are written to be read once.",
    ].join("\n");

    // when
    const actual = changesWhatAReaderSees(diff);

    // then
    expect(actual).toBe(true);
  });

  it.each([
    [
      "prose inside the braces of the Effective line",
      ["@@ -5 +5 @@", '+<p>Effective {"2026-08-17, revised later"}.</p>'],
    ],
    [
      "a swap of another domain import",
      [
        "@@ -1 +1 @@",
        '-import { CONTROLLER } from "../domain/controller";',
        '+import { OPERATOR } from "../domain/operator";',
      ],
    ],
    [
      "a diff with no hunk to read",
      [
        "diff --git a/terms.mdx b/terms.mdx",
        "old mode 100644",
        "new mode 100755",
      ],
    ],
  ])("counts %s as a change a reader sees", (_, lines) => {
    // given
    const diff = lines.join("\n");

    // when
    const actual = changesWhatAReaderSees(diff);

    // then
    expect(actual).toBe(true);
  });
});
