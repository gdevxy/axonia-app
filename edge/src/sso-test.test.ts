import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from "vitest";
import type * as SsoTestModule from "./sso-test";
import { type SsoTestEnv, ssoTestCookieName } from "./sso-test";
import {
  cookieNamed,
  type Fetch,
  type IdentityProviderStub,
  keycloakLike,
  setCookies,
  stubIdentityProvider,
  tokenResponse,
  valueOf,
} from "./oidc-test-support";
import {
  oauthCookieName,
  sealingKey,
  sessionCookieName,
  unseal,
} from "./sealed-cookie";

const KEY = "A".repeat(43);

const env: SsoTestEnv = {
  OIDC_ISSUER: "https://login.axonia.dev/realms/axonia",
  OIDC_CLIENT_ID: "axonia-frontend",
  OIDC_CLIENT_SECRET: "a-client-secret",
  SESSION_COOKIE_KEY: KEY,
  SESSION_MAX_AGE_SECONDS: "5184000",
  COOKIE_NAME_PREFIX: "axonia",
  OIDC_SCOPES: "openid profile email",
  OIDC_SESSION_END: "refresh-token-post",
  BACKEND_ORIGIN: "https://backend.internal",
  EDGE_SHARED_SECRET: "an-edge-secret",
};

const SESSION_COOKIE = sessionCookieName(env.COOKIE_NAME_PREFIX);
const OAUTH_COOKIE = oauthCookieName(env.COOKIE_NAME_PREFIX);
const SSO_TEST_COOKIE = ssoTestCookieName(env.COOKIE_NAME_PREFIX);

const ACCESS_TOKEN = "a-short-lived-access-token";

let handleSsoTest: typeof SsoTestModule.handleSsoTest;
let isSsoTestPath: typeof SsoTestModule.isSsoTestPath;

const call = (url: string, init?: RequestInit, customEnv: SsoTestEnv = env): Promise<Response> => {
  const request = new Request(url, init);
  return handleSsoTest(request, customEnv, new URL(url));
};

/** Every call other than discovery: the token exchange and the verdict. */
let fetchSpy: Mock<Fetch>;
let identityProvider: IdentityProviderStub;

beforeEach(async () => {
  fetchSpy = vi.fn<Fetch>(async () =>
    tokenResponse({
      access_token: ACCESS_TOKEN,
      refresh_token: "a-refresh-token",
      id_token: "an-id-token",
      expires_in: 300,
    }),
  );
  identityProvider = stubIdentityProvider(fetchSpy);
  identityProvider.serve(env.OIDC_ISSUER, keycloakLike(env.OIDC_ISSUER));
  // A fresh module is a fresh isolate, for the reason auth.test.ts gives.
  vi.resetModules();
  ({ handleSsoTest, isSsoTestPath } = await import("./sso-test"));
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("the sign-in test's routes", () => {
  it("claims its two routes and nothing else under /auth", () => {
    expect(isSsoTestPath("/auth/sso-test")).toBe(true);
    expect(isSsoTestPath("/auth/sso-test/callback")).toBe(true);
    expect(isSsoTestPath("/auth/login")).toBe(false);
    expect(isSsoTestPath("/auth/sso-testing")).toBe(false);
    expect(isSsoTestPath("/auth/sso-test/callback/extra")).toBe(false);
  });

  // The sign-in module answers both routes 404: they are this Worker's alone, served beside it.
  it("is no route of the sign-in module", async () => {
    const { handleAuth } = await import("./auth");

    for (const path of [`/auth/sso-test?${TEST_LINK}`, "/auth/sso-test/callback"]) {
      const url = new URL(`https://axonia.dev${path}`);
      expect((await handleAuth(new Request(url), env, url)).status).toBe(404);
    }
  });

  it("answers 502 rather than starting a walk on a deployment that cannot seal its handoff", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, {
      ...env,
      SESSION_COOKIE_KEY: "",
    });

    expect(response.status).toBe(502);
    expect(setCookies(response)).toHaveLength(0);
  });
});

/** The query a real test link carries: the connection's broker alias, its ticket, and its id. */
const TEST_LINK = "alias=acme&ticket=axt_a&connectionId=7";

