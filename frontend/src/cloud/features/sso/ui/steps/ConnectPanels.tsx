import type { ReactNode } from "react";

import { useSpMetadata } from "@/cloud/features/sso/api/use-sso-connections";
import { idpCallbackUrl } from "@/cloud/features/sso/domain/idp-callback-url";
import {
  portalPath,
  samlAddressPath,
  samlDescriptorHint,
} from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { derivesItsMetadataUrl } from "@/cloud/features/sso/domain/sso-connection";
import { PortalPath } from "@/cloud/features/sso/ui/PortalPath";
import { MetadataHandback } from "@/cloud/features/sso/ui/steps/ConnectHandback";
import { DerivedMetadataPanel } from "@/cloud/features/sso/ui/steps/DerivedMetadataPanel";
import { CopyField } from "@/components/ui/CopyField";
import { usePermissions } from "@/features/admin/api/use-permissions";

/**
 * The two headings, as the two gestures the panels are made of.
 *
 * They used to describe the traffic instead of the work: "What the identity provider needs" and
 * "What comes back" are both a clause long, both need a beat of parsing, and neither says what to
 * do with the panel under it. Naming the gesture is shorter and settles the direction outright,
 * which is the one thing an administrator has to get right here.
 */
const COPY_OUT = "Copy into the identity provider";
const PASTE_BACK = "Paste from the identity provider";

/**
 * The same panel, on a connection that has nothing to paste: axonia built the address and reads it
 * itself, so the heading names what comes back rather than an act nobody performs.
 */
const READ_BACK = "What axonia reads back";

interface PanelProps {
  heading: string;
  children: ReactNode;
}

/**
 * An `h3`: the panels sit directly under the card's own `h2` now that the "Identity provider"
 * block that used to hold the `h3` is gone with the domains it grouped.
 */
function Panel({ heading, children }: Readonly<PanelProps>) {
  return (
    <section className="flex flex-col gap-3">
      <h3 className="text-foreground text-sm font-medium">{heading}</h3>
      {children}
    </section>
  );
}

interface AddressesProps {
  connection: SsoConnection;
  entityId: string;
  metadataUrl: string;
}

/**
 * Everything the customer's identity provider has to be told, and nothing it does not.
 *
 * The path to the console page comes first, above the values, because that is the order the work
 * happens in: an administrator finds the page, then fills it. It also replaces the per-field
 * hints that used to say where a value went, which repeated the panel heading in a different
 * order once per field.
 */
function Addresses({
  connection,
  entityId,
  metadataUrl,
}: Readonly<AddressesProps>) {
  const callback = idpCallbackUrl(entityId, connection.keycloakIdpAlias);
  if (connection.protocol === "OIDC") {
    const path = portalPath(connection.provider, connection.protocol);
    return (
      <>
        {path !== null && <PortalPath segments={path} />}
        <CopyField
          label="Redirect URI"
          value={callback}
          copyLabel="Copy the redirect URI"
        />
      </>
    );
  }
  const path = samlAddressPath(connection.provider);
  return (
    <>
      {path !== null && <PortalPath segments={path} />}
      <CopyField
        label="Entity ID (Identifier)"
        value={entityId}
        copyLabel="Copy the entity ID"
      />
      <CopyField
        label="ACS URL (Reply URL)"
        value={callback}
        copyLabel="Copy the ACS URL"
      />
      {/* Optional, and marked so. Entra has no box that takes this address at all - its blade
          reads typed fields or an uploaded file - so an unmarked third field beside two that are
          required sent an administrator looking for somewhere to paste it. */}
      <CopyField
        label="Service provider metadata"
        value={metadataUrl}
        copyLabel="Copy the service provider metadata address"
        hint={samlDescriptorHint(connection.provider)}
        optional
      />
    </>
  );
}

/**
 * The handover itself: what goes out to the identity provider, and what comes back.
 *
 * Its own module because it has two callers with different verdicts above it. The walk's Connect
 * step reports how far the setup got; the live summary's Connect section reports whether the
 * metadata address still answers. Neither of those is the handover, and the handover is identical
 * in both - which is exactly the shape jscpd cannot see at `minTokens: 50` and would have let
 * drift.
 *
 * Two columns, and below `md` they stack with the left one first. That order is the work's own
 * order: the addresses are registered at the identity provider before it has anything to hand
 * back, and reversing it on a phone would ask for the answer before the question.
 */
export function ConnectPanels({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const { can } = usePermissions();
  const { data: metadata } = useSpMetadata();

  const isOidc = connection.protocol === "OIDC";
  const derived = derivesItsMetadataUrl(
    connection.provider,
    connection.protocol,
  );

  return (
    // One column on OIDC, because OIDC has no handback: the addresses go out and the next thing
    // axonia learns about them comes from the sign-in test. SAML keeps two, since a document
    // really does come back and this is where it is pasted.
    <div
      className={
        isOidc
          ? "grid grid-cols-1 gap-6"
          : "grid grid-cols-1 gap-6 md:grid-cols-2"
      }
    >
      <Panel heading={COPY_OUT}>
        {metadata === undefined ? (
          <p className="text-muted-foreground text-sm">Loading addresses…</p>
        ) : (
          <Addresses
            connection={connection}
            entityId={metadata.entityId}
            metadataUrl={metadata.metadataUrl}
          />
        )}
      </Panel>
      {!isOidc && (
        <Panel heading={derived ? READ_BACK : PASTE_BACK}>
          {derived ? (
            <DerivedMetadataPanel connection={connection} />
          ) : (
            <MetadataHandback
              connection={connection}
              canWrite={can("sso:write")}
            />
          )}
        </Panel>
      )}
    </div>
  );
}
