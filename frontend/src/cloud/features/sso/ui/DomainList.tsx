import type { ReactNode } from "react";

import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import {
  canVouchForDomain,
  isMicrosoftIssuedDomain,
} from "@/cloud/features/sso/domain/directory-proof";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { DomainRouteBody } from "@/cloud/features/sso/ui/DomainRouteBody";
import { DomainRow } from "@/cloud/features/sso/ui/DomainRow";

/**
 * Why the action is missing, stated where an administrator meets its absence.
 *
 * Only ever an OIDC connection that already declares a domain: the second one needs a registration
 * of its own, and creating that means copying the connection's stored client secret, which Keycloak
 * will not read back. Naming the credential is the whole of the explanation, and no workaround is
 * offered because the one available - a second connection - breaks the account linking that keeps a
 * member crossing between two domains one person.
 */
const NEEDS_ITS_CREDENTIALS =
  "A second domain on an OIDC connection needs the connection's credentials, so it cannot be added here yet.";

/** What the last check found, for the one row it was run on. */
export interface Notice {
  domain: string;
  message: string;
}

/**
 * The connection routing a domain right now, from the Organization's list, or undefined. Never the
 * connection being walked, whichever the list says.
 *
 * The list is the older of the two reads: the detail query refetches on its own, so between a
 * withdrawal and the list catching up it still names this connection as routing a domain the
 * fresher detail no longer does. Answering with it would print "Routes through" the very
 * connection the page is about, over the holder's route row, which is a page telling an
 * administrator to look somewhere they already are. Skipped, the row degrades to "Not routing
 * yet", which is what the detail says.
 */
function holderOf(
  domain: string,
  connections: readonly SsoConnection[],
  walked: SsoConnection,
): SsoConnection | undefined {
  return connections.find(
    (c) => c.id !== walked.id && c.routedDomains.includes(domain),
  );
}

/**
 * The connection actually routing a domain, by name, and null while none is.
 *
 * A bare "some connection routes it" would show the success chip for a domain another connection
 * holds, which inside a per-connection setup walk reads as "this connection is live for it". The
 * domain is then invisible to the connection being set up, and the reason is exactly the fact a
 * boolean threw away. A domain routed elsewhere is the case worth surfacing, not hiding.
 *
 * An empty name is treated as no name at all. `??` would let one through, and the row's sentence
 * would read that sign-in routes through “”. The write path floors the name at one character but
 * the read schema does not, so directly-written or legacy rows still reach this.
 */
function routedBy(holder: SsoConnection | undefined): string | null {
  const name = holder?.displayName;
  return name === undefined || name === "" ? null : name;
}

/**
 * The route row a connection holds for a domain, and null while it holds none.
 *
 * Read from `routes` alone. The backend derives `routedDomains` from `routes`, so the two cannot
 * disagree on the wire, and the test helper derives the same way, so they cannot disagree in a
 * fixture either. Consulting both here would make one fact answer twice.
 */
function routeOf(
  domain: string,
  connection: SsoConnection | undefined,
): ConnectionRoute | null {
  return connection?.routes.find((route) => route.domain === domain) ?? null;
}

interface DomainListProps {
  claims: readonly EmailDomainClaim[];
  connections: readonly SsoConnection[];
  /** The connection being walked: what it declares, what it routes, and where its tests are minted. */
  connection: SsoConnection;
  /** axonia's own entity ID, the root every route's endpoint hangs off, and null while unread. */
  entityId: string | null;
  /** Whether the connection can take another domain from here. See {@link NEEDS_ITS_CREDENTIALS}. */
  canTakeAnother: boolean;
  /**
   * The limit the connection being walked puts on the directory proof, as one sentence, and null
   * while it has merely not made the proof yet. Composed by the caller, which is the side holding
   * that connection, and handed to each row rather than stated once above the list: it is about one
   * domain, and it belongs beside that domain.
   */
  directoryProofLimit: string | null;
  canWrite: boolean;
  /**
   * Whether the sign-in test is offered on the rows here, or somewhere else on this page.
   *
   * Required, and deliberately not defaulted. The walk proves sign-ins on its own step, one row per
   * route, and the live summary proves them here; a default of true would quietly give the walk two
   * controls for one fact, which is the duplication the Test sign-in step was rebuilt to end, and no
   * gate can see it. A missing argument is a type error instead.
   */
  testsHere: boolean;
  isBusy: boolean;
  notice: Notice | null;
  onCheckDns: (domain: string) => void;
  onVerifyViaDirectory: (domain: string) => void;
  onRemove: (claim: EmailDomainClaim) => void;
  onDeclare: (domain: string) => void;
  onWithdraw: (domain: string) => void;
}

/**
 * Every domain the Organization claims or this connection declares, with the facts that hold for
 * the list as a whole stated above it rather than repeated on each row.
 *
 * The walked connection is read first for a route, and the Organization's list only for the other
 * connections in it: the detail query is the fresher of the two, and a domain routed here gets a
 * body of its own, with the address and the test, in place of a sentence naming this very page.
 */
export function DomainList({
  claims,
  connections,
  connection,
  entityId,
  canTakeAnother,
  directoryProofLimit,
  canWrite,
  testsHere,
  isBusy,
  notice,
  onCheckDns,
  onVerifyViaDirectory,
  onRemove,
  onDeclare,
  onWithdraw,
}: Readonly<DomainListProps>) {
  const writeHandlers = canWrite
    ? { onCheckDns, onVerifyViaDirectory, onRemove, onDeclare, onWithdraw }
    : {};

  function routeBodyFor(own: ConnectionRoute | null): ReactNode {
    if (own === null) return undefined;
    return (
      <DomainRouteBody
        connection={connection}
        route={own}
        entityId={entityId}
        canTest={canWrite && testsHere}
      />
    );
  }

  return (
    <>
      {canWrite && !canTakeAnother && (
        <p className="text-muted-foreground text-sm">{NEEDS_ITS_CREDENTIALS}</p>
      )}
      <ul className="flex flex-col gap-3">
        {claims.map((claim) => {
          const own = routeOf(claim.domain, connection);
          const holder = holderOf(claim.domain, connections, connection);
          return (
            <DomainRow
              key={claim.domain}
              claim={claim}
              routedBy={routedBy(holder)}
              route={own ?? routeOf(claim.domain, holder)}
              routeBody={routeBodyFor(own)}
              declaredHere={connection.emailDomains.includes(claim.domain)}
              canTakeAnother={canTakeAnother}
              canVouch={canVouchForDomain(claim.domain, connections)}
              canProveByDns={!isMicrosoftIssuedDomain(claim.domain)}
              directoryProofLimit={directoryProofLimit}
              isBusy={isBusy}
              notice={notice?.domain === claim.domain ? notice.message : null}
              {...writeHandlers}
            />
          );
        })}
      </ul>
    </>
  );
}
