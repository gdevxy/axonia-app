// The sign-in test: a second OAuth flow that deliberately establishes no session.
//
// An administrator configures a connection to a customer's identity provider and needs to know
// whether it actually works. The only honest answer is a real brokered sign-in through that
// provider, so this walks one, records the verdict against the connection, and ends the session it
// just created. It sets no session cookie on any path: nobody is being signed in to axonia here.
//
// A module of its own because only the Cloud Worker registers it. It brokers through Keycloak
// (`kc_idp_hint`) into a customer's provider, which is a Cloud edition feature: an edge that does
// not import this module cannot answer it at all.

import {
  AUTH_PATH,
  type AuthEnv,
  authConfiguration,
  discoveredOrNull,
  exchange,
  identityProviderUnreachable,
  methodNotAllowed,
  OAUTH_MAX_AGE_SECONDS,
  type OidcEndpoints,
  problem,
  randomUrlSafe,
  redirect,
  s256,
  safeReturnTo,
} from "./auth.ts";
import { EDGE_AUTH_HEADER, ORIGIN_ERROR, ORIGIN_UNREACHABLE } from "./edge-gate.ts";
import {
  clearedCookie,
  cookieHeader,
  hostCookieName,
  readCookie,
  seal,
  unseal,
} from "./sealed-cookie.ts";

export interface SsoTestEnv extends AuthEnv {
  /**
   * The backend, the same value index.ts proxies to. The sign-in test is the one flow at the edge
   * that reaches the origin rather than only the identity provider: it records its own verdict.
   */
  BACKEND_ORIGIN: string;
  /**
   * A Wrangler secret: the value index.ts stamps into EDGE_AUTH_HEADER on everything it proxies.
   * The origin's gate refuses a request without it, and the sign-in test's verdict is a request to
   * the origin, so it is sent from here too rather than through a mechanism of its own.
   */
  EDGE_SHARED_SECRET: string;
}

/**
 * The sign-in test's own handoff, deliberately not the login's. The two flows can be in flight in
 * one browser at once - an administrator starts a real login in a tab while a test walk is halfway
 * through a customer's identity provider in another - and sharing `oauthCookieName` would have
 * whichever started second overwrite the other's verifier and state, ending the first in a restart
 * nobody could explain.
 */
export const ssoTestCookieName = (namePrefix: string): string =>
  hostCookieName(namePrefix, "ssotest");

const SSO_TEST_START_PATH = `${AUTH_PATH}/sso-test`;
const SSO_TEST_CALLBACK_PATH = `${AUTH_PATH}/sso-test/callback`;

export const isSsoTestPath = (pathname: string): boolean =>
  pathname === SSO_TEST_START_PATH || pathname === SSO_TEST_CALLBACK_PATH;

/**
 * What the sign-in test's own handoff cookie holds. The ticket and the connection it names travel
 * sealed rather than on the URL for the same reason the verifier does: the callback URL is written
 * into Keycloak's event log and into a referrer, and the ticket is the whole authorization for
 * writing the verdict. A ticket readable from a log is a verdict anybody can forge.
 */
interface SsoTestState {
  state: string;
  verifier: string;
  returnTo: string;
  ticket: string;
  connectionId: string;
}

/**
 * The scope a sign-in test asks for. Fixed rather than read off the URL, unlike a login: this link
 * is copyable and is meant to be opened in a browser nobody here controls, and a test has no
 * business asking for anything wider than the identity the backend verifies.
 */
const SSO_TEST_SCOPE = "openid profile email";

/**
 * Where a sign-in test ends when the link named nowhere, which is every link the console mints.
 *
 * A public page rather than the front door. The browser that ran the test holds no axonia session
 * and never will - `ssoTestCallback` sets no session cookie on any path - so the marketing landing
 * page is what `safeReturnTo`'s own fallback produces, and it says nothing at all about the walk
 * that just finished. Whoever opened the link may be a colleague in the customer's directory with
 * no axonia account, so the page they land on has to be readable signed out and has to say the
 * test ran.
 */
const SSO_TEST_DONE_PATH = "/sso-test-complete";

