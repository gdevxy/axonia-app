import { EmptyState } from "@/components/patterns/EmptyState";
import { Button } from "@/components/ui/Button";
import type { TopicMap } from "@/features/expertise/domain/expertise";
import { groupsFor } from "@/features/expertise/ui/named-area-grouping";

const SHOWN_STARTS = 4;

/** Tags that are really used together, the largest groups first. */
function startsIn({ topics, links }: TopicMap) {
  return groupsFor(topics, links, [])
    .filter(({ tags }) => tags.length > 1)
    .sort((a, b) => b.tags.length - a.tags.length)
    .slice(0, SHOWN_STARTS);
}

/** The way the tags are used together is right often enough to be a first draft. */
export function NoSubjectsYet({
  map,
  onStart,
}: Readonly<{
  /** Null while it is unknown. */
  map: TopicMap | null;
  onStart: (tags: string[]) => void;
}>) {
  const found = map === null ? [] : startsIn(map);
  return (
    <EmptyState
      title="No subjects yet"
      description="Each subject is a strand of its own. Until there is one, tags used together are grouped automatically."
      {...(found.length > 0 && {
        action: (
          <div className="flex flex-wrap justify-center gap-2">
            {found.map(({ anchor, tags }) => (
              <Button
                key={anchor}
                variant="outline"
                onPress={() => onStart(tags)}
              >
                Start around {anchor}
              </Button>
            ))}
          </div>
        ),
      })}
    />
  );
}
