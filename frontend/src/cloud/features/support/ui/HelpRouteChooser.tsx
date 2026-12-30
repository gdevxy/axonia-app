import { Bug, Lightbulb, Mail } from "lucide-react";
import type { ReactNode } from "react";
import { Button as AriaButton } from "react-aria-components";

import { SUPPORT_EMAIL } from "@/cloud/features/support/domain/report";

// cursor-pointer is explicit because Tailwind's preflight gives a <button> `cursor: default`, so the
// two AriaButton rows would otherwise sit under an arrow while the third, a real <a>, gets a hand.
const rowClass =
  "border-border-strong bg-surface hover:border-foreground/30 flex w-full cursor-pointer items-center gap-3 rounded-2xl border px-4 py-3 text-left transition-colors";

function Row({
  icon,
  title,
  hint,
}: Readonly<{ icon: ReactNode; title: string; hint: string }>) {
  return (
    <>
      {icon}
      <span className="flex min-w-0 flex-col">
        <span className="text-foreground text-sm font-semibold">{title}</span>
        <span className="text-muted-foreground text-xs">{hint}</span>
      </span>
    </>
  );
}

/**
 * Three named choices rather than one form with a category toggle. The two forms are near-identical, so a toggle
 * would be fewer clicks, but the destinations genuinely differ: two are automated pipes into tracked work and one is
 * a mailbox a person reads. Naming them is what makes that difference legible while the member is deciding.
 */
export function HelpRouteChooser({
  onChoose,
  onClose,
}: Readonly<{
  onChoose: (category: "INCIDENT" | "ENHANCEMENT") => void;
  onClose: () => void;
}>) {
  return (
    <div className="flex flex-col gap-2">
      <AriaButton className={rowClass} onPress={() => onChoose("INCIDENT")}>
        <Row
          icon={<Bug aria-hidden className="text-danger-ink size-4 shrink-0" />}
          title="Report something broken"
          hint="Goes straight to the team as tracked work."
        />
      </AriaButton>
      <AriaButton className={rowClass} onPress={() => onChoose("ENHANCEMENT")}>
        <Row
          icon={
            <Lightbulb aria-hidden className="text-secondary size-4 shrink-0" />
          }
          title="Suggest an improvement"
          hint="States what axonia should do next."
        />
      </AriaButton>
      <a
        className={rowClass}
        href={`mailto:${SUPPORT_EMAIL}`}
        onClick={onClose}
      >
        <Row
          icon={
            <Mail
              aria-hidden
              className="text-muted-foreground size-4 shrink-0"
            />
          }
          title="Email a question"
          hint={`${SUPPORT_EMAIL}, in any mail app.`}
        />
      </a>
    </div>
  );
}
