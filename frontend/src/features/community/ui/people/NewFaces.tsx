import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import type { GuildPerson } from "@/features/community/domain/people";
import { relativeTime } from "@/lib/period";
import { useNow } from "@/lib/use-wake-at";
import { userHue } from "@/lib/user-hue";

const SHOWN = 6;

/** Whoever joined lately, newest first. Absent while nobody did. */
export function NewFaces({
  people,
}: Readonly<{ people: readonly GuildPerson[] }>) {
  const now = useNow();
  if (people.length === 0) return null;
  return (
    <section aria-label="New faces" className="mt-10">
      <h2 className="font-display text-2xl font-semibold tracking-[-0.025em]">
        New faces
      </h2>
      <ul className="mt-5 grid grid-cols-2 gap-x-6 gap-y-6 sm:grid-cols-3 lg:grid-cols-6">
        {people.slice(0, SHOWN).map((person) => (
          <li key={person.userId} className="min-w-0">
            <MemberAvatar
              name={person.name}
              hue={userHue(person.userId)}
              subject={person.userId}
              src={person.avatarUrl}
              className="size-20 text-2xl"
            />
            <p className="text-foreground mt-3 leading-snug font-semibold wrap-anywhere">
              {person.name}
            </p>
            <p className="text-muted-foreground text-sm">
              Joined {relativeTime(person.joinedAt, now)}
            </p>
          </li>
        ))}
      </ul>
    </section>
  );
}
