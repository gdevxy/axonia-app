import { metadataHealthView } from "@/cloud/features/sso/domain/metadata-health";
import {
  formatSecretExpiryDate,
  hasLapsed,
} from "@/cloud/features/sso/domain/secret-state";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";

export interface CredentialWarningView {
  /**
   * `warning` for a cause that is not broken yet - there is still time to act before it is - and
   * `danger` for something that already is: a secret that has lapsed, or a metadata address that
   * answered once and stopped. Folding the two into one tone is how the early warning that exists
   * to be acted on before anything breaks gets read as no worse than a credential that already has.
   */
  tone: "warning" | "danger";
  /**
   * Which of the two watched facts drew this view, so a caller drawing only some of them can say
   * which it wants rather than inferring it from the tone. Both causes produce a `danger` tone
   * now, which is the case the note here used to describe as hypothetical: a step meaning "the
   * client secret has lapsed" that filtered on tone alone would draw a metadata chip under a
   * sentence about client secrets. `ExpiredSecretWarning` filters on this field for that reason.
   */
  cause: "secret" | "metadata";
  /** Stands alone, because a caller may draw the chip and nothing else. */
  label: string;
  /** Only where there is something the label does not already say. */
  detail?: string;
}

const WARNING_WINDOW_DAYS = 30;
const MS_PER_DAY = 24 * 60 * 60 * 1000;

const SECRET_EXPIRES_SOON_LABEL = "Secret expires soon";
const SECRET_EXPIRED_LABEL = "Secret expired";
/**
 * A dated OIDC secret inside its warning window or already past it, or null once there is
 * nothing to say.
 *
 * `now` arrives as an argument rather than being read here, so the boundary is something a test
 * can hold still instead of racing the real clock. Which side of that boundary a secret falls on
 * is {@link hasLapsed}'s answer rather than a second comparison written here: the window exists to
 * give whoever can rotate a secret time to act before it lapses, and the stored-secret sentence and
 * this chip have to agree about the moment that time runs out.
 */
function secretWarning(
  connection: SsoConnection,
  now: Date,
): CredentialWarningView | null {
  const expiresAt = connection.oidcSecretExpiresAt;
  if (connection.oidcSecretExpiry !== "DATED" || expiresAt === null) {
    return null;
  }
  const msUntilExpiry = new Date(expiresAt).getTime() - now.getTime();
  if (msUntilExpiry > WARNING_WINDOW_DAYS * MS_PER_DAY) {
    return null;
  }
  if (hasLapsed(expiresAt, now)) {
    return {
      tone: "danger",
      cause: "secret",
      label: SECRET_EXPIRED_LABEL,
      detail: `Expired ${formatSecretExpiryDate(expiresAt)}. Sign-in through this connection fails until the secret is replaced.`,
    };
  }
  return {
    tone: "warning",
    cause: "secret",
    label: SECRET_EXPIRES_SOON_LABEL,
    detail: `Expires ${formatSecretExpiryDate(expiresAt)}`,
  };
}

/**
 * A metadata address that is not answering, or null while it still does or nobody has asked.
 *
 * The verdict is {@link metadataHealthView}'s. This used to derive its own and got it wrong in the
 * one way that mattered: it said an address had "stopped answering" whenever `metadataReachable`
 * was false, including for a connection whose wizard was never finished, where nothing had ever
 * answered and so nothing had stopped.
 *
 * The chip carries no sentence of its own. Every surface drawing this shows the label beside other
 * chips, and the sentence underneath restated it; the one thing the label leaves out - that
 * sign-in keeps working on cached certificates - belongs where there is room for it, which is the
 * Connect step's verdict row rather than a row in a list.
 */
function metadataWarning(
  connection: SsoConnection,
): CredentialWarningView | null {
  const health = metadataHealthView(connection);
  if (health === null || health.tone === "success") {
    return null;
  }
  return {
    tone: health.tone === "danger" ? "danger" : "warning",
    cause: "metadata",
    label: health.label,
  };
}

/**
 * Whether this connection is drawing attention, and what to say about it - whether that is a
 * cause still ahead of it or one already broken.
 *
 * The two causes never arrive together in practice - a dated secret belongs to OIDC and a metadata
 * address to SAML - but nothing here relies on that; the secret is simply checked first.
 */
export function credentialWarningView(
  connection: SsoConnection,
  now: Date,
): CredentialWarningView | null {
  return secretWarning(connection, now) ?? metadataWarning(connection);
}
