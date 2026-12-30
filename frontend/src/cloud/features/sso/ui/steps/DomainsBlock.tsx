import { useState } from "react";

import {
  useEmailDomainClaims,
  useVerifyEmailDomain,
} from "@/cloud/features/sso/api/use-email-domain-claims";
import {
  useSpMetadata,
  useSsoConnections,
} from "@/cloud/features/sso/api/use-sso-connections";
import { useUpdateConnectionDetails } from "@/cloud/features/sso/api/use-sso-mutations";
import { useVerifyDomainViaDirectory } from "@/cloud/features/sso/api/use-verify-domain-via-directory";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { withDeclaredButUnclaimed } from "@/cloud/features/sso/domain/declared-domains";
import {
  forecloseDirectoryProof,
  pastedRootLimit,
} from "@/cloud/features/sso/domain/directory-proof";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import type {
  SpMetadata,
  SsoConnection,
} from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import {
  AddDomainForm,
  RemoveDomainDialog,
} from "@/cloud/features/sso/ui/DomainClaimControls";
import type { Notice } from "@/cloud/features/sso/ui/DomainList";
import { DomainList } from "@/cloud/features/sso/ui/DomainList";
import { usePermissions } from "@/features/admin/api/use-permissions";

/**
 * What a DNS check that did not pass actually found, which is not the same as what it used to say.
 *
 * "The record is not visible yet. DNS can take a few minutes to spread." asserted a cause the check
 * never established. A record published under the wrong name resolves immediately and answers this
 * route exactly as an absent one does, so that sentence sent an administrator to wait on
 * propagation for a record that was already live at a name nothing queries. Naming what was
 * queried turns the commonest mistake into a mismatch anybody can see.
 */
function noRecordAt(recordName: string): string {
  return recordName === ""
    ? "No TXT record found for this domain."
    : `No TXT record at ${recordName}.`;
}

/**
 * The refusal a directory proof answers with, and the one sentence in this block that must never
 * mention DNS. The route answers a bare unverified verdict either way, so a refusal reaching the
 * DNS wording above would tell an administrator to wait for a record that will never appear.
 */
const DIRECTORY_DID_NOT_VOUCH =
  "Microsoft does not place this domain in a directory this Organization has proved.";

/**
 * Whether this connection can take another domain from here.
 *
 * The first declared domain takes the connection's own registration, which exists, so a connection
 * declaring nothing can always take one. Every later domain needs a registration of its own, and
 * the credential-less write creates it by copying the connection's existing one.
 *
 * That copy works for SAML and cannot work for OIDC. Keycloak answers a mask rather than the stored
 * client secret and restores the real value only when the mask is written back to the same
 * registration, so a copy would carry the mask into the new one and store it as the credential:
 * every sign-in routed there would fail while the console called the route healthy. SAML carries no
 * masked key at all. `KeycloakProviderReroute` is the authority and refuses on the mask itself
 * rather than on the protocol; this reads the protocol because it is what the console can see.
 */
function canTakeAnother(connection: SsoConnection): boolean {
  return connection.protocol === "SAML" || connection.emailDomains.length === 0;
}

/**
 * The limit this connection puts on the directory proof, and null while a passing sign-in test
 * would still open it. Composed here rather than in the row, so the row stays a component that
 * prints a sentence rather than one that knows which connections can prove a directory.
 */
function directoryProofLimitOf(connection: SsoConnection): string | null {
  return forecloseDirectoryProof(connection)
    ? pastedRootLimit(connection)
    : null;
}

/** Its own function rather than an inline `?.`/`??`, which would push the block past the complexity cap. */
function entityIdOf(metadata: SpMetadata | undefined): string | null {
  return metadata?.entityId ?? null;
}

/**
 * The declaration half of routing, written through the one route that carries no credential.
 *
 * Proving a domain and declaring it on a connection are two different acts by two different owners:
 * a claim belongs to the Organization, and the declaration belongs to the connection. Routing is
 * their intersection, so a block that only ever proved could never make anything route - which is
 * exactly what shipped before this.
 */
function useDeclaredDomains(connection: SsoConnection) {
  const write = useUpdateConnectionDetails();
  const [error, setError] = useState<string | null>(null);

  /** The whole write, every time: this route replaces a connection's details rather than patching
   *  them, so the display name travels with every change to the domains. */
  const detailsWith = (domains: string[]) => ({
    id: connection.id,
    body: { displayName: connection.displayName, emailDomains: domains },
  });

  const without = (domain: string) =>
    connection.emailDomains.filter((held) => held !== domain);

  function declare(domains: string[]) {
    setError(null);
    write.mutate(detailsWith(domains), {
      onError: (e) =>
        setError(messageOf(e, "The domain could not be routed here.")),
    });
  }

  return {
    declared: connection.emailDomains,
    canTakeAnother: canTakeAnother(connection),
    isPending: write.isPending,
    error,
    add: (domain: string) => declare([...connection.emailDomains, domain]),
    remove: (domain: string) => declare(without(domain)),
    /**
     * The same write as {@link remove}, reporting to its caller instead of to this block. The
     * removal dialog runs it before giving up the claim and has to show both failures in the
     * modal, because the card behind one is inert to assistive technology.
     */
    undeclare: (
      domain: string,
      handlers: { onSuccess: () => void; onError: (error: unknown) => void },
    ) => write.mutate(detailsWith(without(domain)), handlers),
  };
}

