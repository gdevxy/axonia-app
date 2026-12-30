import type { ReactNode } from "react";
import { useEffect, useRef } from "react";

import { EmptyState } from "@/components/patterns/EmptyState";
import { Skeleton } from "@/components/ui/Skeleton";
import { useStrandPaint } from "@/components/woven/strand-paint";
import { ThreadField } from "@/components/woven/ThreadField";
import { trunkThread } from "@/components/woven/trunk";
import { SaveAction } from "@/features/bookmarks/ui/SaveAction";
import { useUsers } from "@/features/identity/api/use-users";
import { useArtifactTypes } from "@/features/knowledge/api/use-artifact-types";
import type { Artifact } from "@/features/knowledge/domain/artifact";
import { artifactKnot } from "@/features/knowledge/ui/artifact-knot";
import type { RowContributor } from "@/features/knowledge/ui/ArtifactRow";
import { ArtifactRow } from "@/features/knowledge/ui/ArtifactRow";
import { provenanceText } from "@/features/knowledge/ui/provenance-text";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { cn } from "@/lib/cn";
import { userHue } from "@/lib/user-hue";

interface EmptyCopy {
  title: string;
  description: string;
}

const NOTHING_CAPTURED: EmptyCopy = {
  title: "Nothing in the library yet",
  description:
    "A recording, slides, a decision or a write-up: anything worth finding again belongs here.",
};

function EmptyLibrary({
  isFiltered,
  empty,
}: Readonly<{ isFiltered: boolean | undefined; empty: EmptyCopy }>) {
  return isFiltered ? (
    <EmptyState
      title="No matching artifacts"
      description="Change the search or filters."
    />
  ) : (
    <EmptyState title={empty.title} description={empty.description} />
  );
}

type RowSlot = "reactions" | "manageActions" | "footnote";

/** Renders only the slots a caller supplied; `exactOptionalPropertyTypes` refuses an explicit `undefined`. */
function slotsFor(
  artifact: Artifact,
  renderers: Record<RowSlot, ((artifact: Artifact) => ReactNode) | undefined>,
): Partial<Record<RowSlot, ReactNode>> {
  return Object.fromEntries(
    Object.entries(renderers)
      .filter(([, render]) => render !== undefined)
      .map(([slot, render]) => [slot, render?.(artifact)]),
  );
}

interface Props {
  slug: string;
  artifacts: Artifact[];
  isLoading: boolean;
  /** The rows shown are the previous answer while the next one loads. */
  isRefreshing?: boolean;
  isError: boolean;
  /** A search or filter is narrowing the list, so an empty one means no match, not an empty library. */
  isFiltered?: boolean;
  onTagClick?: (tag: string) => void;
  renderArtifactActions?: (artifact: Artifact) => ReactNode;
  renderArtifactReactions?: (artifact: Artifact) => ReactNode;
  renderArtifactManageActions?: (artifact: Artifact) => ReactNode;
  renderArtifactFootnote?: (artifact: Artifact) => ReactNode;
  /** What an unfiltered empty list says. */
  empty?: EmptyCopy;
  /** When set, that artifact's row is ringed and scrolled into view (deep-link landing). */
  focusedId?: number | undefined;
}

export function ArtifactList({
  slug,
  artifacts,
  isLoading,
  isRefreshing = false,
  isError,
  isFiltered,
  onTagClick,
  renderArtifactActions,
  renderArtifactReactions,
  renderArtifactManageActions,
  renderArtifactFootnote,
  empty = NOTHING_CAPTURED,
  focusedId,
}: Readonly<Props>) {
  // Resolve contributors once for the whole page, rather than fetching per row.
  // Hooks run before the early returns below.
  const userIds = [
    ...new Set(artifacts.map((artifact) => artifact.contributorUserId)),
  ].sort((a, b) => a.localeCompare(b));
  const userById = new Map(Object.entries(useUsers(userIds).data ?? {}));
  const typeById = new Map(
    (useArtifactTypes().data ?? []).map((type) => [type.id, type]),
  );

  const strandOf = useStrandOfTags(slug);
  const paint = useStrandPaint();

  const focusRef = useRef<HTMLLIElement>(null);
  useEffect(() => {
    if (focusedId !== undefined && focusRef.current) {
      focusRef.current.scrollIntoView({ behavior: "smooth", block: "center" });
    }
  }, [focusedId, artifacts]);

  function contributorFor(artifact: Artifact): RowContributor | undefined {
    const user = userById.get(artifact.contributorUserId);
    if (!user) {
      return undefined;
    }
    return {
      name: user.displayName,
      hue: userHue(user.id),
      avatarUrl: user.avatarUrl ?? null,
    };
  }

  if (isLoading) {
    return (
      <div role="status" aria-label="Loading" className="flex flex-col gap-4">
        {[0, 1, 2, 3].map((row) => (
          <Skeleton key={row} className="h-28" />
        ))}
      </div>
    );
  }
  if (isError) {
    return (
      <p role="alert" className="text-danger-ink text-sm">
        Could not load the library.
      </p>
    );
  }
  if (artifacts.length === 0) {
    return <EmptyLibrary isFiltered={isFiltered} empty={empty} />;
  }
  const threads = artifacts.map(({ id, tags }, place) =>
    trunkThread(artifactKnot(id), place, paint(strandOf(tags))),
  );
  return (
    <ThreadField threads={threads}>
      <ul
        aria-busy={isRefreshing}
        className={cn(
          "grid gap-4 transition-opacity",
          isRefreshing && "opacity-60",
        )}
      >
        {artifacts.map((artifact) => {
          const contributor = contributorFor(artifact);
          const provenance = artifact.provenance
            ? provenanceText(artifact.provenance)
            : undefined;
          const type = typeById.get(artifact.typeId);
          return (
            <li
              key={artifact.id}
              ref={artifact.id === focusedId ? focusRef : undefined}
              className={cn(
                artifact.id === focusedId &&
                  "ring-primary ring-offset-background rounded-3xl ring-2 ring-offset-4 motion-safe:animate-[resource-in_0.35s_ease]",
              )}
            >
              <ArtifactRow
                slug={slug}
                artifact={artifact}
                strand={strandOf(artifact.tags)}
                {...(type
                  ? { typeIcon: type.icon, typeAccent: type.accentColor }
                  : {})}
                {...(contributor ? { contributor } : {})}
                {...(provenance !== undefined
                  ? { provenanceText: provenance }
                  : {})}
                {...(onTagClick ? { onTagClick } : {})}
                actions={
                  <>
                    {renderArtifactActions?.(artifact)}
                    <SaveAction
                      target={{ kind: "artifact", id: artifact.id }}
                    />
                  </>
                }
                {...slotsFor(artifact, {
                  reactions: renderArtifactReactions,
                  manageActions: renderArtifactManageActions,
                  footnote: renderArtifactFootnote,
                })}
              />
            </li>
          );
        })}
      </ul>
    </ThreadField>
  );
}
