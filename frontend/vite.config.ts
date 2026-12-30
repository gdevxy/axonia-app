import { fileURLToPath, URL } from "node:url";

import { defineConfig, loadEnv } from "vite";

import { devSsoTestRoute } from "../edge/dev-sso-test-route.ts";
import { devTelemetry } from "../edge/dev-telemetry-plugin.ts";
import { devAuth, devBackendOrigin } from "./dev-auth.ts";
import { SELF_HOSTED_MODE } from "./selfhosted-build.ts";
import { editionConfig } from "./vite.shared.ts";

// The Cloud edition. Its dev server stands in for edge/src/index.ts: the sign-in, the customer
// console's sign-in test (which records its verdict on the backend the proxy reaches, under the
// gate secret the proxy stamps), and the telemetry beacon answered as the Worker answers it with no
// collector configured. A tunnel's host goes in .env.development's DEV_ALLOWED_HOSTS.
export default defineConfig(({ isSsrBuild, mode }) => {
  if (mode === SELF_HOSTED_MODE) {
    throw new Error(
      "The Self-hosted edition builds from vite.selfhosted.config.ts: use the `:selfhosted` scripts.",
    );
  }
  const env = loadEnv(mode, process.cwd(), "");
  return editionConfig(env, {
    devPlugins: [
      devAuth(env, [
        devSsoTestRoute({
          BACKEND_ORIGIN: devBackendOrigin(env),
          EDGE_SHARED_SECRET: "local-dev-edge-secret",
        }),
      ]),
      devTelemetry(),
    ],
    buildPlugins: [],
    // The SSR build renders the landing page in Node; the client build emits two documents, the
    // prerendered front door and the shell every other route falls back to.
    build: isSsrBuild
      ? { ssr: "src/cloud/prerender.tsx", outDir: "dist-ssr" }
      : {
          rollupOptions: {
            input: {
              index: fileURLToPath(new URL("./index.html", import.meta.url)),
              app: fileURLToPath(new URL("./app.html", import.meta.url)),
            },
          },
        },
    strictPort: false,
    excludedSources: [],
    uncoveredEntries: [
      "src/cloud/main.tsx",
      "src/selfhosted/main.tsx",
      "src/cloud/prerender.tsx",
    ],
  });
});