/** Drives a real /auth/sso-test and hands back what the browser would send to its callback. */
async function startedSsoTest(query = TEST_LINK): Promise<{ cookie: string; state: string }> {
  const response = await call(`https://axonia.dev/auth/sso-test?${query}`);
  const handoff = cookieNamed(response, SSO_TEST_COOKIE) ?? "";
  const state = new URL(response.headers.get("Location") ?? "").searchParams.get("state") ?? "";
  return { cookie: `${SSO_TEST_COOKIE}=${valueOf(handoff)}`, state };
}

const ssoTestCallback = (cookie: string, query: string): Promise<Response> =>
  call(`https://axonia.dev/auth/sso-test/callback?${query}`, { headers: { Cookie: cookie } });

/** A completed walk, from the link through the callback, with whatever Keycloak was stubbed to say. */
async function walkedSsoTest(query = "code=the-code"): Promise<Response> {
  const { cookie, state } = await startedSsoTest();
  return ssoTestCallback(cookie, `${query}&state=${state}`);
}

interface VerdictCall {
  target: URL;
  init: RequestInit;
}

/** The one call to the origin, picked out of a spy that also saw the token exchange. */
const verdictCall = (): VerdictCall | undefined => {
  for (const [target, init] of fetchSpy.mock.calls) {
    const url = new URL(String(target));
    if (url.pathname.endsWith("/test-result")) {
      return { target: url, init: init as RequestInit };
    }
  }
  return undefined;
};

const recordedVerdict = (): unknown => {
  const posted = verdictCall();
  return posted === undefined ? null : JSON.parse(String(posted.init.body));
};

