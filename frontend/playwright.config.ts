import { defineConfig, devices } from "@playwright/test";

import {
  selfHostedProject,
  selfHostedServer,
} from "./playwright.selfhosted.config";

// Matched against the absolute path, so anchored on e2e/ rather than a bare directory name.
const OTHER_PROJECTS =
  /[\\/]e2e[\\/](selfhosted|stack|cloud[\\/]selfhosted)[\\/]/;

export default defineConfig({
  testDir: "./e2e",
  fullyParallel: true,
  reporter: "list",
  use: {
    baseURL: "http://localhost:4173",
    // Kept on failure rather than on a retry: there are no retries here on purpose, because a
    // retry turns a flaky test into a green one and hides it. Without them "on-first-retry"
    // would never produce a trace at all.
    trace: "retain-on-failure",
    // The app is light-first: with no stored theme it honors
    // prefers-color-scheme. Emulate a light preference so the smoke test
    // exercises the light-first default (no theme-dark class until toggled).
    colorScheme: "light",
  },
  projects: [
    {
      name: "chromium",
      testIgnore: OTHER_PROJECTS,
      use: { ...devices["Desktop Chrome"] },
      // What only the Cloud's shell asks: the batch every avatar asks for its ring at, where nobody
      // wears one, and what the company allows, one with a company login and no invite links.
      metadata: {
        shellAnswers: {
          "/axonia/rings": [],
          "/axonia/companies/current": {
            openedByPerson: false,
            inviteLinks: false,
            companyLogin: true,
            loginConnected: true,
          },
          "/axonia/companies/current/notice": { notice: null },
        },
      },
    },
    {
      // The Cloud's own checks of the open build: what it must not serve, call or offer.
      name: "selfhosted-boundary",
      testDir: "./e2e/cloud/selfhosted",
      use: selfHostedProject.use,
    },
  ],
  // Both editions' builds, the open one for selfhosted-boundary. The open edition's specs run
  // through its own config (playwright.selfhosted.config.ts), against the pruned tree in CI.
  webServer: [
    {
      command: "pnpm build && pnpm preview --port 4173",
      url: "http://localhost:4173",
      reuseExistingServer: !process.env.CI,
      // This budget covers `pnpm build` as well as the server coming up, and the build is the
      // slow half: a 2-vCPU CI runner takes several times longer over it than a developer
      // machine does.
      timeout: 240_000,
    },
    selfHostedServer,
  ],
});
