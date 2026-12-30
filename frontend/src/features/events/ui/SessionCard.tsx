import type { ReactNode } from "react";

import { MorphPart } from "@/components/patterns/morph/MorphPart";
import type { StatusTone } from "@/components/ui/StatusChip";
import { StatusChip } from "@/components/ui/StatusChip";
import type { Section } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import type { SessionPhase } from "@/features/events/domain/session-phase";
import type { Slot } from "@/features/events/domain/slot";
import { JoinControl } from "@/features/events/ui/JoinControl";
import { RecordingLink } from "@/features/events/ui/RecordingLink";
import { sessionRelease } from "@/features/events/ui/release-chip";
import { ReminderChip } from "@/features/events/ui/ReminderChip";
import type { SessionMode } from "@/features/events/ui/session-mode";
import { SessionFacts } from "@/features/events/ui/SessionFacts";
import { SessionNeighbours } from "@/features/events/ui/SessionNeighbours";
import { SessionNote } from "@/features/events/ui/SessionNote";
import {
  SessionOwed,
  SessionRecord,
} from "@/features/events/ui/SessionOutcomes";
import { stillToHappen } from "@/features/events/ui/SessionPlace";
import {
  programmeShows,
  SessionProgramme,
} from "@/features/events/ui/SessionProgramme";
import { SessionTitleEditor } from "@/features/events/ui/SessionTitleEditor";
import { WhatCameBefore } from "@/features/events/ui/WhatCameBefore";
import { WrapUpChip } from "@/features/events/ui/WrapUpChip";
import { cn } from "@/lib/cn";

interface Props {
  slug: string;
  session: Session;
  phase: SessionPhase;
  statusChip: { tone: StatusTone; label: string };
  actions?: ReactNode;
  headerActions?: ReactNode;
  canManage?: boolean;
  canManageSchedule?: boolean;
  canQueueTopics?: boolean;
  canEditStructure?: boolean;
  /** Called once a held session got its first section. */
  onStarted?: () => void;
  /** The community's `canManageCommunication` axis: whether this reader may be told about, and
   *  preview, the session's own outgoing mail. */
  canManageMessages?: boolean;
  mode?: SessionMode;
  /** The map of this session's own contents, drawn once it has enough of them to earn one. */
  rail?: ReactNode;
  renderSlotActions?: (
    slot: Slot,
    section: Section,
    session: Session,
  ) => ReactNode;
  /** Names the card as the end of a morph. Only the session's own page may, as two parts of one
   *  name on a page abort the transition. */
  morphId?: string;
}

interface HeadProps {
  slug: string;
  session: Session;
  phase: SessionPhase;
  canManage: boolean;
  canRename: boolean;
  canManageMessages: boolean;
  statusChip: { tone: StatusTone; label: string };
  headerActions?: ReactNode;
  morphId: string | undefined;
}

/** What the session is called, when and where it is, in its own words, and the ways in. */
function SessionHead({
  slug,
  session,
  phase,
  canManage,
  canRename,
  canManageMessages,
  statusChip,
  headerActions,
  morphId,
}: Readonly<HeadProps>) {
  return (
    <header className="flex flex-col gap-5">
      <div className="flex flex-wrap items-center gap-2">
        <MorphPart part="pill" id={morphId}>
          <span className="flex">
            <StatusChip tone={statusChip.tone} label={statusChip.label} />
          </span>
        </MorphPart>
        <div className="ms-auto flex items-center gap-1">{headerActions}</div>
      </div>
      <SessionTitleEditor
        slug={slug}
        session={session}
        canRename={canRename}
        morphId={morphId}
      />
      <SessionFacts session={session} phase={phase} />
      <SessionNote session={session} />
      <div className="flex flex-wrap items-center gap-3 empty:hidden">
        <JoinControl
          joinUrl={session.place.joinUrl}
          scheduledAt={session.scheduledAt}
          hasTime={session.hasTime}
          durationMinutes={session.durationMinutes}
          stillToHappen={stillToHappen(session.status)}
          fullWidth
          statesShut
          className="w-full sm:w-fit"
          phaseStatedElsewhere
        />
        <RecordingLink slug={slug} session={session} canManage={canManage} />
        {canManageMessages && (
          <ReleaseChip slug={slug} session={session} phase={phase} />
        )}
      </div>
    </header>
  );
}

/** Whether the session's own mail went out, for whoever may be told and may preview it. */
function ReleaseChip({
  slug,
  session,
  phase,
}: Readonly<{ slug: string; session: Session; phase: SessionPhase }>) {
  const release = sessionRelease(session, phase);
  if (release === null) return null;
  // The chip's panel answers for whichever message the phase put in play, and the two post
  // different payloads, so the message type picks the component that owns its mutations.
  return release.kind === "wrapUp" ? (
    <WrapUpChip slug={slug} session={session} release={release} />
  ) : (
    <ReminderChip slug={slug} session={session} release={release} />
  );
}

/** The quietest reading of every optional prop: no rights, nothing to contribute with, no map.
 *  One object rather than a default per parameter, which eslint counts as a branch each. */
const QUIET = {
  canManage: false,
  canManageSchedule: false,
  canQueueTopics: false,
  canEditStructure: false,
  canManageMessages: false,
  mode: "contribute",
  rail: null,
} as const satisfies Partial<Props>;

export function SessionCard(props: Readonly<Props>) {
  const {
    slug,
    session,
    phase,
    statusChip,
    actions,
    headerActions,
    canManage,
    canManageSchedule,
    canQueueTopics,
    canEditStructure,
    onStarted,
    canManageMessages,
    mode,
    rail,
    renderSlotActions,
    morphId,
  } = { ...QUIET, ...props };
  const hasSheet = programmeShows(session, mode, canEditStructure);
  const sheetProps = {
    slug,
    session,
    canManage,
    canManageSchedule,
    canQueueTopics,
    canEditStructure,
    mode,
    ...(onStarted ? { onStarted } : {}),
    ...(renderSlotActions ? { renderSlotActions } : {}),
  };
  return (
    <MorphPart part="surface" id={morphId}>
      <article className="flex flex-col gap-8">
        <SessionHead
          slug={slug}
          session={session}
          phase={phase}
          canManage={canManage}
          canRename={canManageSchedule}
          canManageMessages={canManageMessages}
          statusChip={statusChip}
          headerActions={headerActions}
          morphId={morphId}
        />
        {rail}
        <div className="flex flex-col gap-x-14 gap-y-10 lg:flex-row">
          {hasSheet && (
            <div className="min-w-0 lg:flex-1">
              <SessionProgramme {...sheetProps} />
            </div>
          )}
          {/* Gone when both halves are empty, so the programme has the whole width to itself. */}
          <div
            className={cn(
              "hidden min-w-0 flex-col gap-10 has-[>:not(:empty)]:flex",
              hasSheet ? "lg:w-[36%] lg:shrink-0" : "flex-1",
            )}
          >
            <SessionOwed slug={slug} session={session} />
            <SessionRecord
              slug={slug}
              session={session}
              canManage={canManage}
              actions={actions}
            />
          </div>
        </div>
        <WhatCameBefore slug={slug} sessionId={session.id} />
        <SessionNeighbours slug={slug} sessionId={session.id} />
      </article>
    </MorphPart>
  );
}