describe("GET /auth/sso-test", () => {
  it("hints the connection's broker and forces a fresh authentication", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    expect(response.status).toBe(302);
    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.origin + authorize.pathname).toBe(
      "https://login.axonia.dev/realms/axonia/protocol/openid-connect/auth",
    );
    expect(authorize.searchParams.get("kc_idp_hint")).toBe("acme");
    expect(authorize.searchParams.get("redirect_uri")).toBe(
      "https://axonia.dev/auth/sso-test/callback",
    );
  });

  // Measured 2026-09-05 against Keycloak 26.7.3. Without prompt=login the Cookie authenticator
  // answers before Identity Provider Redirector, kc_idp_hint is ignored entirely, and the browser
  // is handed a validly signed realm token for whoever is already signed in - in one hop, having
  // never contacted the customer's provider. The console would then report a working connection on
  // the strength of a token that proves nothing. This assertion is the guard against that being
  // read as decoration and deleted.
  it("carries prompt=login, without which Keycloak answers from its own cookie and proves nothing", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.searchParams.get("prompt")).toBe("login");
  });

  it("uses the same PKCE machinery a real login does", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.searchParams.get("response_type")).toBe("code");
    expect(authorize.searchParams.get("code_challenge_method")).toBe("S256");
    expect(authorize.searchParams.get("code_challenge")).toBeTruthy();
    expect(authorize.searchParams.get("state")).toBeTruthy();
    expect(authorize.searchParams.get("code_verifier")).toBeNull();
  });

  it("seals its handoff into a cookie of its own, leaving a concurrent login alone", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    expect(cookieNamed(response, SSO_TEST_COOKIE)).toContain("HttpOnly");
    expect(cookieNamed(response, OAUTH_COOKIE)).toBeUndefined();
    expect(cookieNamed(response, SESSION_COOKIE)).toBeUndefined();
  });

  it("writes that cookie no script can read, no other origin can send, and nothing outlives", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    // It holds the PKCE verifier AND the ticket that authorises writing the verdict, so every one
    // of these attributes is load-bearing rather than conventional.
    const handoff = cookieNamed(response, SSO_TEST_COOKIE) ?? "";
    expect(handoff).toContain("Secure");
    expect(handoff).toContain("HttpOnly");
    expect(handoff).toContain("Path=/");
    expect(handoff).toContain("SameSite=Lax");
    expect(handoff).toContain("Max-Age=600");
  });

  it("asks for a fixed scope rather than whatever the link put in the URL", async () => {
    const response = await call(
      `https://axonia.dev/auth/sso-test?${TEST_LINK}&scope=openid+offline_access`,
    );

    // The link is copyable and lands in a browser nobody here controls, so it does not get to widen
    // what the test asks Keycloak for.
    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.searchParams.get("scope")).toBe("openid profile email");
  });

  it("keeps the ticket and the connection out of the URL, where a log or a referrer would hold them", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    const authorize = new URL(response.headers.get("Location") ?? "");
    expect(authorize.href).not.toContain("axt_a");
    const handoff = cookieNamed(response, SSO_TEST_COOKIE) ?? "";
    expect(handoff).not.toContain("axt_a");
    const opened = await unseal<{ ticket: string; connectionId: string }>(
      valueOf(handoff),
      await sealingKey(KEY),
    );
    expect(opened).toMatchObject({ ticket: "axt_a", connectionId: "7" });
  });

  it("refuses to remember a returnTo that would leave this origin", async () => {
    const response = await call(
      `https://axonia.dev/auth/sso-test?${TEST_LINK}&returnTo=%2F%2Fevil.example%2Fx`,
    );

    const handoff = cookieNamed(response, SSO_TEST_COOKIE) ?? "";
    const opened = await unseal<{ returnTo: string }>(valueOf(handoff), await sealingKey(KEY));
    expect(opened?.returnTo).toBe("/sso-test-complete");
  });

  // The console mints every link without one, so this is the path a test actually takes. The
  // fallback used to be "/", which is the marketing landing page: whoever ran the test was left
  // reading a product pitch with no word about the walk they had just completed.
  it("remembers the page that says the test finished when the link named nowhere", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`);

    const handoff = cookieNamed(response, SSO_TEST_COOKIE) ?? "";
    const opened = await unseal<{ returnTo: string }>(valueOf(handoff), await sealingKey(KEY));
    expect(opened?.returnTo).toBe("/sso-test-complete");
  });

  it("refuses an incomplete link rather than starting a walk it could never record", async () => {
    const noTicket = await call("https://axonia.dev/auth/sso-test?alias=acme&connectionId=7");
    const noAlias = await call("https://axonia.dev/auth/sso-test?ticket=axt_a&connectionId=7");
    const noConnection = await call("https://axonia.dev/auth/sso-test?alias=acme&ticket=axt_a");

    expect(noTicket.status).toBe(400);
    expect(noAlias.status).toBe(400);
    expect(noConnection.status).toBe(400);
  });

  it("refuses a link the origin would reject, before it spends a sign-in nobody can repeat", async () => {
    // Each of these passes an emptiness check and fails at the origin instead - after a real
    // brokered sign-in has already been spent, as a 400 that reaches nobody. Keycloak then refuses
    // to run a second one in that browser at all.
    const blankTicket = await call(
      "https://axonia.dev/auth/sso-test?alias=acme&ticket=%20%20&connectionId=7",
    );
    const wordyConnection = await call(
      `https://axonia.dev/auth/sso-test?alias=acme&ticket=axt_a&connectionId=abc`,
    );
    const pathTraversal = await call(
      "https://axonia.dev/auth/sso-test?alias=acme&ticket=axt_a&connectionId=..%2F..%2Fx",
    );

    expect(blankTicket.status).toBe(400);
    expect(wordyConnection.status).toBe(400);
    expect(pathTraversal.status).toBe(400);
    expect(setCookies(blankTicket)).toHaveLength(0);
  });

  it("answers 502 rather than spending a real sign-in it has nowhere to report", async () => {
    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, {
      ...env,
      EDGE_SHARED_SECRET: "",
    });

    expect(response.status).toBe(502);
    expect(setCookies(response)).toHaveLength(0);
  });

  it("is a GET and nothing else", async () => {
    expect(
      (await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, { method: "POST" })).status,
    ).toBe(405);
  });
});

