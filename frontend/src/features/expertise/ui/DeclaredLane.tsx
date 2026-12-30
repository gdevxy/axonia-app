import { X } from "lucide-react";
import { type ReactNode, useState } from "react";

import { PAGE_FRAME_LIST } from "@/components/patterns/page-frame";
import { IconButton } from "@/components/ui/IconButton";
import { Select } from "@/components/ui/Select";
import { useRemoveDeclaration } from "@/features/expertise/api/use-declarations";
import { useUnhideTag } from "@/features/expertise/api/use-expertise-prefs";
import { ALL_COMMUNITIES } from "@/features/expertise/domain/area-filter";
import { canDeclareFrom } from "@/features/expertise/domain/declared-areas";
import type {
  DeclarableCommunity,
  SelfDeclaration,
} from "@/features/expertise/domain/expertise";
import { AddDeclarationField } from "@/features/expertise/ui/AddDeclarationField";
import { AreaVisibilityButton } from "@/features/expertise/ui/AreaVisibilityButton";
import {
  declaringPanel,
  type LanePreview,
} from "@/features/expertise/ui/declaring-panel";
import { TIER_META } from "@/features/expertise/ui/tier-meta";
import { cn } from "@/lib/cn";
import { declaredOn } from "@/lib/declared-on";

interface Props {
  /** The declared-only rows to list, already scoped to the page and filtered by the toolbar. */
  declarations: SelfDeclaration[];
  /** Set on a community's page, which lists that community's declarations. */
  slug?: string | undefined;
  /** The toolbar's community lens, which only the page across communities offers. */
  communityId: number;
  /** Where the member can declare: on a community's page, that community or none. */
  declarableCommunities: DeclarableCommunity[];
  /** What others see of the member's declarations under the page's lens, and whether the member is paused. */
  preview: LanePreview;
}

interface RowProps {
  declaration: SelfDeclaration;
  showCommunity: boolean;
  isRemoving: boolean;
  onUnhide: (tag: string) => void;
  onRemove: (declaration: SelfDeclaration) => void;
}

function DeclaredRow({
  declaration,
  showCommunity,
  isRemoving,
  onUnhide,
  onRemove,
}: Readonly<RowProps>) {
  const date = `Declared ${declaredOn(declaration.declaredAt)}`;
  return (
    <div
      className={cn(
        "border-border flex min-h-16 items-center gap-3 border-t py-3",
        declaration.hidden && "opacity-60",
      )}
    >
      <span
        aria-hidden
        className={cn(
          "h-9 w-1 shrink-0 rounded-full",
          TIER_META.OPEN_TO_QUESTIONS.dotClassName,
        )}
      />
      <div className="min-w-0 flex-1">
        <p className="text-foreground font-semibold wrap-anywhere">
          {declaration.tag}
          {declaration.hidden && (
            <span className="text-muted-foreground ml-2 text-sm font-normal">
              · hidden from others
            </span>
          )}
        </p>
        <p className="text-muted-foreground mt-0.5 text-sm">
          {showCommunity ? `${declaration.communityName} · ${date}` : date}
        </p>
      </div>
      {/* A curator's merge or split can hide a declared area, and no evidence row offers it back. */}
      {declaration.hidden && (
        <AreaVisibilityButton
          tag={declaration.tag}
          community={showCommunity ? declaration.communityName : undefined}
          hidden
          onPress={() => onUnhide(declaration.tag)}
        />
      )}
      <IconButton
        label={
          showCommunity
            ? `Remove ${declaration.tag} from ${declaration.communityName}`
            : `Remove ${declaration.tag}`
        }
        tone="danger"
        isPending={isRemoving}
        onPress={() => onRemove(declaration)}
      >
        <X aria-hidden />
      </IconButton>
    </div>
  );
}

