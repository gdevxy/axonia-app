import { useParams } from "react-router-dom";

import { useMyWords } from "@/features/mentoring/api/use-mentoring";
import type { Words } from "@/features/mentoring/domain/mentoring";
import { Envelope } from "@/features/mentoring/ui/Envelope";

interface Guild {
  slug: string;
  name: string;
  entries: Words[];
}

function byGuild(words: ReadonlyArray<Words>): Guild[] {
  const groups = new Map<string, Words[]>();
  for (const entry of words) {
    groups.set(entry.communitySlug, [
      ...(groups.get(entry.communitySlug) ?? []),
      entry,
    ]);
  }
  return [...groups.entries()]
    .map(([slug, entries]) => ({
      slug,
      name: entries[0]?.communityName ?? "",
      entries,
    }))
    .sort((a, b) => a.name.localeCompare(b.name));
}

/** What mentees wrote to the member about their pairings, as envelopes under each guild. Never counted, summed or summarised. Changed words are a new envelope, sealed again. */
export function WordsFromMentees() {
  const words = useMyWords();
  const { slug: here } = useParams();
  const shown = (words.data ?? []).filter(
    (entry) => here === undefined || entry.communitySlug === here,
  );
  if (shown.length === 0) return null;
  return (
    <section className="flex flex-col gap-6">
      <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
        Words from mentees
      </h2>
      {byGuild(shown).map(({ slug, name, entries }) => (
        <div key={slug} className="flex flex-col gap-2">
          <h3 className="text-muted-foreground">{name}</h3>
          <ul className="border-border grid grid-cols-1 gap-8 border-t pt-8 sm:grid-cols-2">
            {entries.map((entry) => (
              <Envelope
                key={`${entry.pairingId}:${entry.writtenAt}`}
                words={entry}
              />
            ))}
          </ul>
        </div>
      ))}
    </section>
  );
}
