/// <reference types="node" />
import { join, resolve, sep } from "node:path";

import type { Project } from "@playwright/test";
import { describe, expect, it } from "vitest";

import { sourceFiles } from "@/test/source-files";

import { selfHostedProject } from "../../playwright.selfhosted.config";

const FRONTEND = join(import.meta.dirname, "../..");
// The Cloud's own specs, and the stack's, which need a running installation.
const NOT_OPEN = /[\\/]e2e[\\/](cloud|stack)[\\/]/;

function patternsOf(filter: Project["testIgnore"]): RegExp[] {
  return [filter ?? []].flat().map((pattern) => {
    if (typeof pattern === "string") {
      throw new Error(
        `Only a RegExp is evaluated here, not the glob ${pattern}`,
      );
    }
    return pattern;
  });
}

/** Whether `project` runs the spec at `path`, read as Playwright reads testDir, testMatch and
 *  testIgnore: every pattern against the absolute path. */
function runs(project: Project, path: string): boolean {
  const testDir = resolve(FRONTEND, project.testDir ?? ".");
  const matches = patternsOf(project.testMatch);
  return (
    path.startsWith(testDir + sep) &&
    (matches.length === 0 || matches.some((pattern) => pattern.test(path))) &&
    !patternsOf(project.testIgnore).some((pattern) => pattern.test(path))
  );
}

describe("the open edition's browser specs", () => {
  it("are every spec outside the Cloud's own and the stack's", () => {
    // given
    const open = sourceFiles(join(FRONTEND, "e2e"), (name) =>
      name.endsWith(".spec.ts"),
    ).filter((path) => !NOT_OPEN.test(path));

    // when
    const actual = open.filter((path) => !runs(selfHostedProject, path));

    // then
    expect(open.length).toBeGreaterThan(0);
    expect(actual).toEqual([]);
  });
});
