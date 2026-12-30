import { X } from "lucide-react";
import { useId } from "react";
import { Link } from "react-router-dom";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import { IconButton } from "@/components/ui/IconButton";
import { useRemoveIntent } from "@/features/learning/api/use-learning";
import type {
  HeldArea,
  LearningPage,
} from "@/features/learning/domain/learning";
import { AddIntentField } from "@/features/learning/ui/AddIntentField";
import { declaredMonth } from "@/lib/declared-on";
import { userHue } from "@/lib/user-hue";

interface Props {
  slug: string;
  page: LearningPage;
}

interface RowProps {
  slug: string;
  area: HeldArea;
  isRemoving: boolean;
  onRemove: (tag: string) => void;
}

const MAX_FACES = 4;

function OpenFaces({ slug, area }: Readonly<{ slug: string; area: HeldArea }>) {
  if (area.open.length === 0) return null;
  const search = new URLSearchParams({ term: area.tag, who: "open" });
  return (
    <Link
      to={`/communities/${slug}/expertise?${search.toString()}`}
      aria-label={`See who is open to questions on ${area.tag}`}
      className="focus-visible:ring-focus-ring shrink-0 rounded-full outline-none focus-visible:ring-2"
    >
      <MemberFacepile
        members={area.open.map((face) => ({
          id: face.userId,
          name: face.displayName ?? face.userId,
          hue: userHue(face.userId),
          src: face.avatarUrl,
        }))}
        max={MAX_FACES}
        size="size-9 text-xs"
        open
      />
    </Link>
  );
}

function IntentRow({ slug, area, isRemoving, onRemove }: Readonly<RowProps>) {
  const nameId = useId();
  const { openCount } = area;
  return (
    <li
      aria-labelledby={nameId}
      className="flex items-center justify-between gap-3 py-4"
    >
      <div className="min-w-0 flex-1">
        <p
          id={nameId}
          className="text-foreground text-lg font-semibold tracking-[-0.012em] wrap-anywhere"
        >
          {area.tag}
        </p>
        {/* Each fact leads with its separator, and the one starting a line is clipped away. */}
        <p className="text-muted-foreground overflow-hidden text-sm">
          <span className="-ml-3 flex flex-wrap [&>span]:before:inline-block [&>span]:before:w-3 [&>span]:before:text-center [&>span]:before:not-italic [&>span]:before:content-['·'_/_'']">
            {openCount > 0 ? (
              <span>{openCount} open to questions</span>
            ) : (
              <span className="italic">Nobody open yet</span>
            )}
            <span>since {declaredMonth(area.declaredAt)}</span>
          </span>
        </p>
      </div>
      <OpenFaces slug={slug} area={area} />
      <IconButton
        label={`Remove ${area.tag}`}
        tone="danger"
        isPending={isRemoving}
        onPress={() => onRemove(area.tag)}
      >
        <X aria-hidden />
      </IconButton>
    </li>
  );
}

/** An archived community and a member at the cap take no new area, and removing stays open to both. */
export function WantToLearnPanel({ slug, page }: Readonly<Props>) {
  const remove = useRemoveIntent(slug);
  const takesMore = !page.archived && page.mine.length < page.limit;

  return (
    <section className="flex flex-col gap-4">
      <header className="flex items-baseline gap-2">
        <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
          My list
        </h2>
        <span className="text-muted-foreground text-base">
          {page.mine.length} of {page.limit}
        </span>
      </header>
      {page.mine.length > 0 && (
        <ul className="border-border divide-border divide-y border-y">
          {page.mine.map((area) => (
            <IntentRow
              key={area.tag}
              slug={slug}
              area={area}
              isRemoving={remove.isRemoving(area.tag)}
              onRemove={(tag) => remove.mutate(tag)}
            />
          ))}
        </ul>
      )}
      {takesMore && (
        <AddIntentField
          slug={slug}
          held={page.mine.map((area) => area.tag)}
          wanted={page.wanted}
        />
      )}
    </section>
  );
}
