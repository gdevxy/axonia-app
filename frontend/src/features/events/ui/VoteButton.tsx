import { useIsMutating } from "@tanstack/react-query";
import { Check, Plus } from "lucide-react";

import { topicMutationKeys } from "@/features/events/api/query-keys";
import { useUnvoteTopic, useVoteTopic } from "@/features/events/api/use-topics";
import type { Topic } from "@/features/events/domain/topic";
import { cn } from "@/lib/cn";

/** Read from the mutation cache rather than from the row's own observer: the list reorders as a
 *  count changes, which tears the observer down mid-flight and would strand it pending. */
function useIsVoting(topicId: number): boolean {
  const [scope, resource, vote] = topicMutationKeys.vote;
  const unvote = topicMutationKeys.unvote[2];
  return (
    useIsMutating({
      predicate: ({ options, state }) => {
        const key = options.mutationKey;
        return (
          Array.isArray(key) &&
          key[0] === scope &&
          key[1] === resource &&
          (key[2] === vote || key[2] === unvote) &&
          state.variables === topicId
        );
      },
    }) > 0
  );
}

/** One wish per person, given and taken back with the same press. */
export function VoteButton({
  slug,
  topic,
  onToggle,
}: Readonly<{
  slug: string;
  topic: Topic;
  onToggle?: (wanted: boolean) => void;
}>) {
  const vote = useVoteTopic(slug);
  const unvote = useUnvoteTopic(slug);
  const isVoting = useIsVoting(topic.id);

  function toggle() {
    onToggle?.(!topic.hasVoted);
    (topic.hasVoted ? unvote : vote).mutate(topic.id);
  }

  return (
    <button
      type="button"
      onClick={toggle}
      disabled={isVoting}
      aria-label={
        topic.hasVoted
          ? `Wanted: ${topic.title}, take it back`
          : `Want it: ${topic.title}`
      }
      className={cn(
        "focus-visible:ring-focus-ring focus-visible:ring-offset-background inline-flex min-h-11 shrink-0 cursor-pointer items-center justify-center gap-1.5 rounded-full border px-5 text-sm font-semibold whitespace-nowrap transition-colors outline-none focus-visible:ring-2 focus-visible:ring-offset-2 active:scale-[.98]",
        topic.hasVoted
          ? "bg-strand-ink text-background border-transparent"
          : "border-strand/60 text-strand-ink hover:bg-strand/15",
      )}
    >
      {topic.hasVoted ? (
        <Check size={16} aria-hidden />
      ) : (
        <Plus size={16} aria-hidden />
      )}
      {topic.hasVoted ? "Wanted" : "Want it"}
    </button>
  );
}
