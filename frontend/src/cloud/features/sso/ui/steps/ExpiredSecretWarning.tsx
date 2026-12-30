import type { CredentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import { credentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import { formatSecretExpiryDate } from "@/cloud/features/sso/domain/secret-state";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { CredentialWarningBanner } from "@/cloud/features/sso/ui/CredentialWarningBanner";
import { useNow } from "@/lib/use-wake-at";

/**
 * The one added clause the sign-in test step earns beside the expired-secret chip, and the
 * measured reason the verdict above it can be stale rather than wrong. A brokered sign-in refused
 * for a bad client credential never reaches that step's own callback, so no verdict is ever
 * recorded for it; the step can sit on a "Passed" from months ago while sign-in through the
 * connection is comprehensively broken today.
 *
 * Drawn beside a passing verdict alone (see {@link lapseNote}). "Not tested yet" has no verdict
 * to predate the lapse, and a "Failed" one agrees with the chip: hedging the single recorded
 * fact that corroborates the chip invites the reader to discount it.
 */
const VERDICT_MAY_PREDATE_THE_LAPSE =
  "A sign-in test run against a refused credential records no result at all, so the verdict above may predate the lapse.";

/**
 * What to say instead when the verdict postdates the recorded expiry.
 *
 * The expiry is administrator-typed and never verified against the provider, as
 * `OidcCredentialSource`'s own javadoc says. A verdict recorded at all is proof the
 * provider did not refuse the credential at that moment, because a refused one records nothing,
 * so a pass on or after the recorded date is evidence against the date rather than against the
 * connection. Saying "sign-in fails" over a green "Passed" stamped a month later would put the
 * claim and its own refutation three lines apart on one screen.
 *
 * The chip stays either way: the recorded expiry is still the fact somebody has to correct.
 */
const RECORDED_EXPIRY_IS_IN_DOUBT =
  "A sign-in test passed on or after the recorded expiry date, so the date on record is what is in doubt rather than the connection.";

/**
 * The recorded expiry that a passing verdict outlasted, or null where no such pair exists.
 *
 * Returning the date rather than a boolean is what lets the two callers below stay in agreement:
 * one decides which sentence to draw, the other rewrites the chip's own detail, and a module that
 * answered this question twice could answer it two ways.
 */
function expiryThePassOutlasted(connection: SsoConnection): string | null {
  const testedAt = connection.lastTestAt;
  const expiresAt = connection.oidcSecretExpiresAt;
  if (
    connection.lastTestOutcome !== "PASSED" ||
    testedAt === null ||
    expiresAt === null
  ) {
    return null;
  }
  return new Date(testedAt).getTime() >= new Date(expiresAt).getTime()
    ? expiresAt
    : null;
}

/**
 * The sentence under the expired-secret chip, or null where there is no verdict for it to be
 * about. Both facts it weighs sit on the connection, so the comparison costs nothing.
 */
function lapseNote(connection: SsoConnection): string | null {
  if (connection.lastTestOutcome !== "PASSED") {
    return null;
  }
  return expiryThePassOutlasted(connection) !== null
    ? RECORDED_EXPIRY_IS_IN_DOUBT
    : VERDICT_MAY_PREDATE_THE_LAPSE;
}

/**
 * The credential warning, filtered to the one cause and the one tone this step draws. A secret
 * expiring inside its thirty-day window is a fact about the credential panel, not about whether a
 * sign-in works today, so drawing it here would put an amber chip on a step whose last test
 * genuinely passed. Only a secret that has already lapsed belongs beside this step's own verdict.
 *
 * The cause is checked as well as the tone. Every sentence drawn underneath the chip here is
 * about the client credential, so a metadata view that one day gained a `danger` tone would arrive
 * under prose that is not about it.
 */
function expiredSecretWarning(
  connection: SsoConnection,
  now: Date,
): CredentialWarningView | null {
  const warning = credentialWarningView(connection, now);
  return warning?.tone === "danger" && warning.cause === "secret"
    ? warning
    : null;
}

/**
 * The warning handed to the banner, with the failure claim taken out of its detail where this
 * step holds the evidence against it.
 *
 * `credentialWarningView` ends the expired detail with "Sign-in through this connection fails
 * until the secret is replaced." That is right on every surface that cannot see a test verdict,
 * which is every surface but this one: the connections list and the credential panel hold no
 * `lastTestAt` and must go on saying it. Here the verdict is three lines above the sentence, and
 * a pass stamped on or after the recorded date refutes it, so leaving it in put two adjacent
 * sentences in flat opposition on the one screen this step exists to make legible.
 *
 * What is substituted in is the half of the detail that is still true and still needed: the date,
 * which is the fact somebody has to go and correct. The sentence saying why sits under it,
 * unchanged.
 *
 * A substitution here rather than a branch in the domain module, deliberately. The module states
 * what is true of a connection; only this step knows what else is on screen beside it.
 */
function bannerWarning(
  connection: SsoConnection,
  warning: CredentialWarningView | null,
): CredentialWarningView | null {
  const outlasted = expiryThePassOutlasted(connection);
  if (warning === null || outlasted === null) {
    return warning;
  }
  return {
    ...warning,
    detail: `Expired ${formatSecretExpiryDate(outlasted)}.`,
  };
}

/**
 * Everything the sign-in test step says about a client secret that has already lapsed: the chip,
 * its detail, and the one sentence weighing it against the verdict recorded above.
 *
 * A sibling module rather than four helpers inside `TestStep`, the same way `ConnectFreshness` and
 * `ConnectHandback` sit beside `ConnectStep`. The step's own subject is a brokered round trip; the
 * lapse is a fact about the credential that the step happens to be the right place to weigh, and
 * keeping the two apart is what stops the step's file being mostly about something else.
 *
 * Reads the clock itself, as the surfaces either side of it do. The domain module takes `now` as
 * an argument so a test can hold the boundary still; this is the render site that supplies it.
 */
export function ExpiredSecretWarning({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const warning = bannerWarning(
    connection,
    expiredSecretWarning(connection, useNow()),
  );
  const note = warning === null ? null : lapseNote(connection);
  return (
    <>
      <CredentialWarningBanner warning={warning} />
      {note !== null && <p className="text-muted-foreground text-sm">{note}</p>}
    </>
  );
}
