import { useSession } from "@/features/events/api/use-session";
import { useTalkStrands } from "@/features/events/api/use-talk-strands";
import { talksOf } from "@/features/events/domain/talk-strands";
import {
  type Earlier,
  whatCameBefore,
} from "@/features/events/domain/what-came-before";
import { SessionMorphLink } from "@/features/events/ui/SessionMorphLink";
import { SessionPart } from "@/features/events/ui/SessionPart";
import { useStrands } from "@/features/strands/api/use-strands";
import type { GuildStrands } from "@/features/strands/domain/strands";
import { StrandMark } from "@/features/strands/ui/StrandMark";
import { dayInZone } from "@/lib/day-in-zone";

const DAY = { day: "numeric", month: "long", year: "numeric" } as const;

function EarlierTalk({
  slug,
  earlier,
  guild,
}: Readonly<{ slug: string; earlier: Earlier; guild: GuildStrands }>) {
  const session = useSession(earlier.sessionId).data ?? null;
  const strands = useTalkStrands(slug, session);
  const talk =
    session === null
      ? undefined
      : talksOf(session).find(
          ({ slot }) =>
            slot.title !== null &&
            strands.get(slot.id)?.index === earlier.strand,
        );
  const title = talk?.slot.title ?? session?.displayTitle ?? "Session";
  return (
    <li className="flex gap-3 py-2">
      <StrandMark
        strand={{ index: earlier.strand, count: guild.strands.length }}
      />
      <div className="min-w-0">
        <SessionMorphLink
          to={`/communities/${slug}/sessions/${earlier.sessionId}`}
          sessionId={earlier.sessionId}
          className="text-foreground text-base font-semibold break-words underline-offset-4 hover:underline"
        >
          {title}
        </SessionMorphLink>
        <p className="text-muted-foreground text-sm">
          {guild.strands[earlier.strand]?.name},{" "}
          {dayInZone(earlier.at, earlier.seriesTimeZone, "en", DAY)}
        </p>
      </div>
    </li>
  );
}

/** Where the subjects of this session were left the last time the guild took them up. */
export function WhatCameBefore({
  slug,
  sessionId,
}: Readonly<{ slug: string; sessionId: number }>) {
  const guild = useStrands(slug).data;
  if (guild === undefined) return null;
  const earlier = whatCameBefore(guild, sessionId);
  if (earlier.length === 0) return null;
  return (
    <SessionPart title="What came before">
      <ul className="grid grid-cols-1 gap-x-10 sm:grid-cols-2 lg:grid-cols-4">
        {earlier.map((one) => (
          <EarlierTalk
            key={one.strand}
            slug={slug}
            earlier={one}
            guild={guild}
          />
        ))}
      </ul>
    </SessionPart>
  );
}
