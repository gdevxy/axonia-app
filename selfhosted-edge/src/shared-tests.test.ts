import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";

import { describe, expect, it } from "vitest";

const ROOT = join(import.meta.dirname, "../..");

const matches = (file: string, pattern: RegExp): string[] =>
  [...readFileSync(join(import.meta.dirname, file), "utf8").matchAll(pattern)].map(
    ([, match]) => match!,
  );

describe("the shared edge modules' tests", () => {
  it("run here, every one that exists", () => {
    // given
    const imported = matches(
      "shared-modules.test.ts",
      /^import "\.\.\/\.\.\/(edge\/src\/[^"]+)";$/gm,
    );
    const tests = matches("shared.ts", /from "\.\.\/\.\.\/(edge\/src\/[^"]+)\.ts";$/gm)
      .map((module) => `${module}.test.ts`)
      .filter((path) => existsSync(join(ROOT, path)));

    // when
    const actual = tests.filter((path) => !imported.includes(path));

    // then
    expect(tests).toContain("edge/src/auth.test.ts");
    expect(actual).toEqual([]);
  });
});
