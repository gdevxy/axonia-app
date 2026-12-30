import type {
  SsoConnection,
  SsoProtocol,
} from "@/cloud/features/sso/domain/sso-connection";
import { federatesMicrosoftDirectory } from "@/cloud/features/sso/domain/sso-connection";
import type { StatusTone } from "@/components/ui/StatusChip";

export type IssuerVerdict =
  "unchecked" | "uncheckable" | "answered" | "refused";

export interface IssuerVerdictView {
  tone: StatusTone;
  label: string;
  /**
   * Omitted wherever the label already says the whole thing.
   *
   * Present on the two failing verdicts and on the one that names work still to do, because a
   * label that reports a problem without a remedy sends an administrator looking for the remedy
   * somewhere else. A succeeding verdict carries none: "Saved" and "Validated" are the sentence.
   */
  detail?: string;
}

/**
 * The three answers `issuerReachable` can carry, kept three.
 *
 * Never checked is not a failure. Every connection that predates this check carries null and has
 * simply never been asked, and drawing that as a refusal would report a connection routing people
 * today as broken. The backend keeps the value boxed for exactly this reason, so collapsing it
 * here would undo that on the one screen it was collapsed for.
 *
 * The wording splits by protocol because the check does. OIDC leaves the process and fetches the
 * provider's own discovery document, requiring the issuer it declares to match the one typed.
 * SAML asks nothing of the network: there is no discovery document to fetch, so what stands in
 * for it is the metadata the customer already handed over, parsed to a sign-in destination and a
 * signing certificate.
 */
const VERDICT_VIEW: Record<
  SsoProtocol,
  Record<IssuerVerdict, IssuerVerdictView>
> = {
  OIDC: {
    unchecked: { tone: "neutral", label: "Not checked yet" },
    uncheckable: {
      tone: "neutral",
      label: "Nothing to check yet",
      detail: "No issuer recorded. Saving the credentials records it.",
    },
    answered: { tone: "neutral", label: "Saved" },
    refused: {
      tone: "danger",
      label: "Issuer unreachable",
      detail: "Nothing usable answered at this issuer. Often a typo.",
    },
  },
  SAML: {
    unchecked: { tone: "neutral", label: "Not checked yet" },
    uncheckable: {
      tone: "neutral",
      label: "No metadata yet",
      detail: "Added at the Connect step.",
    },
    answered: { tone: "success", label: "Metadata parsed" },
    refused: {
      tone: "danger",
      label: "No metadata yet",
      detail: "No metadata for a sign-in to reach. Added at the Connect step.",
    },
  },
};

/**
 * What an OIDC connection's stored credentials are worth, once something has actually used them.
 *
 * The check this step runs fetches the provider's discovery document and compares the issuer it
 * declares against the one stored. It never presents the client ID or secret to anything, so
 * "answered" says nothing about whether they work - which is why it reads `Saved` rather than
 * anything greener. The sign-in test is the only thing in the product that exchanges a real
 * authorization code, so a passing one is the first evidence the credentials are good, and this
 * is the verdict that reads it.
 *
 * There is deliberately no `Invalid` and no `Expired`. Nothing in the schema can tell a wrong
 * secret from a person pressing Cancel at the provider. The connection does hold a secret expiry
 * now, and the panel below states it in words, but a stored date is something an administrator
 * asserted about a credential rather than anything this check established, so it stays a fact
 * stated beside the secret rather than a verdict about the connection. Inventing either state here
 * is the exact defect roadmap 0075 existed to remove.
 */
const VALIDATED: IssuerVerdictView = { tone: "success", label: "Validated" };

/**
 * The one verdict whose OIDC wording stopped being true once axonia derived the issuer itself.
 *
 * "A typo in the issuer is the common cause" named a mistake a Microsoft-directory connection can
 * no longer make: nobody types its issuer, so a refusal here is a fact about the directory rather
 * than about a string. Microsoft answers `AADSTS90002 Tenant not found` for a directory that does
 * not exist, which is what this check would have seen, so the honest sentence names that instead.
 */
const MICROSOFT_DIRECTORY_REFUSED: IssuerVerdictView = {
  tone: "danger",
  label: "Issuer unreachable",
  detail:
    "Microsoft answered nothing usable. Likely a directory ID that names no directory.",
};

/**
 * Never checked and could not be checked are different sentences.
 *
 * The backend already keeps them apart - `ConnectionIssuerCheck.Verdict.NOT_CHECKABLE` leaves the
 * stored value alone rather than writing false - but the console had one neutral verdict for both,
 * so a connection with nothing to check reported that the check "has simply never been run"
 * immediately after somebody ran it, and the button appeared to do nothing at all.
 *
 * The console cannot see the verdict, only its result, so the second case is recognised the same
 * way the backend produces it: a row that records nowhere to ask.
 */
export function issuerVerdict(
  reachable: boolean | null,
  hasSomethingToCheck = true,
): IssuerVerdict {
  if (reachable === null) {
    return hasSomethingToCheck ? "unchecked" : "uncheckable";
  }
  return reachable ? "answered" : "refused";
}

/**
 * A connection whose issuer check can run at all: one that has been asked before, or a SAML
 * connection holding metadata. An OIDC row written before the issuer was recorded has neither, and
 * a fresh SAML draft is the same shape.
 */
function hasSomethingToCheck(connection: SsoConnection): boolean {
  return connection.issuerCheckedAt !== null || connection.callbackHandedOver;
}

export function issuerVerdictView(
  connection: SsoConnection,
): IssuerVerdictView {
  const verdict = issuerVerdict(
    connection.issuerReachable,
    hasSomethingToCheck(connection),
  );
  if (
    verdict === "refused" &&
    federatesMicrosoftDirectory(connection.provider)
  ) {
    return MICROSOFT_DIRECTORY_REFUSED;
  }
  if (
    verdict === "answered" &&
    connection.protocol === "OIDC" &&
    connection.lastTestOutcome === "PASSED"
  ) {
    return VALIDATED;
  }
  return VERDICT_VIEW[connection.protocol][verdict];
}
