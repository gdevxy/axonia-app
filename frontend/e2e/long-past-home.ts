import { busyHome } from "./busy-home";
import { SLUG } from "./community-home";

const MONTHS = 47;
const FULL_SESSION = 45;
const SUBJECTS = ["Kafka", "Testing", "Security", "Databases", "Tracing"];

const monthly = (place: number) =>
  new Date(Date.UTC(2023, 1 + place, 14, 10)).toISOString();

const slotOf = (sectionId: number, position: number, title: string) => ({
  id: sectionId * 10 + position,
  sectionId,
  position,
  presenterUserIds: ["alice"],
  topicId: null,
  title,
  notes: null,
  durationMinutes: 5,
  tags: [],
});

const sectionOf = (id: number, sectionType: string, titles: string[]) => ({
  id,
  sessionId: FULL_SESSION,
  position: id,
  sectionTypeId: id,
  sectionType,
  sectionTypeIcon: null,
  sectionTypeAccentColor: null,
  title: null,
  durationMinutes: 20,
  slots: titles.map((title, position) => slotOf(id, position, title)),
});

const inTheWeave = (_: unknown, place: number) => ({
  id: place + 1,
  title: `Session ${String(place + 1)}`,
  at: place === MONTHS - 1 ? "2099-01-13T10:00:00Z" : monthly(place),
  seriesTimeZone: null,
  state: place === MONTHS - 1 ? "PLANNED" : "HELD",
  talks: Array.from({ length: (place % 5) + 1 }, (_talk, strand) => ({
    strand,
    count: 1,
  })),
});

/** Every session of the guild answers with the same full programme, under its own name. */
const fullSession = (id: number) => ({
  ...(busyHome["/axonia/sessions/7"] as object),
  id,
  status: id === MONTHS ? "SCHEDULED" : "HELD",
  title: `Session ${String(id)}`,
  displayTitle: `Session ${String(id)}`,
  scheduledAt: id === MONTHS ? "2099-01-13T10:00:00Z" : monthly(id - 1),
  recordingUrl: "https://meet.example/recording",
  sections: [
    sectionOf(1, "Round table", ["Incidents", "Database update"]),
    sectionOf(2, "Lightning talks", ["Faster builds", "Small findings"]),
    sectionOf(3, "Deep dive", ["Tracing across borders", "The last talk"]),
  ],
});

/** A guild that has met every month for almost four years, with a full programme each time. */
export const longPastHome: Record<string, unknown> = {
  [`/axonia/communities/${SLUG}/schedule`]: [],
  [`/axonia/communities/${SLUG}/strands`]: {
    named: true,
    strands: SUBJECTS.map((name) => ({
      key: `tag:${name.toLowerCase()}`,
      name,
      talks: 9,
      lastAt: null,
    })),
    matching: { subjects: SUBJECTS.map((s) => [s.toLowerCase()]), aliases: {} },
    sessions: Array.from({ length: MONTHS }, inTheWeave),
  },
  ...Object.fromEntries(
    Array.from({ length: MONTHS }, (_, place) => [
      `/axonia/sessions/${String(place + 1)}`,
      fullSession(place + 1),
    ]),
  ),
};