function LaneHeading({ count }: Readonly<{ count?: number }>) {
  return (
    <div className="flex items-center gap-2.5">
      <span
        aria-hidden
        className={cn(
          "size-2.5 rounded-full",
          TIER_META.OPEN_TO_QUESTIONS.dotClassName,
        )}
      />
      <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
        {TIER_META.OPEN_TO_QUESTIONS.label}
      </h2>
      {count !== undefined && (
        <span className="text-muted-foreground text-lg tabular-nums">
          {count}
        </span>
      )}
    </div>
  );
}

interface LaneProps {
  declarations: SelfDeclaration[];
  showCommunity: boolean;
  addField: ReactNode;
  preview: LanePreview;
}

/** Not collapsible like the tier lanes: it holds the add field, and a folded field goes unfound. */
function Lane({
  declarations,
  showCommunity,
  addField,
  preview,
}: Readonly<LaneProps>) {
  const remove = useRemoveDeclaration();
  const unhide = useUnhideTag();
  const panel = declaringPanel(addField, preview, !showCommunity);

  if (declarations.length === 0) {
    return panel === null ? null : (
      <section className="flex flex-col gap-4">
        <LaneHeading />
        {panel}
      </section>
    );
  }

  return (
    <section className="flex flex-col">
      <LaneHeading count={declarations.length} />
      <p className="text-muted-foreground mb-2">
        Declared, not yet shown in activity.
      </p>
      <div className={PAGE_FRAME_LIST}>
        {declarations.map((declaration) => (
          <DeclaredRow
            key={`${declaration.communityId}|${declaration.tag}`}
            declaration={declaration}
            showCommunity={showCommunity}
            isRemoving={remove.isRemoving({
              slug: declaration.communitySlug,
              tag: declaration.tag,
            })}
            onUnhide={(tag) => unhide.mutate(tag)}
            onRemove={(d) =>
              remove.mutate({ slug: d.communitySlug, tag: d.tag })
            }
          />
        ))}
      </div>
      {panel}
    </section>
  );
}

/** A non member and an archived community take no declaration, and the server's view already says so. */
function CommunityLane({
  declarations,
  slug,
  declarableCommunities,
  preview,
}: Readonly<Omit<Props, "communityId"> & { slug: string }>) {
  return (
    <Lane
      declarations={declarations}
      showCommunity={false}
      preview={preview}
      addField={
        canDeclareFrom(declarableCommunities, slug) ? (
          <AddDeclarationField slug={slug} />
        ) : null
      }
    />
  );
}

function declarableUnderLens(
  communities: DeclarableCommunity[],
  communityId: number,
) {
  return communityId === ALL_COMMUNITIES
    ? communities
    : communities.filter((community) => community.id === communityId);
}

/** Across communities the member picks where to declare, narrowed to the lens: a declaration made under another
 *  community's lens would vanish on arrival. */
function AllCommunitiesLane({
  declarations,
  communityId,
  declarableCommunities,
  preview,
}: Readonly<Omit<Props, "slug">>) {
  const [chosen, setChosen] = useState<string | null>(null);
  const options = declarableUnderLens(declarableCommunities, communityId).map(
    (community) => ({ id: community.slug, label: community.name }),
  );
  const slug =
    options.find((option) => option.id === chosen)?.id ?? options[0]?.id;
  return (
    <Lane
      declarations={declarations}
      showCommunity
      preview={preview}
      addField={
        slug === undefined ? null : (
          <AddDeclarationField
            slug={slug}
            picker={
              <Select
                label="Community to declare in"
                hideLabel
                value={slug}
                options={options}
                onChange={setChosen}
              />
            }
          />
        )
      }
    />
  );
}

export function DeclaredLane({
  declarations,
  slug,
  communityId,
  declarableCommunities,
  preview,
}: Readonly<Props>) {
  return slug === undefined ? (
    <AllCommunitiesLane
      declarations={declarations}
      communityId={communityId}
      declarableCommunities={declarableCommunities}
      preview={preview}
    />
  ) : (
    <CommunityLane
      declarations={declarations}
      slug={slug}
      declarableCommunities={declarableCommunities}
      preview={preview}
    />
  );
}
