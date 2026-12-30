import { whyTheKeysAreNotMicrosofts } from "@/cloud/features/sso/domain/directory-proof";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import {
  federatesMicrosoftDirectory,
  restsOnMicrosoftsKeys,
} from "@/cloud/features/sso/domain/sso-connection";
import type { StatusTone } from "@/components/ui/StatusChip";
import { relativeTime } from "@/lib/period";

export interface GraphConsentView {
  tone: StatusTone;
  label: string;
  message: string | null;
  showsGrantAction: boolean;
}

const ABSENT: GraphConsentView = {
  tone: "warning",
  label: "Consent needed",
  message: "Groups and avatars are off. Sign-in still works.",
  showsGrantAction: true,
};

const PHOTO_PERMISSION = "ProfilePhoto.Read.All";
const GROUP_PERMISSION = "GroupMember.Read.All";

const PHOTO_ONLY_MESSAGE =
  "Avatars are off. Consent again to add ProfilePhoto.Read.All.";
const GROUP_ONLY_MESSAGE =
  "Groups are not syncing. Consent again to add GroupMember.Read.All.";
const BOTH_MISSING_MESSAGE =
  "Groups and avatars are off. Consent again to add the missing permissions.";

function incompleteMessage(detail: string | null): string {
  if (detail === null) return BOTH_MISSING_MESSAGE;
  const missingPhoto = detail.includes(PHOTO_PERMISSION);
  const missingGroup = detail.includes(GROUP_PERMISSION);
  if (missingPhoto && !missingGroup) return PHOTO_ONLY_MESSAGE;
  if (missingGroup && !missingPhoto) return GROUP_ONLY_MESSAGE;
  return BOTH_MISSING_MESSAGE;
}

function incompleteView(detail: string | null): GraphConsentView {
  return {
    tone: "warning",
    label: "Permissions missing",
    message: incompleteMessage(detail),
    showsGrantAction: true,
  };
}

function grantedView(checkedAt: string | null, now: Date): GraphConsentView {
  const when =
    checkedAt === null ? null : `Checked ${relativeTime(checkedAt, now)}.`;
  return {
    tone: "success",
    label: "Graph consent granted",
    message: when,
    showsGrantAction: false,
  };
}

function unknownView(checkedAt: string | null): GraphConsentView {
  if (checkedAt === null) {
    return {
      tone: "neutral",
      label: "Graph consent not checked",
      message: null,
      showsGrantAction: false,
    };
  }
  return {
    tone: "neutral",
    label: "Graph consent check failed",
    message: "Could not reach Microsoft to check. Try again in a moment.",
    showsGrantAction: false,
  };
}

const UNRECORDED_ROOT_CAUSE =
  "Which keys sign-ins are validated against was not recorded.";
const PASTED_CERTIFICATE_CAUSE =
  "Sign-in keys come from a pasted certificate, so the directory cannot be confirmed.";

/**
 * Why this connection's keys are not Microsoft's, and then what would change that. The cause is the strip's own, since
 * a row that never recorded a root is not the same state as one recorded on a pasted certificate; the remedy is shared
 * with the domain row through {@link whyTheKeysAreNotMicrosofts}, so both places name the same next step.
 */
function unconfirmedKeysMessage(connection: SsoConnection): string {
  const cause =
    connection.samlTrustRoot === null
      ? UNRECORDED_ROOT_CAUSE
      : PASTED_CERTIFICATE_CAUSE;
  return `${cause} ${whyTheKeysAreNotMicrosofts(connection)}`;
}

/**
 * A directory nobody has shown this Organization owns is never read, so consent was never checked and reporting
 * anything about it would be an invention. What replaces it is the reason. A connection on Microsoft's keys, OIDC or
 * SAML on the derived descriptor address, is waiting for a first sign-in. Any other Entra SAML connection is waiting
 * for nothing: the directory id its assertions carry is the administrator's own word, and `EntraTenantProof` refuses
 * it, so the sentence names what changes that. See `restsOnMicrosoftsKeys`.
 *
 * Only reached for a connection that federates a Microsoft directory: {@link graphConsentView} answers null through
 * {@link hasDirectory} before anything here runs.
 */
function unprovedView(connection: SsoConnection): GraphConsentView {
  if (!restsOnMicrosoftsKeys(connection)) {
    return {
      tone: "neutral",
      label: "Groups and avatars off",
      message: unconfirmedKeysMessage(connection),
      showsGrantAction: false,
    };
  }
  return {
    tone: "neutral",
    label: "Directory not confirmed yet",
    message:
      "Groups and avatars stay off until somebody signs in through this connection.",
    showsGrantAction: false,
  };
}

/**
 * Whether axonia reads a directory for this connection at all.
 *
 * Microsoft Graph is the only directory it reads, so every other provider has no directory state
 * to report and {@link graphConsentView} answers null for exactly these connections. Exported so
 * the console's Directory access section is decided by this one rule rather than by a second copy
 * of it that can drift the day a third provider arrives.
 */
export function hasDirectory(connection: SsoConnection): boolean {
  return federatesMicrosoftDirectory(connection.provider);
}

export function graphConsentView(
  connection: SsoConnection,
  now: Date,
): GraphConsentView | null {
  if (!hasDirectory(connection)) return null;
  // Ahead of the consent verdict, because an unproved directory is never probed: whatever graphConsent holds for one
  // was not read from Microsoft, and rendering it as a check that failed would be both false and transient-sounding.
  if (connection.tenantProvedAt === null) {
    return unprovedView(connection);
  }
  switch (connection.graphConsent) {
    case "ABSENT":
      return ABSENT;
    case "INCOMPLETE":
      return incompleteView(connection.graphConsentDetail);
    case "GRANTED":
      return grantedView(connection.graphConsentCheckedAt, now);
    default:
      return unknownView(connection.graphConsentCheckedAt);
  }
}
