/// <reference types="node" />
import { loadConfigFromFile, type Plugin } from "vite";
import { describe, expect, it } from "vitest";

// Loaded through Vite, as src/test/dev-server.test.ts says why, with the same timeout for the same reason.
describe("the Cloud's dev server", () => {
  it(
    "stands in for the Worker's sign-in, sign-in test and telemetry beacon, on a port it may move off",
    { timeout: 30_000 },
    async () => {
      // when
      const actual = await loadConfigFromFile(
        { command: "serve", mode: "development" },
        "vite.config.ts",
        undefined,
        "silent",
      );

      // then
      const names = (actual?.config.plugins ?? [])
        .flat()
        .map((plugin) => (plugin as Plugin | null)?.name);
      expect(names).toEqual(
        expect.arrayContaining(["axonia-dev-auth", "axonia-dev-telemetry"]),
      );
      expect(actual?.config.server?.strictPort).toBe(false);
    },
  );

  it(
    "refuses the Self-hosted edition's mode, which has a config of its own",
    { timeout: 30_000 },
    async () => {
      // when
      const loading = loadConfigFromFile(
        { command: "build", mode: "selfhosted" },
        "vite.config.ts",
        undefined,
        "silent",
      );

      // then
      await expect(loading).rejects.toThrow(
        "The Self-hosted edition builds from vite.selfhosted.config.ts: use the `:selfhosted` scripts.",
      );
    },
  );
});