/**
 * The same reduction a login makes, with the sign-in test's own fallback.
 *
 * A `returnTo` is still honoured when a caller sets one and it stays on this origin; nothing in
 * the console sets one today. Everything else - absent, or pointing off this origin, or naming the
 * front door - lands on the page that says what happened, because "/" is where an unsafe value was
 * being reduced to and a silent marketing page is a worse answer than no answer.
 */
const ssoTestReturnTo = (raw: string | null): string => {
  const reduced = safeReturnTo(raw);
  return reduced === "/" ? SSO_TEST_DONE_PATH : reduced;
};

/**
 * What the verdict carries when no token came back: **the OAuth error code and nothing else**.
 *
 * The backend's `ConnectionTestFailure.reportedAs` maps this to a bounded reason code -
 * `different_user_authenticated` to SESSION_ALREADY_HELD, `access_denied` to ACCESS_DENIED, absent
 * or blank to NO_TOKEN, anything else to PROVIDER_ERROR - and `sso_connection.last_test_detail` is
 * declared non-personal under ADR-0017, so a code is the only thing that may travel. Prose here
 * would collapse every distinct failure into PROVIDER_ERROR, including the measured headline one,
 * and no gate on either side of this join can see that: the edge would assert its own string and
 * the backend would assert its own enum, both green.
 *
 * `error` is the safe half of the OAuth error response, and `error_description` is the dangerous
 * half: that is the free-text field Keycloak fills with "You are already authenticated as different
 * user 'alice' in this session", and it is never read here. The shape guard below is what keeps that
 * distinction from resting on a provider's good manners.
 */
const OAUTH_ERROR_CODE = /^[a-z0-9_.:-]{1,64}$/i;

/**
 * The bucket for an `error` that is not shaped like an OAuth error code. It is deliberately a value
 * `reportedAs` does not recognise, so it lands on PROVIDER_ERROR - the same place an unknown code
 * lands - rather than on NO_TOKEN, which would claim the provider said nothing when it did.
 */
const UNSHAPED_PROVIDER_ERROR = "provider_error";

const verdictDetail = (accessToken: string | null, providerError: string | null): string | null => {
  if (accessToken !== null || providerError === null) {
    // No provider error and no token is the "came back with nothing and said nothing about why"
    // case, which is precisely what a null failureDetail means to reportedAs: NO_TOKEN.
    return null;
  }
  return OAUTH_ERROR_CODE.test(providerError) ? providerError : UNSHAPED_PROVIDER_ERROR;
};

/**
 * Whether this deployment can record a verdict at all. Checked before the walk starts rather than
 * only at the callback: sending somebody out through a customer's identity provider, only to have
 * nowhere to write the answer, wastes a real sign-in and leaves the console reporting nothing.
 */
const canRecordVerdict = (env: SsoTestEnv): boolean =>
  Boolean(env.EDGE_SHARED_SECRET) && URL.canParse(env.BACKEND_ORIGIN);

const notConfiguredForTesting = (): Response =>
  problem(502, "Bad Gateway", "The edge is not configured to record a sign-in test.");

/**
 * The verdict, posted to the origin. Unauthenticated at the backend - the sealed ticket is the
 * authorization, because the browser running the test holds no axonia session and was never going to
 * - but still behind the edge gate, so it carries the same header index.ts stamps on everything it
 * proxies. A failure to reach the origin is swallowed as far as the browser is concerned: the walk
 * still ends, and the ticket simply expires unredeemed, which the console renders as a test that
 * produced no answer.
 *
 * Swallowed for the browser is not swallowed for an operator, though, which is why the answer is
 * read rather than discarded. Every way this can go wrong - gate-secret drift answering 401, a
 * token too large for the request's own size cap answering 400, an origin mid-deploy answering
 * 5xx - is invisible in the response this route returns, because the redirect below is identical
 * either way. Attributed through `reportFailure`, it lands on the request's own span as
 * `axonia.edge.failure`, which is the field that names a runbook.
 */
async function recordVerdict(
  env: SsoTestEnv,
  handoff: SsoTestState,
  token: string | null,
  failureDetail: string | null,
): Promise<void> {
  const target = new URL(
    `/axonia/sso/connections/${encodeURIComponent(handoff.connectionId)}/test-result`,
    env.BACKEND_ORIGIN,
  );
  try {
    const response = await fetch(target, {
      method: "POST",
      headers: { "content-type": "application/json", [EDGE_AUTH_HEADER]: env.EDGE_SHARED_SECRET },
      body: JSON.stringify({ ticket: handoff.ticket, token, failureDetail }),
    });
    if (!response.ok) {
      env.reportFailure?.(ORIGIN_ERROR);
    }
  } catch {
    env.reportFailure?.(ORIGIN_UNREACHABLE);
  }
}

