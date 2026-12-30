import type { ReactNode } from "react";

import {
  type FacepileMember,
  MemberFacepile,
} from "@/components/patterns/MemberFacepile";
import { displayNameOf } from "@/features/events/ui/SlotPresenter";
import type { User } from "@/features/identity/domain/user";
import { userHue } from "@/lib/user-hue";

const NAMES = new Intl.ListFormat("en", { style: "long", type: "conjunction" });

type People = Record<string, User>;

function faceOf(id: string, people: People): FacepileMember {
  return {
    id,
    name: displayNameOf(id, people),
    hue: userHue(id),
    src: people[id]?.avatarUrl ?? null,
  };
}

/** Who gives a talk and how long it takes, on one quiet line. */
export function TalkFacts({
  presenterIds,
  people,
  minutes,
}: Readonly<{
  presenterIds: readonly string[];
  people: People;
  minutes: number;
}>) {
  const faces = presenterIds.map((id) => faceOf(id, people));
  return (
    <span className="text-muted-foreground flex flex-wrap items-center gap-x-2 gap-y-1 text-sm">
      {faces.length > 0 && (
        <>
          <span aria-hidden>
            <MemberFacepile
              members={faces}
              size="size-7 text-xs"
              ground="page"
            />
          </span>
          <span className="min-w-0 break-words">
            {NAMES.format(faces.map(({ name }) => name))}
          </span>
        </>
      )}
      <span className="tabular-nums">{minutes} min</span>
    </span>
  );
}

/** One talk or free place. Without a title where the session above already carries it. */
export function TalkRow({
  title,
  children,
  action,
}: Readonly<{
  title: ReactNode;
  children?: ReactNode;
  action?: ReactNode;
}>) {
  return (
    <li className="flex min-w-0 flex-col gap-2 md:flex-row md:items-center">
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        {title !== null && (
          <p className="text-foreground text-lg leading-snug font-semibold tracking-[-0.012em] break-words">
            {title}
          </p>
        )}
        {children}
      </div>
      {action}
    </li>
  );
}