/**
 * Proving the email domains a connection routes, by either path, and declaring them on it.
 *
 * Drawn by the walk's Domains step and by the summary's Domains section alike; it carries no card
 * and no footer of its own, so the one `WizardStep` above it decides both.
 *
 * The claims and the connections are both read Organization-wide rather than off the connection
 * being set up, because that is what the backend decides on: a claim belongs to the Organization,
 * and any of its connections that proved the directory Microsoft names can vouch for a domain.
 */
interface DomainsBlockProps {
  connection: SsoConnection;
  /**
   * Whether the sign-in test belongs on these rows. See {@link DomainList}'s own prop: false in the
   * walk, which proves sign-ins on the step after this one, and true in the live summary, where
   * this block is the only place a second domain can be proved at all.
   */
  testsHere: boolean;
}

export function DomainsBlock({
  connection,
  testsHere,
}: Readonly<DomainsBlockProps>) {
  const { data: claimData, isPending } = useEmailDomainClaims();
  const { data: connectionData } = useSsoConnections();
  const { data: metadata } = useSpMetadata();
  const { can } = usePermissions();
  const checkDns = useVerifyEmailDomain();
  const askDirectory = useVerifyDomainViaDirectory();

  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  const [removeTarget, setRemoveTarget] = useState<EmailDomainClaim | null>(
    null,
  );

  const declaration = useDeclaredDomains(connection);

  const claims = withDeclaredButUnclaimed(
    claimData ?? [],
    connection.emailDomains,
  );
  /** The name the check queried, for the refusal to name. Empty for a synthesised row, which
   *  {@link noRecordAt} answers without one. */
  const recordNameOf = (domain: string) =>
    claims.find((held) => held.domain === domain)?.recordName ?? "";

  const connections = connectionData ?? [];
  const canWrite = can("sso:write");
  const isBusy =
    checkDns.isPending || askDirectory.isPending || declaration.isPending;

  /**
   * A domain proved from inside a connection's own card is declared on that connection too.
   *
   * A proof and a declaration are different records with different owners. The claim belongs to the
   * Organization, and only a declaration says which of its connections answers for the domain, which
   * is what lets a domain move between connections without being proved again. So nothing can infer
   * one from the other in general, and the row's own action stays where it is for every domain proved
   * somewhere else.
   *
   * Inside this block there is nothing left to infer. The check was run against the connection being
   * set up, so the connection meant is the one on screen, and asking for a second click to say so
   * again buys nothing. The rare case it costs, a domain proved here and intended for a connection
   * that does not exist yet, is one "stop routing here" away, and that withdraws the declaration
   * while leaving the proof intact.
   *
   * Silent when the connection cannot take another domain, which is the OIDC case
   * {@link canTakeAnother} explains: the write would be refused, and a refusal nobody asked for is a
   * worse answer than the sentence already standing above the list.
   */
  function declareOnceProved(domain: string): void {
    if (!declaration.canTakeAnother || declaration.declared.includes(domain)) {
      return;
    }
    declaration.add(domain);
  }

  function run(
    mutation: typeof checkDns,
    domain: string,
    refusal: string,
  ): void {
    setError(null);
    setNotice(null);
    mutation.mutate(domain, {
      onSuccess: (result) => {
        if (result.verified) {
          declareOnceProved(domain);
          return;
        }
        setNotice({ domain, message: refusal });
      },
      onError: (e) => setError(messageOf(e, "The check could not be run.")),
    });
  }

  return (
    <div className="flex flex-col gap-4">
      {canWrite && <AddDomainForm />}
      <ErrorLine message={error} />
      <ErrorLine message={declaration.error} />
      {isPending && (
        <p className="text-muted-foreground text-sm">Loading domains…</p>
      )}
      {!isPending && claims.length === 0 && (
        <p className="text-muted-foreground text-sm">
          No domain is claimed yet.
        </p>
      )}
      <DomainList
        claims={claims}
        connections={connections}
        connection={connection}
        entityId={entityIdOf(metadata)}
        canTakeAnother={declaration.canTakeAnother}
        directoryProofLimit={directoryProofLimitOf(connection)}
        canWrite={canWrite}
        testsHere={testsHere}
        isBusy={isBusy}
        notice={notice}
        onCheckDns={(domain) =>
          run(checkDns, domain, noRecordAt(recordNameOf(domain)))
        }
        onVerifyViaDirectory={(domain) =>
          run(askDirectory, domain, DIRECTORY_DID_NOT_VOUCH)
        }
        onRemove={setRemoveTarget}
        onDeclare={declaration.add}
        onWithdraw={declaration.remove}
      />
      <RemoveDomainDialog
        claim={removeTarget}
        declaredHere={
          removeTarget !== null &&
          declaration.declared.includes(removeTarget.domain)
        }
        onUndeclare={declaration.undeclare}
        onOpenChange={(open) => {
          if (!open) setRemoveTarget(null);
        }}
      />
    </div>
  );
}