/**
 * A sign-in test, started. A login's machinery exactly - the same verifier, the same state, the
 * same S256 challenge - with a hint at the connection under test, a callback of its own, and a
 * handoff sealed into a cookie of its own.
 *
 * `prompt=login` is load-bearing, and it is not a style choice. Measured 2026-09-05 against Keycloak
 * 26.7.3: WITHOUT it, the `Cookie` authenticator answers before `Identity Provider Redirector`, the
 * `kc_idp_hint` is ignored entirely, and the browser is handed a validly signed realm token for
 * whoever is already signed in - in one hop, having never contacted the customer's provider. That is
 * a silent false pass, and the console would report a working connection on the strength of a token
 * that proves nothing. Do not remove it.
 *
 * The measured corollary, which is why this link is copyable rather than a button: WITH
 * `prompt=login`, a browser already holding an axonia session gets `HTTP 400` from Keycloak
 * (`error="different_user_authenticated"`). Keycloak refuses the second sign-in rather than
 * replacing the first - the administrator's session survives untouched - so the test simply cannot
 * run in the administrator's own browser. It has to be a private window, or a colleague who is in
 * the customer's directory.
 */
async function ssoTest(env: SsoTestEnv, url: URL, key: CryptoKey): Promise<Response> {
  if (!canRecordVerdict(env)) {
    return notConfiguredForTesting();
  }

  // Checked here for the same reason canRecordVerdict is: a link the origin will refuse still walks
  // a browser out through a customer's identity provider first, and spends a real sign-in that
  // Keycloak then refuses to repeat in that browser. A bare emptiness test is not enough for that -
  // it admits a whitespace-only ticket and a connectionId that is not a number, both of which reach
  // the origin only after the walk, as a 400 nobody sees. The connection id is Long on the backend.
  const alias = (url.searchParams.get("alias") ?? "").trim();
  const ticket = (url.searchParams.get("ticket") ?? "").trim();
  const connectionId = (url.searchParams.get("connectionId") ?? "").trim();
  if (alias === "" || ticket === "" || !/^[0-9]{1,19}$/.test(connectionId)) {
    return problem(400, "Bad Request", "The sign-in test link is incomplete.");
  }

  const endpoints = await discoveredOrNull(env);
  if (endpoints === null) {
    return identityProviderUnreachable();
  }

  const verifier = randomUrlSafe();
  const state = randomUrlSafe();
  const handoff: SsoTestState = {
    state,
    verifier,
    returnTo: ssoTestReturnTo(url.searchParams.get("returnTo")),
    ticket,
    connectionId,
  };

  const authorize = new URL(endpoints.authorization);
  authorize.searchParams.set("client_id", env.OIDC_CLIENT_ID);
  authorize.searchParams.set("redirect_uri", new URL(SSO_TEST_CALLBACK_PATH, url.origin).href);
  authorize.searchParams.set("response_type", "code");
  authorize.searchParams.set("scope", SSO_TEST_SCOPE);
  authorize.searchParams.set("state", state);
  authorize.searchParams.set("code_challenge", await s256(verifier));
  authorize.searchParams.set("code_challenge_method", "S256");
  authorize.searchParams.set("kc_idp_hint", alias);
  authorize.searchParams.set("prompt", "login");
  return redirect(authorize.href, [
    cookieHeader(ssoTestCookieName(env.COOKIE_NAME_PREFIX), await seal(handoff, key), {
      maxAgeSeconds: OAUTH_MAX_AGE_SECONDS,
    }),
  ]);
}

/**
 * The return from a sign-in test. Every path here does three things and no fourth: it records a
 * verdict, it clears the test cookie, and it sends the browser back to where the test started. It
 * never sets the session cookie, including when the walk succeeded.
 *
 * A code exchange that fails is a FAILED TEST rather than a broken page. The person running this
 * needs to be told the provider did not return a usable token, which is an answer about the
 * connection; a 500 tells them something about axonia instead, and leaves the connection's state
 * unchanged and the ticket unspent. An identity provider that cannot be discovered at this point is
 * the same answer: no token came back.
 */
