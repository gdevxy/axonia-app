import { useState } from "react";

import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import type { SectionId } from "@/cloud/features/sso/domain/connection-sections";
import { connectionSections } from "@/cloud/features/sso/domain/connection-sections";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ConnectionSectionNav } from "@/cloud/features/sso/ui/ConnectionSectionNav";
import { ContinuitySection } from "@/cloud/features/sso/ui/ContinuitySection";
import { GraphConsentStrip } from "@/cloud/features/sso/ui/GraphConsentStrip";
import { ConnectPanels } from "@/cloud/features/sso/ui/steps/ConnectPanels";
import { CredentialsStep } from "@/cloud/features/sso/ui/steps/CredentialsStep";
import { DomainsBlock } from "@/cloud/features/sso/ui/steps/DomainsBlock";
import { MetadataUrlVerdict } from "@/cloud/features/sso/ui/steps/MetadataUrlVerdict";
import { ProviderStep } from "@/cloud/features/sso/ui/steps/ProviderStep";
import { formatStamp } from "@/cloud/features/sso/ui/steps/StepVerdict";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import { usePermissions } from "@/features/admin/api/use-permissions";

const NO_SIGN_IN_PROVED =
  "No sign-in has been proved through this connection yet.";

// Drawn like a step's own verdict rather than as the row strip it is elsewhere, so the one fact
// in this section reads the same way as every fact in the others.
const DIRECTORY_STRIP_CLASS = "bg-surface-sunken rounded-lg p-5";

/**
 * The fact a return visit is for, and the honest name for it.
 *
 * axonia observes one sign-in through a connection: the brokered test. Everyday sign-ins land at
 * Keycloak and are never counted here, so this says "proved" rather than claiming to know when
 * somebody last used the connection.
 */
function LastSignIn({ connection }: Readonly<{ connection: SsoConnection }>) {
  const provedAt =
    connection.lastTestOutcome === "PASSED" ? connection.lastTestAt : null;
  return (
    <p className="text-muted-foreground text-sm">
      {provedAt === null
        ? NO_SIGN_IN_PROVED
        : `Last proved sign-in ${formatStamp(provedAt)}`}
    </p>
  );
}

interface SectionBodyProps {
  id: SectionId;
  connection: SsoConnection;
}

function SectionBody({ id, connection }: Readonly<SectionBodyProps>) {
  const { can } = usePermissions();
  switch (id) {
    case "credentials":
      return <CredentialsStep connection={connection} />;
    case "domains":
      return (
        // `testsHere` is true, and this is the only surface where it is. A live connection has no
        // Test sign-in step to send anybody to, so the row that shows a newly added domain's reply
        // URL is also the row that proves it.
        <WizardStep title="Domains">
          <DomainsBlock connection={connection} testsHere />
        </WizardStep>
      );
    case "connect":
      return (
        // The walk's handover verdict is deliberately not drawn here: it answers how far the
        // setup got, and this connection is live, so the answer is "all the way" and saying it
        // again is noise. What can still change on its own is whether the metadata address
        // answers, and that verdict sits directly above the box that accepts a newer document,
        // which is the only thing anybody can do about it.
        <WizardStep title="Connect">
          <MetadataUrlVerdict connection={connection} />
          <ConnectPanels connection={connection} />
        </WizardStep>
      );
    case "directory":
      return (
        // No description. The strip under this heading already opens with a chip naming the state
        // and a sentence saying what it costs, so a sentence above it could only restate that in
        // more words - which is what the one removed here did.
        <WizardStep title="Directory access">
          <GraphConsentStrip
            connection={connection}
            canWrite={can("sso:write")}
            className={DIRECTORY_STRIP_CLASS}
          />
        </WizardStep>
      );
    case "provider":
      return <ProviderStep connection={connection} />;
    case "continuity":
      return <ContinuitySection connection={connection} />;
  }
}

/**
 * A live connection is sections rather than a stepper: reached directly instead of in order, with
 * no footer to advance. It opens on Provider, the facts that say which connection this is.
 */
export function ConnectionSummary({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const { data: connections } = useSsoConnections();
  const [selected, setSelected] = useState<SectionId>("provider");
  const hasOtherConnections = (connections ?? []).some(
    (candidate) => candidate.id !== connection.id,
  );

  return (
    <ConnectionSectionNav
      sections={connectionSections(connection, hasOtherConnections)}
      selected={selected}
      onSelect={setSelected}
      aside={<LastSignIn connection={connection} />}
    >
      <SectionBody id={selected} connection={connection} />
    </ConnectionSectionNav>
  );
}
