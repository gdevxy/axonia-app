import type { ReactNode } from "react";

import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { routeOutcomeView } from "@/cloud/features/sso/domain/route-outcome";
import { RoutingAction } from "@/cloud/features/sso/ui/DomainClaimControls";
import { RowBody } from "@/cloud/features/sso/ui/DomainRowBody";
import { Button } from "@/components/ui/Button";
import { StatusChip, statusChipClass } from "@/components/ui/StatusChip";

interface DomainRowProps {
  claim: EmailDomainClaim;
  /**
   * The connection routing sign-in for this domain right now, by its display name, and null while
   * none is. Named rather than reduced to a boolean because the Organization can hold several
   * connections and only one of them routes a given domain: an administrator setting up a second
   * one has to be able to see that the first is the one holding it.
   *
   * Being proved does not imply being routed. A claim is proved the moment its check passes and
   * starts routing at the next connection write.
   */
  routedBy: string | null;
  /**
   * The route row of whichever connection routes this domain, and null while none does. It is
   * what the chip reads: a domain routes at an alias of its own, and only a sign-in through that
   * alias proves it, so "routing" is claimed here only once such a sign-in has passed.
   *
   * Required, and deliberately not defaulted, for the reason `canProveByDns` is: the default that
   * reads best, null, is the one that draws "Not routing yet" on a domain that routes.
   */
  route: ConnectionRoute | null;
  /**
   * What to draw under a domain this connection routes, in place of the sentence naming the holder,
   * which here would name this very page. The caller builds it because it carries a hook and a
   * ticket; the row only places it. Absent for a domain routed elsewhere or by nobody.
   */
  routeBody?: ReactNode;
  /**
   * Whether the Microsoft directory proof may be offered here. Computed by the caller, never
   * here: the route answers a bare unverified verdict for a domain it may not cover, which is
   * indistinguishable from a TXT record that has not spread yet.
   */
  canVouch: boolean;
  /**
   * False for a name in a zone Microsoft operates, where no TXT record can ever be published.
   *
   * Required, and deliberately not defaulted. A default of true fails open: a caller that
   * forgot it would draw a TXT record and a DNS check for a `*.onmicrosoft.com` name, which is
   * the unpublishable dead end this whole step exists to close, and no gate can see that. A
   * missing argument is a type error instead.
   */
  canProveByDns: boolean;
  /**
   * The limit the connection being walked puts on the directory proof, as one sentence, and null
   * while it has merely not made the proof yet. Composed by the caller, which is the side holding
   * that connection: what lifts the limit differs by connection, so a boolean here would leave the
   * row picking one sentence for three states.
   *
   * Required, and deliberately not defaulted, for a sharper version of {@link canProveByDns}'s
   * reason: the default that reads best, null, is the one that prints a categorical promise that a
   * passing sign-in test opens the directory proof. On a connection whose sign-in keys are not
   * Microsoft's nothing opens it until it is saved onto Microsoft's keys, so a caller that forgot
   * this argument would ship the exact sentence it exists to replace. A missing argument is a type
   * error instead.
   */
  directoryProofLimit: string | null;
  /**
   * Whether the connection being set up declares this domain. Declaring is what makes a proved
   * domain route: routing is the intersection of the two, and this is the half the connection owns.
   *
   * Required, and deliberately not defaulted, for the same reason {@link canProveByDns} is: a
   * default would draw one of the two actions on every row, and both of them write.
   */
  declaredHere: boolean;
  /** Whether the connection can take on another domain. See {@link RoutingAction}. */
  canTakeAnother: boolean;
  isBusy?: boolean;
  /** What the last check found, in the caller's words. */
  notice?: string | null;
  /** Each action is offered only when its handler is given, which is how a reader-only
   *  administrator gets a row that states facts and asks for nothing. */
  onCheckDns?: (domain: string) => void;
  onVerifyViaDirectory?: (domain: string) => void;
  onRemove?: (claim: EmailDomainClaim) => void;
  onDeclare?: (domain: string) => void;
  onWithdraw?: (domain: string) => void;
}

type ProofMethod = NonNullable<EmailDomainClaim["proofMethod"]>;

/**
 * Which proof carried the domain. The two are not interchangeable and the difference outlives the
 * check: a TXT record stands on the zone and nothing about a connection bears on it, while a
 * directory stamp is cleared the moment the connection that vouched is repointed or deleted. So
 * the method stays on the row, as a chip beside the status rather than as a sentence under it -
 * one fact, in the place the eye already reads the other one.
 */
const PROOF_CHIP: Record<ProofMethod, string> = {
  DNS_TXT: "DNS",
  MICROSOFT_DIRECTORY: "Microsoft",
};

