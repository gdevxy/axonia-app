import { hasDirectory } from "@/cloud/features/sso/domain/graph-consent";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";

export type SectionId =
  | "domains"
  | "connect"
  | "credentials"
  | "directory"
  | "provider"
  | "continuity";

export interface ConnectionSection {
  id: SectionId;
  label: string;
}

/**
 * Provider first: the facts that identify a connection. Then what changes most on a return visit,
 * and Continuity last, which most connections never use and which is not a walk step.
 */
const ALL_SECTIONS: readonly ConnectionSection[] = [
  { id: "provider", label: "Provider" },
  { id: "domains", label: "Domains" },
  { id: "connect", label: "Connect" },
  { id: "credentials", label: "Credentials" },
  { id: "directory", label: "Directory access" },
  { id: "continuity", label: "Continuity" },
];

/** SAML has no credential to rotate; whether its metadata address still answers is in `connect`. */
function hasCredential(connection: SsoConnection): boolean {
  return connection.protocol === "OIDC";
}

/**
 * An inapplicable section is filtered out rather than opened on an empty card.
 *
 * Continuity needs a second connection to name, so the only organization that can declare one is an
 * organization that has two. A standing declaration keeps it whatever the count says: a predecessor
 * that was deleted leaves a window only this section can close.
 */
export function connectionSections(
  connection: SsoConnection,
  hasOtherConnections: boolean,
): readonly ConnectionSection[] {
  return ALL_SECTIONS.filter((section) => {
    switch (section.id) {
      case "directory":
        return hasDirectory(connection);
      case "credentials":
        return hasCredential(connection);
      case "continuity":
        return hasOtherConnections || connection.succession !== null;
      default:
        return true;
    }
  });
}
