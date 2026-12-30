import { FormattedNote } from "@/components/patterns/FormattedNote";
import type { Session } from "@/features/events/domain/session";

interface Props {
  session: Session;
}

/**
 * The organizer's own words about a held session, set under its facts.
 *
 * No heading: a line beneath a session's title is understood without being named, and the
 * word it used to be named with covered two unrelated things at once. No control either - the
 * recording chip asks for the first note, and the actions menu edits it afterwards.
 */
export function SessionNote({ session }: Readonly<Props>) {
  if (session.notes === null) {
    return null;
  }
  return (
    <FormattedNote
      className="text-foreground max-w-[64ch] text-base leading-relaxed md:text-lg"
      text={session.notes}
    />
  );
}