/** Neutral, and drawn without the status dot: the method is a category, not a verdict, and a
 *  second dotted chip beside the first would read as a second state. */
function ProofChip({ method }: Readonly<{ method: ProofMethod | null }>) {
  if (method === null) {
    return null;
  }
  return (
    <span className={statusChipClass("neutral")}>{PROOF_CHIP[method]}</span>
  );
}

function ClaimStatus({
  isProved,
  route,
}: Readonly<{ isProved: boolean; route: ConnectionRoute | null }>) {
  if (!isProved) {
    return <StatusChip tone="warning" label="Not proved" />;
  }
  if (route === null) {
    return <StatusChip tone="warning" label="Not routing yet" />;
  }
  const chip = routeOutcomeView(route);
  return <StatusChip tone={chip.tone} label={chip.label} />;
}

interface RowActionsProps {
  claim: EmailDomainClaim;
  isProved: boolean;
  canVouch: boolean;
  canProveByDns: boolean;
  isBusy: boolean;
  onCheckDns: ((domain: string) => void) | undefined;
  onVerifyViaDirectory: ((domain: string) => void) | undefined;
  onRemove: ((claim: EmailDomainClaim) => void) | undefined;
}

function RowActions({
  claim,
  isProved,
  canVouch,
  canProveByDns,
  isBusy,
  onCheckDns,
  onVerifyViaDirectory,
  onRemove,
}: Readonly<RowActionsProps>) {
  const unproved = !isProved;
  return (
    <>
      {unproved && canProveByDns && onCheckDns !== undefined && (
        <Button
          variant="secondary"
          isDisabled={isBusy}
          onPress={() => onCheckDns(claim.domain)}
        >
          Check DNS
        </Button>
      )}
      {unproved && canVouch && onVerifyViaDirectory !== undefined && (
        <Button
          variant="secondary"
          isDisabled={isBusy}
          onPress={() => onVerifyViaDirectory(claim.domain)}
        >
          Verify through Microsoft
        </Button>
      )}
      {onRemove !== undefined && (
        <Button
          variant="ghost"
          isDisabled={isBusy}
          onPress={() => onRemove(claim)}
        >
          Remove
        </Button>
      )}
    </>
  );
}

/**
 * One claimed email domain: what it is, whether it is proved, how it was proved, which connection
 * routes sign-in for it, and how the sign-in through its own route last went.
 *
 * Purely presentational. Which proofs a domain may use is a rule the caller applies, because
 * getting it wrong is not a cosmetic mistake: the directory route answers a bare unverified
 * verdict for a domain it refuses, so an action offered where the backend will refuse renders a
 * refusal as a DNS check that has not propagated.
 */
export function DomainRow({
  claim,
  routedBy,
  route,
  routeBody,
  canVouch,
  canProveByDns,
  directoryProofLimit,
  declaredHere,
  canTakeAnother,
  isBusy = false,
  notice = null,
  onCheckDns,
  onVerifyViaDirectory,
  onRemove,
  onDeclare,
  onWithdraw,
}: Readonly<DomainRowProps>) {
  const isProved = claim.verifiedAt !== null;

  return (
    <li className="border-border flex flex-col gap-3 border-t py-4">
      {/* The domain has a line of its own below sm. Sharing one with the chip and the actions left
          it a few characters wide, and `break-all` then shredded the one string on this page that
          has to be transcribed character for character. */}
      <div className="flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:items-center sm:gap-3">
        <span className="min-w-0 font-mono text-sm break-words sm:flex-1">
          {claim.domain}
        </span>
        <div className="flex flex-wrap items-center gap-3">
          <ClaimStatus isProved={isProved} route={route} />
          <ProofChip method={claim.proofMethod} />
          <RoutingAction
            domain={claim.domain}
            isProved={isProved}
            declaredHere={declaredHere}
            canTakeAnother={canTakeAnother}
            isBusy={isBusy}
            onDeclare={onDeclare}
            onWithdraw={onWithdraw}
          />
          <RowActions
            claim={claim}
            isProved={isProved}
            canVouch={canVouch}
            canProveByDns={canProveByDns}
            isBusy={isBusy}
            onCheckDns={onCheckDns}
            onVerifyViaDirectory={onVerifyViaDirectory}
            onRemove={onRemove}
          />
        </div>
      </div>
      <RowBody
        claim={claim}
        routedBy={routedBy}
        routeBody={routeBody}
        isProved={isProved}
        canProveByDns={canProveByDns}
        canVouch={canVouch}
        directoryProofLimit={directoryProofLimit}
      />
      {notice !== null && (
        <p role="status" className="text-muted-foreground text-sm">
          {notice}
        </p>
      )}
    </li>
  );
}
