import { CopyButton } from "@/components/ui/CopyButton";
import type { Session } from "@/features/events/domain/session";
import { SessionPart } from "@/features/events/ui/SessionPart";

/**
 * Whether this session is still going to happen, which is the one question both the joining details
 * and an untimed occurrence's way in turn on. `SCHEDULED` includes a session that is running, so
 * nothing is taken off the screen of anybody still trying to get in.
 */
export function stillToHappen(status: Session["status"]): boolean {
  return status === "SCHEDULED";
}

/**
 * What a member needs to get through the door of a session still ahead: a meeting ID, a passcode, a
 * number to dial. Its line breaks are kept, since a dial-in block is written as several lines, and it
 * is set in a monospace face with a copy button, because it is pasted somewhere else, not read.
 */
export function SessionPlace({ session }: Readonly<{ session: Session }>) {
  const { joiningDetails } = session.place;
  if (joiningDetails === null || !stillToHappen(session.status)) return null;
  return (
    <SessionPart
      title="Getting in"
      action={
        <CopyButton
          value={joiningDetails}
          label="Copy the joining details"
          iconOnly
        />
      }
    >
      <p className="text-foreground font-mono text-sm leading-6 break-words whitespace-pre-line">
        {joiningDetails}
      </p>
    </SessionPart>
  );
}
