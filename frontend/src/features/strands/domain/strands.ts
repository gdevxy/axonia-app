import { z } from "zod";

import type { NerveData } from "@/components/nerve/nerve-data";

const strandSchema = z.object({
  /** Stable name of the subject: `area:<id>`, `tag:<tag>` or `rest`. */
  key: z.string(),
  name: z.string(),
  talks: z.number().int().nonnegative(),
  lastAt: z.string().nullable(),
});

const threadedSessionSchema = z.object({
  id: z.number(),
  title: z.string().nullable(),
  at: z.string(),
  /** The zone its series runs in, null for a one-off. */
  seriesTimeZone: z.string().nullable().default(null),
  state: z.enum(["HELD", "AWAITING", "PLANNED"]),
  /** How many talks ran through each subject, by its place in `strands`; subjects without one are left out. */
  talks: z.array(
    z.object({
      strand: z.number().int().nonnegative(),
      count: z.number().int().positive(),
    }),
  ),
});

const matchingSchema = z.object({
  /** The canonical tags of each subject, in the order of `strands`; more than the strands when a guild named more. */
  subjects: z.array(z.array(z.string())),
  /** A merged spelling to the tag it stands for. */
  aliases: z.record(z.string(), z.string()),
});

export const guildStrandsSchema = z.object({
  /** Whether the guild named its subjects itself, or they were read from its tags. */
  named: z.boolean(),
  strands: z.array(strandSchema),
  sessions: z.array(threadedSessionSchema),
  /** How the server ties tags to a subject, for whatever else carries tags. */
  matching: matchingSchema.default({ subjects: [], aliases: {} }),
});

export type GuildStrands = z.infer<typeof guildStrandsSchema>;
export type Strand = z.infer<typeof strandSchema>;
export type ThreadedSession = z.infer<typeof threadedSessionSchema>;

export const REST_KEY = "rest";

/** The place of the first session still ahead, or of the last one when none is. */
export function currentColumn(sessions: readonly ThreadedSession[]): number {
  const ahead = sessions.findIndex((session) => session.state === "PLANNED");
  return ahead === -1 ? Math.max(0, sessions.length - 1) : ahead;
}

/** One column per session, oldest first; null for a guild that has not met yet. */
export function nerveOf(guild: GuildStrands): NerveData | null {
  const { strands, sessions } = guild;
  if (sessions.length === 0 || strands.length === 0) return null;
  return {
    strands: strands.map((strand) => strand.name),
    columns: sessions.map((session) => {
      const column = strands.map(() => 0);
      for (const { strand, count } of session.talks) {
        if (strand < column.length) column[strand] = count;
      }
      return column;
    }),
    now: currentColumn(sessions),
  };
}

const QUIET_AFTER_DAYS = 150;
const DAY_MS = 86_400_000;

/** A subject the guild has not talked about for a long while. */
export function isQuiet(strand: Strand, now: Date): boolean {
  return (
    strand.lastAt !== null &&
    now.getTime() - new Date(strand.lastAt).getTime() >
      QUIET_AFTER_DAYS * DAY_MS
  );
}
