import type { CredentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import { StatusChip } from "@/components/ui/StatusChip";

/**
 * The chip that says a connection is drawing attention, drawn beside a step's own verdict
 * rather than folded into it: the verdict is about whether a check last passed, and a secret
 * about to lapse, one that already has, or a metadata address that stopped answering is true
 * regardless of what that check last found. Drawn whether or not the viewing administrator may
 * write, because knowing a credential is about to lapse or has already lapsed is not a write.
 *
 * Shared by the Credentials step, which draws both tones, and the sign-in test step, which
 * draws only the danger one - a caller filters `warning` to the tone it wants before this
 * component ever sees it, so the component itself stays a single, undivided rendering of
 * whatever view it is handed.
 */
export function CredentialWarningBanner({
  warning,
}: Readonly<{ warning: CredentialWarningView | null }>) {
  if (warning === null) {
    return null;
  }
  return (
    // items-start, or the chip is a stretched flex item spanning the whole card rather than the
    // content-sized pill every other chip in the product is. StatusChip's own flex-none governs
    // the main axis only, so it says nothing about this column's cross axis.
    <div className="flex flex-col items-start gap-1.5">
      <StatusChip tone={warning.tone} label={warning.label} />
      {/* Only where there is one. A metadata chip carries no sentence: its label already says the
          whole verdict, and a paragraph repeating it in colour was the noise this banner is meant
          to be the absence of. */}
      {warning.detail !== undefined && (
        <p
          className={
            warning.tone === "danger"
              ? "text-danger-ink text-sm"
              : "text-warning-ink text-sm"
          }
        >
          {warning.detail}
        </p>
      )}
    </div>
  );
}
