import { Pencil, Trash2 } from "lucide-react";
import { type ReactNode, useState } from "react";

import { IconButton } from "@/components/ui/IconButton";
import { TagChips } from "@/components/ui/TagChips";
import type { Topic } from "@/features/events/domain/topic";
import { DeleteTopicPopover } from "@/features/events/ui/DeleteTopicPopover";
import { EditTopicDialog } from "@/features/events/ui/EditTopicDialog";
import { TopicByline } from "@/features/events/ui/TopicByline";
import { TopicDescription } from "@/features/events/ui/TopicDescription";
import { TopicKindBadge } from "@/features/events/ui/TopicKindBadge";
import { TopicSpeakerStack } from "@/features/events/ui/TopicSpeakerStack";
import { VoteButton } from "@/features/events/ui/VoteButton";
import type { User } from "@/features/identity/domain/user";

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

interface Props {
  slug: string;
  topic: Topic;
  /** The profiles of the topic's creator and speakers, resolved by the list. */
  users: Record<string, User>;
  /** Puts the idea on a session, for whoever may. */
  plan?: ReactNode;
  actions?: ReactNode;
}

export function TopicRow({
  slug,
  topic,
  users,
  plan,
  actions,
}: Readonly<Props>) {
  const [editOpen, setEditOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);

  return (
    <div className="relative">
      <article className="group flex items-start gap-4 py-6 md:gap-7">
        <VoteButton slug={slug} topic={topic} />
        <div className="flex min-w-0 flex-1 flex-col gap-3 lg:flex-row lg:gap-10">
          <div className="flex min-w-0 flex-1 flex-col gap-3">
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
            <div className="text-muted-foreground flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
              <TopicKindBadge kind={topic.kind} />
              <TopicByline
                userId={topic.proposerUserId}
                name={topic.proposerDisplayName}
                user={users[topic.proposerUserId]}
              />
            </div>
            <TopicDescription text={topic.description} />
            {topic.tags.length > 0 && (
              <div>
                <TagChips tags={topic.tags} />
              </div>
            )}
            {actions}
          </div>
          <div className="relative flex min-h-11 flex-wrap items-center gap-x-5 gap-y-2 lg:w-60 lg:shrink-0 lg:flex-col lg:items-end lg:gap-y-4">
            <span className="flex items-center gap-2.5">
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
            {plan}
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
