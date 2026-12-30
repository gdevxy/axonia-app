import { useState } from "react";

import { currentUserId } from "@/auth/current-user";
import { useStrandPaint } from "@/components/woven/strand-paint";
import type { Thread } from "@/components/woven/thread";
import { ThreadField } from "@/components/woven/ThreadField";
import {
  byLetter,
  type GuildPerson,
  spokenSubjects,
} from "@/features/community/domain/people";
import {
  personKnot,
  subjectKnot,
} from "@/features/community/ui/people/person-knots";
import { PersonEntry } from "@/features/community/ui/people/PersonEntry";
import { SubjectKnots } from "@/features/community/ui/people/SubjectKnots";
import type { Strand } from "@/features/strands/domain/strands";
import { useMediaQuery } from "@/lib/use-media-query";

/** Past this many a reader scans by letter, and each thread gets thinner. */
const MANY = 40;

type Pointed = { strand: number } | { userId: string } | null;

function toneOf(
  pointed: Pointed,
  strand: number,
  userId: string,
): Pick<Thread, "tone"> {
  if (pointed === null) return {};
  const isMeant =
    "strand" in pointed ? pointed.strand === strand : pointed.userId === userId;
  return { tone: isMeant ? "lit" : "quiet" };
}

function usePeopleThreads(
  people: readonly GuildPerson[],
  count: number,
  pointed: Pointed,
): readonly Thread[] {
  const paint = useStrandPaint();
  const isSideBySide = useMediaQuery("(min-width: 1024px)");
  if (!isSideBySide) return [];
  return people.flatMap(({ userId, subjects }) =>
    subjects.map((index) => ({
      id: `${subjectKnot(index)}-${personKnot(userId)}`,
      from: { knot: subjectKnot(index), side: "right" as const },
      to: { knot: personKnot(userId), side: "left" as const },
      rgb: paint({ index, count }).rgb,
      fibres: people.length > MANY ? 7 : 14,
      spread: 20,
      ...toneOf(pointed, index, userId),
    })),
  );
}

/** Everyone, tied to the subjects they spoke on. */
export function Register({
  slug,
  people,
  strands,
  lately,
}: Readonly<{
  slug: string;
  people: readonly GuildPerson[];
  strands: readonly Strand[];
  lately: ReadonlySet<GuildPerson>;
}>) {
  const me = currentUserId();
  const [picked, setPicked] = useState<number | null>(null);
  const [pointed, setPointed] = useState<Pointed>(null);
  const subjects = spokenSubjects(people, strands);
  const isPicked = subjects.some(({ index }) => index === picked);
  const shown =
    picked !== null && isPicked
      ? people.filter((person) => person.subjects.includes(picked))
      : people;
  const threads = usePeopleThreads(shown, strands.length, pointed);

  if (people.length === 0) {
    return (
      <p className="text-muted-foreground mt-10 text-lg">
        Nobody matches this search.
      </p>
    );
  }
  const groups =
    shown.length > MANY ? byLetter(shown) : [{ letter: null, people: shown }];
  return (
    <ThreadField
      threads={threads}
      className={
        subjects.length > 0
          ? "grid grid-cols-1 gap-6 lg:grid-cols-[13rem_minmax(0,1fr)] lg:gap-x-40"
          : "grid grid-cols-1"
      }
    >
      {subjects.length > 0 && (
        <SubjectKnots
          subjects={subjects}
          count={strands.length}
          picked={picked}
          onPick={setPicked}
          onPoint={(strand) => setPointed(strand === null ? null : { strand })}
        />
      )}
      <div className="grid min-w-0 content-start gap-8">
        {groups.map(({ letter, people: held }) => (
          <section key={letter} aria-label={letter ?? "Everyone"}>
            {letter !== null && (
              <h3 className="font-display text-muted-foreground mb-2 pl-5 text-xl font-semibold">
                {letter}
              </h3>
            )}
            <ul className="grid gap-3">
              {held.map((person) => (
                <PersonEntry
                  key={person.userId}
                  slug={slug}
                  person={person}
                  strands={strands}
                  standing={{
                    isMe: person.userId === me,
                    isNew: lately.has(person),
                  }}
                  isFaint={
                    pointed !== null &&
                    "strand" in pointed &&
                    !person.subjects.includes(pointed.strand)
                  }
                  onPoint={(userId) =>
                    setPointed(userId === null ? null : { userId })
                  }
                />
              ))}
            </ul>
          </section>
        ))}
      </div>
    </ThreadField>
  );
}
