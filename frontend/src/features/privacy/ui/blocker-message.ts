import type { ErasureBlocker } from "@/features/privacy/domain/erasure";

/**
 * One sentence per blocker kind, in the ceiling. Split out of DeleteAccountDialog
 * so its own eslint `complexity` stays low: an early return per kind, not a
 * branching expression inline in the component.
 */
export function blockerMessage(blocker: ErasureBlocker): string {
  if (blocker.kind === "ENTERPRISE_MEMBERSHIP") {
    return `This account is still a member of ${blocker.organizationName}. Once that membership ends, deletion works.`;
  }
  if (blocker.communityName === null) {
    return `This account is the last owner of ${blocker.organizationName}. Make somebody else an owner or delete that company first.`;
  }
  return `This account is the sole owner of “${blocker.communityName}”. Transfer ownership or delete that community first.`;
}
