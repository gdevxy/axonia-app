import { render } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { GuildTime } from "@/features/community/ui/home/GuildTime";
import type { Session } from "@/features/events/domain/session";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { communityFixture } from "@/test/community-fixture";
import { inQueryClient } from "@/test/query-client";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

export const PAST = aScheduledSession({
  id: 1,
  status: "HELD",
  scheduledAt: "2026-01-10T10:00:00Z",
  recordingUrl: "https://meet.example/rec",
  sections: [
    aSection({ slots: [aSlot({ id: 11, title: "Hooks", tags: ["react"] })] }),
  ],
});

export const NEXT = aScheduledSession({
  id: 2,
  scheduledAt: "2099-03-10T10:00:00Z",
  sections: [
    aSection({
      id: 5,
      slots: [
        aSlot({ id: 21, title: "Fast lists", tags: ["react"] }),
        aSlot({ id: 22, title: null, presenterUserIds: [] }),
      ],
    }),
  ],
});

/** Held at midnight in Zurich, which is still the evening before in UTC and in Los Angeles. */
export const MIDNIGHT_IN_ZURICH = {
  ...PAST,
  id: 3,
  scheduledAt: "2026-11-03T23:00:00Z",
  hasTime: false,
  seriesTimeZone: "Europe/Zurich",
};

function threaded(session: Session): ThreadedSession {
  return {
    id: session.id,
    title: session.title,
    at: session.scheduledAt,
    seriesTimeZone: session.seriesTimeZone,
    state: session.status === "HELD" ? "HELD" : "PLANNED",
    talks: [{ strand: 0, count: 1 }],
  };
}

const REACT = { key: "tag:react", name: "React", talks: 2, lastAt: null };

/** Every read behind a guild's home with these sessions, oldest first. */
export function homeRoutes(
  sessions: Session[] = [PAST, NEXT],
): Record<string, unknown> {
  const guild = "/axonia/communities/guild";
  return {
    [`${guild}/strands`]: {
      named: false,
      strands: sessions.length === 0 ? [] : [REACT],
      sessions: sessions.map(threaded),
      matching: { subjects: [["react"]], aliases: {} },
    },
    [`${guild}/schedule`]: [],
    ...Object.fromEntries(
      sessions.map((session) => [`/axonia/sessions/${session.id}`, session]),
    ),
    "POST /axonia/users/resolve": [
      { id: "bob", displayName: "Bob Stone", memberStatus: "PRESENT" },
    ],
  };
}

export function renderGuildTime(at = "/communities/guild") {
  const store = new NerveStore();
  const community = communityFixture({ slug: "guild", name: "Frontend guild" });
  const { wrapper: Client } = inQueryClient();
  render(
    <Client>
      <NerveContext value={store}>
        <MemoryRouter initialEntries={[at]}>
          <GuildTime community={community} />
        </MemoryRouter>
      </NerveContext>
    </Client>,
  );
  return store;
}