describe("GET /auth/sso-test/callback", () => {
  it("exchanges the code with the verifier it sealed, against the test's own redirect URI", async () => {
    await walkedSsoTest();

    const body = new URLSearchParams(String(fetchSpy.mock.calls[0]?.[1]?.body));
    expect(body.get("grant_type")).toBe("authorization_code");
    expect(body.get("code")).toBe("the-code");
    expect(body.get("code_verifier")).toBeTruthy();
    expect(body.get("redirect_uri")).toBe("https://axonia.dev/auth/sso-test/callback");
  });

  it("records the verdict at the origin, behind the same gate header the proxy stamps", async () => {
    await walkedSsoTest();

    const posted = verdictCall();
    expect(posted?.target.href).toBe(
      "https://backend.internal/axonia/sso/connections/7/test-result",
    );
    expect(posted?.init.method).toBe("POST");
    expect(new Headers(posted?.init.headers).get("X-Axonia-Edge-Auth")).toBe("an-edge-secret");
    expect(recordedVerdict()).toEqual({
      ticket: "axt_a",
      token: ACCESS_TOKEN,
      failureDetail: null,
    });
  });

  it("never sets the session cookie: nobody is being signed in to axonia here", async () => {
    const response = await walkedSsoTest();

    expect(cookieNamed(response, SESSION_COOKIE)).toBeUndefined();
    expect(cookieNamed(response, OAUTH_COOKIE)).toBeUndefined();
  });

  it("clears its own handoff cookie, so a verifier cannot be paired with a second code", async () => {
    const response = await walkedSsoTest();

    expect(cookieNamed(response, SSO_TEST_COOKIE)).toContain("Max-Age=0");
  });

  it("ends the session it just established, and returns to where the test started", async () => {
    const { cookie, state } = await startedSsoTest(`${TEST_LINK}&returnTo=%2Fadmin%2Fsso`);

    const response = await ssoTestCallback(cookie, `code=the-code&state=${state}`);

    expect(response.status).toBe(302);
    const end = new URL(response.headers.get("Location") ?? "");
    expect(end.pathname).toBe("/realms/axonia/protocol/openid-connect/logout");
    expect(end.searchParams.get("id_token_hint")).toBe("an-id-token");
    expect(end.searchParams.get("post_logout_redirect_uri")).toBe("https://axonia.dev/admin/sso");
  });

  it("returns straight to the wizard when there is no id_token to end a session with", async () => {
    fetchSpy.mockResolvedValue(tokenResponse({ access_token: ACCESS_TOKEN, expires_in: 300 }));
    const { cookie, state } = await startedSsoTest(`${TEST_LINK}&returnTo=%2Fadmin%2Fsso`);

    const response = await ssoTestCallback(cookie, `code=the-code&state=${state}`);

    expect(response.headers.get("Location")).toBe("/admin/sso");
  });

  it("never sends a browser off this origin, whatever returnTo asked for", async () => {
    fetchSpy.mockResolvedValue(tokenResponse({ access_token: ACCESS_TOKEN, expires_in: 300 }));
    const { cookie, state } = await startedSsoTest(`${TEST_LINK}&returnTo=%2F%2Fevil.example%2Fx`);

    const response = await ssoTestCallback(cookie, `code=the-code&state=${state}`);

    expect(response.headers.get("Location")).toBe("/sso-test-complete");
  });

  it("ends on the page that says the test finished, for the link the console actually mints", async () => {
    const { cookie, state } = await startedSsoTest();

    const response = await ssoTestCallback(cookie, `code=the-code&state=${state}`);

    const end = new URL(response.headers.get("Location") ?? "");
    expect(end.searchParams.get("post_logout_redirect_uri")).toBe(
      "https://axonia.dev/sso-test-complete",
    );
  });

  it("reports a failed exchange as a failed test rather than a broken page", async () => {
    const { cookie, state } = await startedSsoTest();
    fetchSpy.mockResolvedValue(tokenResponse({ error: "invalid_grant" }, 400));

    const response = await ssoTestCallback(cookie, `code=the-code&state=${state}`);

    // Null, not prose: the walk produced no token and the provider named no error, which is exactly
    // what ConnectionTestFailure.reportedAs turns into NO_TOKEN.
    expect(recordedVerdict()).toEqual({ ticket: "axt_a", token: null, failureDetail: null });
    expect(response.status).toBe(302);
    expect(cookieNamed(response, SESSION_COOKIE)).toBeUndefined();
    expect(cookieNamed(response, SSO_TEST_COOKIE)).toContain("Max-Age=0");
  });

  // The backend maps failureDetail through ConnectionTestFailure.reportedAs, which reads an OAuth
  // ERROR CODE: "access_denied" becomes ACCESS_DENIED, "different_user_authenticated" becomes
  // SESSION_ALREADY_HELD, absent becomes NO_TOKEN, anything else becomes PROVIDER_ERROR. Prose here
  // would collapse every one of those into PROVIDER_ERROR while both gates stayed green, because
  // neither side of this join can see the other.
  it("reports the provider's own error code, which is what the backend maps to a reason", async () => {
    const { cookie, state } = await startedSsoTest();

    const response = await ssoTestCallback(cookie, `error=access_denied&state=${state}`);

    expect(recordedVerdict()).toEqual({
      ticket: "axt_a",
      token: null,
      failureDetail: "access_denied",
    });
    expect(response.status).toBe(302);
  });

  it("reports the refusal this whole feature exists to explain, by its code", async () => {
    const { cookie, state } = await startedSsoTest();

    const response = await ssoTestCallback(
      cookie,
      `error=different_user_authenticated&state=${state}`,
    );

    expect(recordedVerdict()).toMatchObject({ failureDetail: "different_user_authenticated" });
    expect(response.status).toBe(302);
  });

  it("says nothing a provider echoed back, so a verdict cannot carry a name or an address", async () => {
    const { cookie, state } = await startedSsoTest();

    await ssoTestCallback(
      cookie,
      `error=access_denied&error_description=alice%40acme.example+is+blocked&state=${state}`,
    );

    // Asserted as the whole body rather than as an absence: `expect(String(undefined))` passes when
    // no verdict was posted at all, which would prove the opposite of what this test claims.
    expect(recordedVerdict()).toEqual({
      ticket: "axt_a",
      token: null,
      failureDetail: "access_denied",
    });
  });

  it("refuses to forward an error that is not shaped like an OAuth code", async () => {
    const { cookie, state } = await startedSsoTest();

    // A provider that puts prose in `error` rather than in `error_description` must not have it
    // written through to a column ADR-0017 declares non-personal. PROVIDER_ERROR is where an
    // unrecognised code lands anyway, so nothing is lost by refusing this one.
    const response = await ssoTestCallback(
      cookie,
      `error=already+authenticated+as+alice%40acme.example&state=${state}`,
    );

    expect(recordedVerdict()).toEqual({
      ticket: "axt_a",
      token: null,
      failureDetail: "provider_error",
    });
    expect(response.status).toBe(302);
  });

  it("refuses a state the browser was never issued, and writes no verdict for it", async () => {
    const { cookie } = await startedSsoTest();

    const response = await ssoTestCallback(cookie, "code=the-code&state=a-state-an-attacker-chose");

    expect(response.status).toBe(400);
    expect(verdictCall()).toBeUndefined();
    expect(cookieNamed(response, SESSION_COOKIE)).toBeUndefined();
  });

  it("writes nothing when there is no handoff cookie, because there is no ticket to write with", async () => {
    const response = await call("https://axonia.dev/auth/sso-test/callback?code=c&state=s");

    expect(response.status).toBe(400);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it("is a GET and nothing else", async () => {
    expect(
      (await call("https://axonia.dev/auth/sso-test/callback", { method: "POST" })).status,
    ).toBe(405);
  });
});

/**
 * Whatever the origin says about the verdict is invisible in the response this route returns: the
 * browser is redirected onward either way. So the answer is read and attributed, and these are the
 * only tests that can prove it, because no status here changes.
 */
describe("the verdict the origin refused", () => {
  /** The origin answering one way for the verdict and Keycloak another for the exchange. */
  const originAnswering = (status: number): void => {
    fetchSpy.mockImplementation(async (target: unknown) =>
      String(target).includes("/test-result")
        ? new Response(null, { status })
        : tokenResponse({ access_token: ACCESS_TOKEN, expires_in: 300 }),
    );
  };

  const reportingEnv = (reported: string[]): SsoTestEnv => ({
    ...env,
    reportFailure: (failure: string): void => {
      reported.push(failure);
    },
  });

  it("attributes a refused verdict rather than reporting a test that never landed as a pass", async () => {
    const reported: string[] = [];
    const { cookie, state } = await startedSsoTest();
    originAnswering(401);

    const response = await call(
      `https://axonia.dev/auth/sso-test/callback?code=the-code&state=${state}`,
      { headers: { Cookie: cookie } },
      reportingEnv(reported),
    );

    // 401 is gate-secret drift, 400 is a token past the request's size cap, 5xx is an origin
    // mid-deploy. All three read as success without this.
    expect(reported).toEqual(["origin_error"]);
    expect(response.status).toBe(302);
  });

  it("attributes an origin that could not be reached at all", async () => {
    const reported: string[] = [];
    const { cookie, state } = await startedSsoTest();
    fetchSpy.mockImplementation(async (target: unknown) => {
      if (String(target).includes("/test-result")) {
        throw new Error("unreachable");
      }
      return tokenResponse({ access_token: ACCESS_TOKEN, expires_in: 300 });
    });

    const response = await call(
      `https://axonia.dev/auth/sso-test/callback?code=the-code&state=${state}`,
      { headers: { Cookie: cookie } },
      reportingEnv(reported),
    );

    expect(reported).toEqual(["origin_unreachable"]);
    expect(response.status).toBe(302);
  });

  it("attributes nothing when the verdict landed", async () => {
    const reported: string[] = [];
    const { cookie, state } = await startedSsoTest();
    originAnswering(204);

    await call(
      `https://axonia.dev/auth/sso-test/callback?code=the-code&state=${state}`,
      { headers: { Cookie: cookie } },
      reportingEnv(reported),
    );

    expect(reported).toEqual([]);
  });
});

describe("the sign-in test against the endpoints the issuer advertises", () => {
  const GENERIC_ISSUER = "https://idp.example/tenant";
  const genericEnv: SsoTestEnv = { ...env, OIDC_ISSUER: GENERIC_ISSUER };

  const walkedAgainst = async (customEnv: SsoTestEnv): Promise<Response> => {
    const started = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, customEnv);
    const handoff = cookieNamed(started, SSO_TEST_COOKIE) ?? "";
    const state = new URL(started.headers.get("Location") ?? "").searchParams.get("state") ?? "";
    return call(
      `https://axonia.dev/auth/sso-test/callback?code=the-code&state=${state}`,
      { headers: { Cookie: `${SSO_TEST_COOKIE}=${valueOf(handoff)}` } },
      customEnv,
    );
  };

  it("walks through the authorization endpoint and ends at the end-session endpoint advertised", async () => {
    identityProvider.serve(GENERIC_ISSUER, {
      issuer: GENERIC_ISSUER,
      authorization_endpoint: "https://idp.example/authorize",
      token_endpoint: "https://idp.example/token",
      end_session_endpoint: "https://idp.example/logout",
    });

    const started = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, genericEnv);
    const response = await walkedAgainst(genericEnv);

    const authorize = new URL(started.headers.get("Location") ?? "");
    expect(authorize.origin + authorize.pathname).toBe("https://idp.example/authorize");
    expect(String(fetchSpy.mock.calls[0]?.[0])).toBe("https://idp.example/token");
    const end = new URL(response.headers.get("Location") ?? "");
    expect(end.origin + end.pathname).toBe("https://idp.example/logout");
  });

  it("returns straight to where the test started when the issuer advertises no end-session endpoint", async () => {
    identityProvider.serve(GENERIC_ISSUER, {
      issuer: GENERIC_ISSUER,
      authorization_endpoint: "https://idp.example/authorize",
      token_endpoint: "https://idp.example/token",
    });

    const response = await walkedAgainst(genericEnv);

    expect(response.headers.get("Location")).toBe("/sso-test-complete");
  });

  it("answers 503 rather than starting a walk when the issuer cannot be reached", async () => {
    identityProvider.serve(GENERIC_ISSUER, () => {
      throw new TypeError("fetch failed");
    });

    const response = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, genericEnv);

    expect(response.status).toBe(503);
    expect(setCookies(response)).toHaveLength(0);
  });

  // The walk already happened at the customer's provider, so the person running it is owed an
  // answer about the connection rather than a broken page, exactly as for a refused code exchange.
  it("records a failed test rather than a broken page when discovery fails at the callback", async () => {
    identityProvider.serve(GENERIC_ISSUER, keycloakLike(GENERIC_ISSUER));
    const started = await call(`https://axonia.dev/auth/sso-test?${TEST_LINK}`, undefined, genericEnv);
    const handoff = cookieNamed(started, SSO_TEST_COOKIE) ?? "";
    const state = new URL(started.headers.get("Location") ?? "").searchParams.get("state") ?? "";
    vi.resetModules();
    ({ handleSsoTest } = await import("./sso-test"));
    identityProvider.serve(GENERIC_ISSUER, () => {
      throw new TypeError("fetch failed");
    });

    const response = await call(
      `https://axonia.dev/auth/sso-test/callback?code=the-code&state=${state}`,
      { headers: { Cookie: `${SSO_TEST_COOKIE}=${valueOf(handoff)}` } },
      genericEnv,
    );

    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toBe("/sso-test-complete");
    expect(recordedVerdict()).toEqual({ ticket: "axt_a", token: null, failureDetail: null });
  });
});
