import { acceptsPastedMetadata } from "@/cloud/features/sso/domain/metadata-health";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { MetadataHandback } from "@/cloud/features/sso/ui/steps/ConnectHandback";
import { MetadataUrlVerdict } from "@/cloud/features/sso/ui/steps/MetadataUrlVerdict";
import { CopyField } from "@/components/ui/CopyField";
import { usePermissions } from "@/features/admin/api/use-permissions";

const NOT_BUILT_YET =
  "The metadata address is built once the directory ID and the application ID are both on the connection.";

const KEYCLOAK_RE_READS =
  "Re-read on its own schedule, so a rolled signing certificate keeps working with nothing to do here.";

const FALLBACK_HEADING = "Paste the document instead";

/**
 * Why the box is offered, and what taking it costs, in the two sentences an administrator needs
 * before deciding.
 *
 * The cost is real and outlives the setup: a pasted document is stored as `PASTED_CERTIFICATE`,
 * which `forecloseDirectoryProof` reads to close the Microsoft directory proof for every domain on
 * the connection, and the certificate stops following the provider's rollover.
 */
const WHY_THE_FALLBACK =
  "Nothing can be brokered from an address that has never answered, so a pasted document is the way through.";

const WHAT_IT_COSTS =
  "The signing certificate is then frozen at the document that was pasted, and no domain on this connection can be proved through the Microsoft directory until the address answers and the connection is saved again.";

/**
 * The right-hand half of the Connect step on a connection whose metadata address axonia derives.
 *
 * It exists because the paste box that used to stand here could not work on most of these
 * connections: `SamlMetadataUrlSource.resolvedInto` resolves the document as
 * `document.orElse(config.samlMetadataXml())`, so wherever the derived address answers, a paste is
 * parsed, previewed, accepted, reported successful, and discarded. `NewConnectionDialog` already
 * declines to offer the box for the same providers, and records why: a pasted document is frozen at
 * the moment it was pasted, while a derived address is re-read.
 *
 * So the address itself and what asking it found are what this panel leads with, and there is no
 * re-check control: `LiveConnectionGuard.requireSomethingToBrokerFrom` refuses a write carrying no
 * document on a connection that is signing people in, which is exactly what an empty re-check save
 * is, and the daily SSO watch asks again on its own.
 *
 * The box comes back for the one state where a paste is not discarded, and there it is the only way
 * out: an address that has never once answered leaves `isSamlDraft` true, and a DRAFT brokers
 * nobody. {@link acceptsPastedMetadata} owns that condition, mirroring the backend rule rather than
 * guessing at it.
 */
export function DerivedMetadataPanel({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const { can } = usePermissions();

  return (
    <>
      {connection.samlMetadataUrl === null ? (
        <p className="text-muted-foreground text-sm">{NOT_BUILT_YET}</p>
      ) : (
        <>
          <CopyField
            label="Federation metadata address"
            value={connection.samlMetadataUrl}
            copyLabel="Copy the federation metadata address"
            hint={KEYCLOAK_RE_READS}
          />
          <MetadataUrlVerdict connection={connection} />
        </>
      )}
      {acceptsPastedMetadata(connection) && (
        <section className="border-border flex flex-col gap-3 border-t pt-4">
          <h4 className="text-foreground text-sm font-medium">
            {FALLBACK_HEADING}
          </h4>
          <p className="text-muted-foreground text-sm">{WHY_THE_FALLBACK}</p>
          <p className="text-muted-foreground text-sm">{WHAT_IT_COSTS}</p>
          <MetadataHandback
            connection={connection}
            canWrite={can("sso:write")}
          />
        </section>
      )}
    </>
  );
}
