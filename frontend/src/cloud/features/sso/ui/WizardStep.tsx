import type { ReactNode } from "react";
import { useId } from "react";

import { Button } from "@/components/ui/Button";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { SectionTitle } from "@/components/ui/SectionTitle";

interface WizardStepProps {
  title: string;
  /** One sentence on what the step settles. Omit it rather than restating the title. */
  description?: string | undefined;
  /** Omitted on the first step, which has nowhere to retreat to. */
  onBack?: (() => void) | undefined;
  /** Omitted on a step that advances by its own controls rather than by a footer action. */
  onContinue?: (() => void) | undefined;
  /** A verb naming what advancing does, when "Continue" is vaguer than the step deserves. */
  continueLabel?: string | undefined;
  isContinueDisabled?: boolean | undefined;
  children: ReactNode;
}

/**
 * The one card every step of a connection's setup walk wears: its heading, its sentence, its body
 * and its action row.
 *
 * It exists before its first consumer on purpose. jscpd runs at 1% with `minTokens: 50` and does
 * not see small copied JSX, so five steps written independently would each grow a near-identical
 * card and pass the gate with a duplication problem nobody is told about.
 *
 * The action row is {@link DialogFooter} itself rather than a second footer convention: the repo
 * has one action row, right-aligned with the retreating action first, and a setup step is not a
 * reason to have two.
 */
export function WizardStep({
  title,
  description,
  onBack,
  onContinue,
  continueLabel = "Continue",
  isContinueDisabled = false,
  children,
}: Readonly<WizardStepProps>) {
  const headingId = useId();
  const hasActions = onBack !== undefined || onContinue !== undefined;

  return (
    <section
      aria-labelledby={headingId}
      className="border-border flex flex-col gap-5 border-t pt-6"
    >
      <div className="flex flex-col gap-1">
        <SectionTitle id={headingId}>{title}</SectionTitle>
        {description !== undefined && (
          <p className="text-muted-foreground text-sm">{description}</p>
        )}
      </div>
      {children}
      {hasActions && (
        <DialogFooter>
          {onBack !== undefined && (
            <Button variant="ghost" onPress={onBack}>
              Back
            </Button>
          )}
          {onContinue !== undefined && (
            <Button onPress={onContinue} isDisabled={isContinueDisabled}>
              {continueLabel}
            </Button>
          )}
        </DialogFooter>
      )}
    </section>
  );
}
