import {
  Collection,
  Header,
  type Key,
  ListBox,
  ListBoxItem,
  ListBoxSection,
  Text,
} from "react-aria-components";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { useFind } from "@/features/find/api/use-find";
import type { Hit, HitGroup } from "@/features/find/domain/find";
import { StrandMark } from "@/features/strands/ui/StrandMark";

function HitRow({ hit }: Readonly<{ hit: Hit }>) {
  return (
    <ListBoxItem
      id={hit.id}
      textValue={hit.title}
      className="data-[focused]:bg-surface-sunken data-[hovered]:bg-surface-sunken flex min-h-13 cursor-pointer items-center gap-3.5 rounded-md px-3 py-2 outline-none"
    >
      {hit.strand !== null && <StrandMark strand={hit.strand} />}
      <span className="min-w-0 flex-1">
        <Text
          slot="label"
          className="text-foreground block truncate font-semibold"
        >
          {hit.title}
        </Text>
        <Text
          slot="description"
          className="text-muted-foreground block truncate text-sm"
        >
          {hit.detail}
        </Text>
      </span>
    </ListBoxItem>
  );
}

/** What was found, by kind; the arrow keys walk it while the focus stays in the field. */
export function FindResults({
  slug,
  text,
  onOpen,
}: Readonly<{ slug: string; text: string; onOpen: (to: string) => void }>) {
  const { groups, isSearching, failure } = useFind(slug, text);

  function open(id: Key) {
    const hit = groups.flatMap(({ hits }) => hits).find((one) => one.id === id);
    if (hit !== undefined) onOpen(hit.to);
  }

  const nothing = failure === null || isSearching;
  return (
    <>
      {failure !== null && (
        <div className="px-3">
          <LoadFailed
            inline
            message="Could not load every result."
            query={failure}
          />
        </div>
      )}
      <ListBox<HitGroup>
        aria-label="Found"
        items={groups}
        onAction={open}
        renderEmptyState={() =>
          nothing && (
            <p
              role="status"
              className="text-muted-foreground px-3 py-6 text-base"
            >
              {isSearching ? "Searching…" : `Nothing found for ${text}.`}
            </p>
          )
        }
        className="relative flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto overscroll-contain outline-none"
      >
        {(group) => (
          <ListBoxSection id={group.title}>
            <Header className="text-muted-foreground px-3 pb-1 text-sm font-medium">
              {group.title}
            </Header>
            <Collection items={group.hits}>
              {(hit) => <HitRow hit={hit} />}
            </Collection>
          </ListBoxSection>
        )}
      </ListBox>
    </>
  );
}
