import { useIsMutating } from "@tanstack/react-query";
import { ChevronUp } from "lucide-react";
import { useState } from "react";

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

/** One vote per person, given and taken back with the same press. */
export function VoteButton({
  slug,
  topic,
}: Readonly<{ slug: string; topic: Topic }>) {
  const vote = useVoteTopic(slug);
  const unvote = useUnvoteTopic(slug);
  const isVoting = useIsVoting(topic.id);
  const [presses, setPresses] = useState(0);
  const moved = presses > 0;

  function toggle() {
    setPresses((count) => count + 1);
    (topic.hasVoted ? unvote : vote).mutate(topic.id);
  }

  return (
    <button
      type="button"
      onClick={toggle}
      disabled={isVoting}
      aria-label={
        topic.hasVoted
          ? `Remove vote from ${topic.title}`
          : `Upvote ${topic.title}`
      }
      className={cn(
        "focus-visible:ring-focus-ring focus-visible:ring-offset-background flex h-20 w-16 shrink-0 cursor-pointer flex-col items-center justify-center rounded-3xl border transition-colors outline-none focus-visible:ring-2 focus-visible:ring-offset-2 active:scale-95 md:h-24 md:w-20",
        topic.hasVoted
          ? "border-primary bg-primary text-primary-foreground hover:bg-primary-strong"
          : "border-border-strong text-foreground hover:border-foreground",
      )}
    >
      <ChevronUp
        key={`arrow-${presses}`}
        aria-hidden
        className={cn("size-6", moved && "motion-safe:animate-vote-bounce")}
      />
      <span
        key={`count-${presses}`}
        className={cn(
          "font-display text-2xl leading-none font-semibold tracking-[-0.03em] tabular-nums md:text-3xl",
          moved && "motion-safe:animate-count-pop",
        )}
      >
        {topic.voteCount}
      </span>
    </button>
  );
}
