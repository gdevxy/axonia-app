// The Cloud's sign-in test on its dev server: the customer console's /auth/sso-test routes, answered
// by src/sso-test.ts as src/index.ts answers them, recording the verdict on the dev server's backend.

import type { AuthEnv } from "./src/auth.ts";
import { handleSsoTest, isSsoTestPath, type SsoTestEnv } from "./src/sso-test.ts";

/** What the sign-in test needs beyond the sign-in's own settings. */
export type DevSsoTestEnv = Pick<SsoTestEnv, "BACKEND_ORIGIN" | "EDGE_SHARED_SECRET">;

/** The route shape frontend/dev-auth-middleware.ts takes, spelled here so edge imports nothing of the frontend. */
export interface DevSsoTestRoute {
  matches(pathname: string): boolean;
  answer(request: Request, env: AuthEnv, url: URL): Promise<Response>;
}

export function devSsoTestRoute(ssoTest: DevSsoTestEnv): DevSsoTestRoute {
  return {
    matches: isSsoTestPath,
    answer: (request, env, url) => handleSsoTest(request, { ...env, ...ssoTest }, url),
  };
}
