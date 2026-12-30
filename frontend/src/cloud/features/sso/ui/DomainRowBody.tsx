import type { ReactNode } from "react";

import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { CopyField } from "@/components/ui/CopyField";

const MICROSOFT_ZONE =
  "Microsoft operates this zone and publishes no record on request, so DNS cannot prove this domain.";

/**
 * What would open the directory proof, for the connection where something still can.
 *
 * Printed only where the walk can still reach the proof: an Entra connection on Microsoft's keys
 * that has not passed a sign-in test yet. On a connection whose keys are not Microsoft's the
 * caller's own sentence is printed instead, which is why this is chosen against
 * {@link RowBodyProps.directoryProofLimit} rather than printed unconditionally. It used to be
 * printed unconditionally, and that put the one false sentence on the page last, and closest to the
 * domain it was about.
 */
const DIRECTORY_LOCKED =
  "A sign-in test that passes through the Microsoft connection naming this directory opens the other proof.";

/**
 * Names the connection holding the domain, so one held by another connection reads as such. The
 * only fact on a proved row a chip cannot carry, which is why it is the only sentence left here.
 */
function routedThrough(connectionName: string): string {
  return `Routes through “${connectionName}”.`;
}

/**
 * A proved domain routed elsewhere states one thing at most: which connection routes it. The chips
 * beside it already say that it is proved, by what, and how the holder's sign-in went; a domain
 * routed here gets its own body instead, with the address and the test.
 */
function ProvedBody({ routedBy }: Readonly<{ routedBy: string | null }>) {
  if (routedBy === null) {
    return null;
  }
  return (
    <p className="text-muted-foreground text-sm">{routedThrough(routedBy)}</p>
  );
}

/**
 * The host label a zone editor takes when its name field is relative to the zone.
 *
 * Derived from the two values the backend already sends rather than added to the payload: the
 * record name is the claimed domain with a fixed prefix, so the prefix is exactly what is left
 * once the domain comes off. The guard is not defensive dressing - a synthesised row for a
 * domain nothing claimed carries an empty record name, and slicing that against a suffix it
 * does not end with would silently produce the whole string back.
 */
function hostLabelOf(claim: EmailDomainClaim): string {
  const suffix = `.${claim.domain}`;
  return claim.recordName.endsWith(suffix)
    ? claim.recordName.slice(0, -suffix.length)
    : claim.recordName;
}

/**
 * The record to publish, in both of the shapes a zone editor asks for.
 *
 * Both are copyable, and that is the whole point rather than a convenience. A provider whose name
 * field is relative to the zone takes the host alone; pasting the full name into it appends the
 * zone a second time, and the record then resolves perfectly at a name nothing ever queries.
 * Neither form can be told from the other without knowing the rule.
 */
function DnsRecord({ claim }: Readonly<{ claim: EmailDomainClaim }>) {
  return (
    <div className="flex flex-col gap-2">
      <span className="text-muted-foreground text-sm">TXT record</span>
      <CopyField
        label="Host"
        value={hostLabelOf(claim)}
        copyLabel={`Copy the record host for ${claim.domain}`}
        hint="For a zone editor whose name field is relative."
      />
      <CopyField
        label="Full name"
        value={claim.recordName}
        copyLabel={`Copy the record name for ${claim.domain}`}
      />
      <CopyField
        label="Value"
        value={claim.recordValue}
        copyLabel={`Copy the record value for ${claim.domain}`}
      />
    </div>
  );
}

/**
 * A name in Microsoft's own zone that nothing has proved: why DNS cannot reach it, and then the
 * one sentence that has to be true of the connection actually being walked.
 *
 * The second sentence is a choice, not a constant, and getting it wrong is the defect this
 * component was carrying. Both readings say the directory proof is shut; only one of them says
 * anything opens it again. Promising a passing sign-in test to an administrator on a SAML
 * connection promises work that changes nothing, and it read as the last and nearest word on a
 * domain with no route left at all.
 */
function MicrosoftZoneNote({
  canVouch,
  directoryProofLimit,
}: Readonly<{ canVouch: boolean; directoryProofLimit: string | null }>) {
  return (
    <div className="flex flex-col gap-1">
      <p className="text-muted-foreground text-sm">{MICROSOFT_ZONE}</p>
      {!canVouch && (
        <p className="text-muted-foreground text-sm">
          {directoryProofLimit ?? DIRECTORY_LOCKED}
        </p>
      )}
    </div>
  );
}

interface RowBodyProps {
  claim: EmailDomainClaim;
  routedBy: string | null;
  /** The body a domain routed by this connection gets instead of a sentence naming the holder. */
  routeBody: ReactNode;
  isProved: boolean;
  canProveByDns: boolean;
  canVouch: boolean;
  /**
   * The limit the connection being walked puts on the directory proof, in the caller's own words,
   * and null while a passing sign-in test would still open it. See {@link DIRECTORY_LOCKED}.
   */
  directoryProofLimit: string | null;
}

/** Exactly one of the three, and never a record beside a proof that has already landed. */
export function RowBody({
  claim,
  routedBy,
  routeBody,
  isProved,
  canProveByDns,
  canVouch,
  directoryProofLimit,
}: Readonly<RowBodyProps>) {
  if (isProved) {
    // The fragment is not decoration: every other branch here returns an element, and a bare
    // `ReactNode` among them is a second return type this file's lint rules refuse.
    return routeBody === undefined ? (
      <ProvedBody routedBy={routedBy} />
    ) : (
      <>{routeBody}</>
    );
  }
  if (canProveByDns) {
    return <DnsRecord claim={claim} />;
  }
  return (
    <MicrosoftZoneNote
      canVouch={canVouch}
      directoryProofLimit={directoryProofLimit}
    />
  );
}