async function ssoTestCallback(
  request: Request,
  env: SsoTestEnv,
  url: URL,
  key: CryptoKey,
): Promise<Response> {
  if (!canRecordVerdict(env)) {
    return notConfiguredForTesting();
  }

  const cookie = ssoTestCookieName(env.COOKIE_NAME_PREFIX);
  // No handoff means no ticket, and without a ticket there is nothing this route may write. It is
  // deliberately not restarted the way a login's callback restarts: a fresh authorize request would
  // spend a second real sign-in at the customer's provider against a ticket that is already gone.
  const sealed = readCookie(request, cookie);
  const handoff = sealed === undefined ? null : await unseal<SsoTestState>(sealed, key);
  // Compared against the cookie the browser sent back, the same CSRF defence a login's callback
  // makes: an attacker can put any `state` in a URL, but cannot write this cookie into a victim's
  // browser, and a forged callback would otherwise write a verdict nobody asked for.
  if (handoff === null || handoff.state !== url.searchParams.get("state")) {
    return problem(400, "Bad Request", "The sign-in test could not be completed.");
  }

  const code = url.searchParams.get("code");
  const endpoints = code === null ? null : await discoveredOrNull(env);
  const tokens =
    code === null || endpoints === null
      ? null
      : await exchange(env, endpoints, {
          grant_type: "authorization_code",
          code,
          redirect_uri: new URL(SSO_TEST_CALLBACK_PATH, url.origin).href,
          code_verifier: handoff.verifier,
        });

  const accessToken = tokens?.access_token ?? null;
  await recordVerdict(
    env,
    handoff,
    accessToken,
    verdictDetail(accessToken, url.searchParams.get("error")),
  );

  return redirect(endOfTestSession(endpoints, url, handoff, tokens?.id_token), [
    clearedCookie(cookie),
  ]);
}

/**
 * Where the browser goes once the verdict is in: {@link SSO_TEST_DONE_PATH}, or wherever the link
 * asked for. With an `id_token` this is RP-initiated logout, so the session the test just
 * established at Keycloak ends rather than being left for the next visitor to this browser to
 * inherit; Keycloak then sends them on. Without one there is no session to end and nothing to hint
 * with, and a logout URL lacking `id_token_hint` would show Keycloak's own confirmation page
 * instead of returning anybody anywhere. A provider advertising no end-session endpoint leaves
 * nothing to redirect through either.
 *
 * `returnTo` is re-reduced through safeReturnTo even though ssoTest already did: it is the value
 * this route hands to a browser as a location, and an open redirect here would be a real
 * vulnerability rather than an untidy one. Reduced rather than re-defaulted, because a sealed
 * handoff can only hold what ssoTest put in it, which is already on this origin.
 */
const endOfTestSession = (
  endpoints: OidcEndpoints | null,
  url: URL,
  handoff: SsoTestState,
  idToken: string | undefined,
): string => {
  const returnTo = safeReturnTo(handoff.returnTo);
  if (idToken === undefined || endpoints === null || endpoints.endSession === null) {
    return returnTo;
  }
  const end = new URL(endpoints.endSession);
  end.searchParams.set("id_token_hint", idToken);
  end.searchParams.set("post_logout_redirect_uri", new URL(returnTo, url.origin).href);
  return end.href;
};

/**
 * `/auth/sso-test` and `/auth/sso-test/callback`, answered for a Worker that registers them, under
 * the same configuration checks every `/auth/*` route passes.
 */
export async function handleSsoTest(
  request: Request,
  env: SsoTestEnv,
  url: URL,
): Promise<Response> {
  const configuration = await authConfiguration(env);
  if (configuration instanceof Response) {
    return configuration;
  }

  switch (url.pathname) {
    case SSO_TEST_START_PATH:
      return request.method === "GET" ? ssoTest(env, url, configuration.key) : methodNotAllowed();
    case SSO_TEST_CALLBACK_PATH:
      return request.method === "GET"
        ? ssoTestCallback(request, env, url, configuration.key)
        : methodNotAllowed();
    default:
      return problem(404, "Not Found", "No such authentication route.");
  }
}
