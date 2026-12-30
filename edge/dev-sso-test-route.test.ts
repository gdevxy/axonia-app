import { describe, expect, it, vi } from "vitest";

import { devSsoTestRoute } from "./dev-sso-test-route.ts";
import type { AuthEnv } from "./src/auth.ts";
import { handleSsoTest } from "./src/sso-test.ts";

vi.mock("./src/sso-test.ts", async (importOriginal) => ({
  ...(await importOriginal<typeof import("./src/sso-test.ts")>()),
  handleSsoTest: vi.fn(),
}));

const ENV: AuthEnv = {
  OIDC_ISSUER: "http://localhost:8081/realms/axonia-dev",
  OIDC_CLIENT_ID: "axonia-frontend",
  OIDC_CLIENT_SECRET: "local-dev-client-secret",
  SESSION_COOKIE_KEY: "A".repeat(43),
  SESSION_MAX_AGE_SECONDS: "5184000",
  COOKIE_NAME_PREFIX: "axonia",
  OIDC_SCOPES: "openid profile email",
  OIDC_SESSION_END: "refresh-token-post",
};

const SSO_TEST = {
  BACKEND_ORIGIN: "http://localhost:8080",
  EDGE_SHARED_SECRET: "local-dev-edge-secret",
};

describe("the Cloud dev server's sign-in test", () => {
  it("claims the sign-in test's two routes and nothing else under /auth", () => {
    const route = devSsoTestRoute(SSO_TEST);

    expect(route.matches("/auth/sso-test")).toBe(true);
    expect(route.matches("/auth/sso-test/callback")).toBe(true);
    expect(route.matches("/auth/login")).toBe(false);
  });

  it("answers with the sign-in test, recording its verdict on the dev server's backend under the local gate secret", async () => {
    const answer = new Response(null, { status: 302 });
    vi.mocked(handleSsoTest).mockResolvedValue(answer);
    const request = new Request("http://localhost:3000/auth/sso-test?alias=a");
    const url = new URL(request.url);

    const actual = await devSsoTestRoute(SSO_TEST).answer(request, ENV, url);

    expect(actual).toBe(answer);
    expect(handleSsoTest).toHaveBeenCalledWith(request, { ...ENV, ...SSO_TEST }, url);
  });
});
