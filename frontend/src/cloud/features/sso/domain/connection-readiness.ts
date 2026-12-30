import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import type { StatusTone } from "@/components/ui/StatusChip";

export interface ReadinessView {
  tone: StatusTone;
  label: string;
  detail: string | null;
  /**
   * A second chip to draw before the first, or null.
   *
   * Only ever the good half of a state whose own label names an absence, which is
   * `REACHABLE_ROUTING_NOBODY` and nothing else. "No domains yet" on its own reads as a
   * connection that failed, and the fact that it did not is otherwise visible only four steps
   * down the page. Every other state's label already carries its own good news - `LIVE` says it
   * outright, `NOT_REACHABLE` and `DISABLED` have none - so a companion there would be a chip
   * repeating its neighbour.
   */
  companion: ToneAndLabel | null;
}

interface ToneAndLabel {
  tone: StatusTone;
  label: string;
}

/**
 * A connection whose sign-in test has never run, which the backend reports as `NOT_REACHABLE`
 * along with every connection whose test failed.
 *
 * The two are the same readiness and not the same news, and the chip has to say which. "Not
 * reachable" over "Not tested yet." claimed a failure nobody had measured, in a red the eye reads
 * before either sentence, on the state every connection is in the moment it is created.
 */
const NOT_TESTED: ToneAndLabel = { tone: "neutral", label: "Not tested yet" };

function toneAndLabel(connection: SsoConnection): ToneAndLabel {
  switch (connection.readiness) {
    case "DISABLED":
      return { tone: "neutral", label: "Disabled" };
    case "NOT_REACHABLE":
      return connection.lastTestOutcome === null
        ? NOT_TESTED
        : { tone: "danger", label: "Not reachable" };
    case "REACHABLE_ROUTING_NOBODY":
      return { tone: "warning", label: "No domains yet" };
    case "LIVE":
      return { tone: "success", label: "Live" };
  }
}

/**
 * One sentence per `ConnectionTestFailure` name the backend stores, written in the product's
 * voice rather than carried from the provider: `lastTestDetail` is a bounded reason code, never
 * the identity provider's own words, because that column is declared non-personal under
 * ADR-0017 and an identity provider's headline error quotes a username verbatim.
 */
const FAILURE_SENTENCES: Record<string, string> = {
  NO_TOKEN: "The sign-in test returned no token and no reason for it.",
  TOKEN_NOT_VERIFIED:
    "The token that came back does not verify against the realm's signing keys.",
  NOT_THIS_CONNECTION:
    "The sign-in went through a different connection, or through no identity provider at all.",
  NOT_THIS_ROUTE:
    "The sign-in came back through another of this connection's routes.",
  TENANT_NOT_PROVED:
    "The realm did not prove the Microsoft directory this connection names, so Microsoft Graph stays off and no email domain can be vouched for.",
  NO_TENANT_NAMED:
    "This connection names no Microsoft directory, so no sign-in through it can prove one; add the directory (tenant) ID to fix it.",
  SESSION_ALREADY_HELD:
    "The browser already held a session, and a second one was refused.",
  // "Somebody declined" rather than "the provider declined": the commonest way here is a person
  // pressing Cancel on the consent screen, and reporting that as a refusal by the provider sends an
  // administrator to debug a connection that is working.
  ACCESS_DENIED:
    "Somebody declined the sign-in at the provider, or the provider refused it.",
  PROVIDER_ERROR:
    "The provider refused the sign-in for a reason axonia does not recognize.",
};

/**
 * A code the backend has not shipped yet degrades to this rather than being refused or shown
 * raw: `lastTestDetail` is a plain string precisely so a new reason code does not break the
 * console the day it starts appearing.
 */
const UNRECOGNIZED_FAILURE_SENTENCE =
  "The sign-in test failed for a reason not recognized yet.";

/**
 * Exported for the sign-in test step, which reports the same failure in its own panel. Shared
 * rather than restated there: two places writing their own sentence for `SESSION_ALREADY_HELD`
 * is how the console ends up saying two different things about one stored code.
 */
export function failureSentence(code: string | null): string {
  if (code === null) {
    return UNRECOGNIZED_FAILURE_SENTENCE;
  }
  return FAILURE_SENTENCES[code] ?? UNRECOGNIZED_FAILURE_SENTENCE;
}

/**
 * The failure's own sentence, or nothing.
 *
 * An untested connection gets no sentence now that its chip says so itself: the line under the
 * chip is drawn in the danger tone at both call sites, and every state that reaches it is a
 * measured failure.
 */
function detailFor(connection: SsoConnection): string | null {
  if (
    connection.readiness !== "NOT_REACHABLE" ||
    connection.lastTestOutcome === null
  ) {
    return null;
  }
  return failureSentence(connection.lastTestDetail);
}

const SIGN_IN_VERIFIED: ToneAndLabel = {
  tone: "success",
  label: "Sign-in verified",
};

function companionFor(connection: SsoConnection): ToneAndLabel | null {
  return connection.readiness === "REACHABLE_ROUTING_NOBODY"
    ? SIGN_IN_VERIFIED
    : null;
}

export function readinessView(connection: SsoConnection): ReadinessView {
  return {
    ...toneAndLabel(connection),
    detail: detailFor(connection),
    companion: companionFor(connection),
  };
}
