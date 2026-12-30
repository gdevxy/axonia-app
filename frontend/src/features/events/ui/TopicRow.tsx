import { Pencil, Trash2 } from "lucide-react";
import { type ReactNode, useState } from "react";

import { IconButton } from "@/components/ui/IconButton";
import { TagChips } from "@/components/ui/TagChips";
import { Knot } from "@/components/woven/Knot";
import {
  type StrandPlace,
  useStrandPaint,
} from "@/components/woven/strand-paint";
import { useSendLight } from "@/components/woven/use-send-light";
import type { Topic } from "@/features/events/domain/topic";
import { DeleteTopicPopover } from "@/features/events/ui/DeleteTopicPopover";
import { EditTopicDialog } from "@/features/events/ui/EditTopicDialog";
import { topicKnot } from "@/features/events/ui/topic-knot";
import { TopicByline } from "@/features/events/ui/TopicByline";
import { TopicDescription } from "@/features/events/ui/TopicDescription";
import { TopicKindBadge } from "@/features/events/ui/TopicKindBadge";
import { TopicSpeakerStack } from "@/features/events/ui/TopicSpeakerStack";
import { VoteButton } from "@/features/events/ui/VoteButton";
import type { User } from "@/features/identity/domain/user";
import { cn } from "@/lib/cn";

function RowActions({
  topic,
  onEdit,
  onDelete,
}: Readonly<{ topic: Topic; onEdit: () => void; onDelete: () => void }>) {
  return (
    // A touch screen never hovers, so there the actions stay visible.
    <div className="flex shrink-0 gap-1 opacity-0 transition-opacity group-hover:opacity-100 focus-within:opacity-100 [@media(hover:none)]:opacity-100">
      {topic.canEdit && (
        <IconButton label={`Edit ${topic.title}`} onPress={onEdit}>
          <Pencil />
        </IconButton>
      )}
      {topic.canDelete && (
        <IconButton
          tone="danger"
          label={`Delete ${topic.title}`}
          onPress={onDelete}
        >
          <Trash2 />
        </IconButton>
      )}
    </div>
  );
}

/** How many want the talk, where the thread of its subject ends. */
function WantedKnot({
  topic,
  presses,
}: Readonly<{ topic: Topic; presses: number }>) {
  return (
    <Knot
      name={topicKnot(topic.id)}
      className={cn(
        "mt-4 size-12 place-content-center text-center md:mt-0 md:size-19 md:self-center",
        topic.hasVoted &&
          "border-strand bg-[color-mix(in_srgb,var(--strand)_28%,var(--background))]",
      )}
    >
      <span
        key={presses}
        className={cn(
          "text-foreground block text-xl leading-none md:text-3xl",
          presses > 0 && "motion-safe:animate-count-pop",
        )}
      >
        {topic.voteCount}
      </span>
      <span className="text-muted-foreground sr-only font-sans text-xs leading-4 font-normal md:not-sr-only">
        {topic.voteCount === 1 ? "wants it" : "want it"}
      </span>
    </Knot>
  );
}

interface Props {
  slug: string;
  topic: Topic;
  /** The profiles of the topic's creator and speakers, resolved by the list. */
  users: Record<string, User>;
  /** The subject the idea belongs to, which colours its card. */
  strand?: StrandPlace | null;
  /** Puts the idea on a session, for whoever may. */
  plan?: ReactNode;
  actions?: ReactNode;
}

export function TopicRow({
  slug,
  topic,
  users,
  strand = null,
  plan,
  actions,
}: Readonly<Props>) {
  const [editOpen, setEditOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);

  const paint = useStrandPaint();
  const sendLight = useSendLight();
  const [presses, setPresses] = useState(0);

  function light(wanted: boolean) {
    setPresses((count) => count + 1);
    sendLight(topicKnot(topic.id), !wanted);
  }

  return (
    <div className="relative" style={paint(strand).style}>
      <article className="group grid grid-cols-[auto_minmax(0,1fr)] gap-3 md:gap-9">
        <WantedKnot topic={topic} presses={presses} />
        <div className="woven-card woven-card-live flex min-w-0 flex-col gap-4 p-4 md:px-6 md:py-5 lg:flex-row lg:items-center lg:gap-8">
          <div className="flex min-w-0 flex-1 flex-col gap-2.5">
            <div className="flex items-start gap-2">
              <h2 className="text-foreground min-w-0 flex-1 text-xl leading-snug font-semibold tracking-[-0.015em] text-pretty wrap-anywhere md:text-2xl">
                {topic.title}
              </h2>
              <RowActions
                topic={topic}
                onEdit={() => setEditOpen(true)}
                onDelete={() => setDeleteOpen(true)}
              />
            </div>
            <TopicDescription text={topic.description} />
            <div className="text-muted-foreground flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
              <TopicKindBadge kind={topic.kind} />
              <TopicByline
                userId={topic.proposerUserId}
                name={topic.proposerDisplayName}
                user={users[topic.proposerUserId]}
              />
              {topic.tags.length > 0 && (
                <div className="-mb-1.5">
                  <TagChips tags={topic.tags} />
                </div>
              )}
            </div>
            {actions}
          </div>
          <div className="relative flex flex-wrap items-center gap-x-5 gap-y-3 lg:shrink-0 lg:flex-col lg:items-end">
            <span className="flex min-h-8 items-center gap-2.5">
              <TopicSpeakerStack
                slug={slug}
                topic={topic}
                users={users}
                interactive
              />
              {topic.speakerUserIds.length === 0 && (
                <span className="text-muted-foreground text-sm">
                  Nobody to give it yet
                </span>
              )}
            </span>
            <span className="flex flex-wrap items-center gap-2">
              <VoteButton slug={slug} topic={topic} onToggle={light} />
              {plan}
            </span>
          </div>
        </div>
      </article>

      {topic.canEdit && (
        <EditTopicDialog
          slug={slug}
          topic={topic}
          isOpen={editOpen}
          onOpenChange={setEditOpen}
        />
      )}
      {topic.canDelete && (
        <DeleteTopicPopover
          slug={slug}
          topic={topic}
          isOpen={deleteOpen}
          onOpenChange={setDeleteOpen}
        />
      )}
    </div>
  );
}
