import { CirclePlay, CirclePlus } from "lucide-react";
import { useState } from "react";

import { Button, buttonClass } from "@/components/ui/Button";
import type { Session } from "@/features/events/domain/session";
import { sessionPhase } from "@/features/events/domain/session-phase";
import { FollowUpDialog } from "@/features/events/ui/FollowUpDialog";

interface Props {
  slug: string;
  session: Session;
  canManage: boolean;
}

/** The recording of a held session, or the way to add one for whoever runs it. */
export function RecordingLink({ slug, session, canManage }: Readonly<Props>) {
  const [open, setOpen] = useState(false);
  if (sessionPhase(session) !== "held") return null;
  if (session.recordingUrl !== null) {
    return (
      <a
        href={session.recordingUrl}
        target="_blank"
        rel="noreferrer"
        className={buttonClass("secondary")}
      >
        <CirclePlay aria-hidden size={16} />
        Watch the recording
      </a>
    );
  }
  if (!canManage) return null;
  return (
    <>
      <Button variant="secondary" onPress={() => setOpen(true)}>
        <CirclePlus aria-hidden size={16} />
        Add a recording
      </Button>
      <FollowUpDialog
        slug={slug}
        session={session}
        isOpen={open}
        onOpenChange={setOpen}
      />
    </>
  );
}
