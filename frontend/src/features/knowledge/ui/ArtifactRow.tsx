import { ExternalLink } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";

import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { TagChips } from "@/components/ui/TagChips";
import { Knot } from "@/components/woven/Knot";
import { useStrandPaint } from "@/components/woven/strand-paint";
import type { Artifact } from "@/features/knowledge/domain/artifact";
import { artifactKnot } from "@/features/knowledge/ui/artifact-knot";
import { ArtifactLink } from "@/features/knowledge/ui/ArtifactLink";
import { TypeIcon } from "@/features/knowledge/ui/type-visual";
import { useCreditTarget } from "@/features/recognition/ui/credit-targets";
import { relativeTime } from "@/lib/period";
import { useNow } from "@/lib/use-wake-at";
import { userHue } from "@/lib/user-hue";

/** The contributor as the row should show them, resolved by the list. Everything `MemberAvatar`
 *  needs to draw a person but the subject, which the artifact names itself, because a partial
 *  answer here is what put a monogram on this one row while every other surface drew the face. */
export interface RowContributor {
  name: string;
  hue: string;
  avatarUrl: string | null;
}

interface Props {
  slug: string;
  artifact: Artifact;
  /** The two fixed gestures at the row's end: love, save. */
  actions?: ReactNode;
  /** The reaction strip, before the two: it grows a chip per reaction, and wraps when it must. */
  reactions?: ReactNode;
  manageActions?: ReactNode;
  /** A strip under the row's own content. */
  footnote?: ReactNode;
  onTagClick?: (tag: string) => void;
  /** Resolved contributor identity; falls back to the raw user id. */
  contributor?: RowContributor;
  /** Resolved "series · topic (date)" provenance text; falls back to the snapshot label. */
  provenanceText?: string;
  /** The artifact type's stored Lucide icon name; falls back to keyword inference. */
  typeIcon?: string | null;
  /** The artifact type's stored accent color; falls back to the hashed hue. */
  typeAccent?: string | null;
  /** The subject the artifact belongs to, which colours the row. */
  strand?: { index: number; count: number } | null;
}

/** Where the artifact came from. `max-w-full` caps the line, so a long topic is cut short instead
 *  of setting the width of the page. */
function SourceLine({
  slug,
  artifact,
  text,
}: Readonly<{ slug: string; artifact: Artifact; text: string | undefined }>) {
  if (!artifact.provenance) {
    return null;
  }
  const label = text ?? artifact.provenance.label ?? "a session";
  return (
    <Link
      to={`/communities/${slug}/sessions/${artifact.provenance.sessionId}`}
      className="text-muted-foreground hover:text-primary-ink focus-visible:ring-focus-ring inline-flex max-w-full min-w-0 rounded-sm underline-offset-4 outline-none hover:underline focus-visible:ring-2"
    >
      <span className="truncate">From {label}</span>
    </Link>
  );
}

function OpenLinkGlyph() {
  return (
    <span
      aria-hidden
      className="text-primary-ink ml-1 inline-block align-[-1px]"
    >
      <ExternalLink size={13} />
    </span>
  );
}

/** The three things `MemberAvatar` needs from a contributor, resolved together so the card cannot
 *  answer two of them. Extracted rather than inlined because `complexity: 10` counts every `??`. */
function contributorOf(
  contributor: RowContributor | undefined,
  userId: string,
): RowContributor {
  if (contributor) {
    return contributor;
  }
  return { name: userId, hue: userHue(userId), avatarUrl: null };
}

export function ArtifactRow({
  slug,
  artifact,
  actions,
  reactions,
  manageActions,
  footnote,
  onTagClick,
  contributor,
  provenanceText,
  typeIcon,
  typeAccent,
  strand = null,
}: Readonly<Props>) {
  const person = contributorOf(contributor, artifact.contributorUserId);
  const now = useNow();
  const paint = useStrandPaint();
  const avatarRef = useCreditTarget(
    { contributionType: "ARTIFACT_CAPTURED", contributionId: artifact.id },
    artifact.contributorUserId,
  );

  return (
    <article
      style={paint(strand).style}
      className="group grid grid-cols-[auto_minmax(0,1fr)] gap-3 md:gap-9"
    >
      <Knot
        name={artifactKnot(artifact.id)}
        className="mt-3.5 size-11 md:mt-0 md:size-13 md:self-center"
      >
        <TypeIcon
          typeId={artifact.typeId}
          label={artifact.type}
          icon={typeIcon}
          accentColor={typeAccent}
          size={22}
          className="bg-transparent p-0"
        />
      </Knot>
      <div className="woven-card woven-card-live flex min-w-0 flex-col gap-2.5 p-4 md:flex-row md:gap-8 md:px-6 md:py-5">
        <div className="flex min-w-0 flex-1 flex-col gap-2.5">
          <div>
            <ArtifactLink
              artifactId={artifact.id}
              url={artifact.url}
              className="text-foreground hover:text-primary-ink text-xl font-semibold tracking-[-0.015em] wrap-anywhere underline-offset-4 hover:underline md:text-[1.375rem]"
            >
              {artifact.title}
              <OpenLinkGlyph />
            </ArtifactLink>
          </div>

          <div className="text-muted-foreground flex flex-wrap items-center gap-x-4 gap-y-1.5 text-sm">
            <span className="text-strand-ink font-semibold">
              {artifact.type}
            </span>
            <SourceLine slug={slug} artifact={artifact} text={provenanceText} />
            <span className="inline-flex min-w-0 items-center gap-1.5">
              <MemberAvatar
                name={person.name}
                hue={person.hue}
                subject={artifact.contributorUserId}
                src={person.avatarUrl}
                className="size-6 rounded-full text-xs"
                ref={avatarRef}
              />
              <span>
                {person.name},{" "}
                <span className="whitespace-nowrap">
                  {relativeTime(artifact.createdAt, now)}
                </span>
              </span>
            </span>
          </div>

          {artifact.description !== "" && (
            <p className="text-muted-foreground line-clamp-2 max-w-[68ch] text-base">
              {artifact.description}
            </p>
          )}

          <TagChips tags={artifact.tags} onTagClick={onTagClick} />

          {footnote}
        </div>
        <div className="-my-1 -ml-2.5 flex flex-wrap items-center gap-1 md:-mr-2 md:ml-0 md:max-w-[45%] md:shrink-0 md:justify-end md:self-center">
          {manageActions && (
            <div className="max-md:order-last">{manageActions}</div>
          )}
          {reactions}
          {actions}
        </div>
      </div>
    </article>
  );
}
