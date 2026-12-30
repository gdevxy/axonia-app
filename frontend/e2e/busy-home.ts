import { SLUG } from "./community-home";

const NO_PLACE = { location: null, joinUrl: null, joiningDetails: null };
const NEXT = "2099-03-10T10:00:00Z";

const slot = (id: number, title: string) => ({
  id,
  sectionId: 5,
  position: id,
  presenterUserIds: [],
  topicId: null,
  title,
  notes: null,
  durationMinutes: 20,
  tags: [],
});

const inTheWeave = (id: number, at: string, state: string) => ({
  id,
  title: null,
  at,
  seriesTimeZone: null,
  state,
  talks: [{ strand: 0, count: 1 }],
});

/** A home whose next session has a long name and three open talks, enough to fill a small window. */
export const busyHome: Record<string, unknown> = {
  [`/axonia/communities/${SLUG}/schedule`]: [],
  [`/axonia/communities/${SLUG}/strands`]: {
    named: true,
    strands: [{ key: "tag:kafka", name: "Kafka", talks: 2, lastAt: null }],
    matching: { subjects: [["kafka"]], aliases: {} },
    sessions: [
      inTheWeave(6, "2026-01-10T10:00:00Z", "HELD"),
      inTheWeave(7, NEXT, "PLANNED"),
    ],
  },
  "/axonia/sessions/7": {
    id: 7,
    seriesId: null,
    communityId: 1,
    status: "SCHEDULED",
    title: "Autumn session about the build every team shares",
    displayTitle: "Autumn session about the build every team shares",
    automaticTitle: "Session",
    occurrenceDate: "2099-03-10",
    scheduledAt: NEXT,
    hasTime: true,
    durationMinutes: 60,
    facilitatorUserId: "alice",
    attendeeCount: 0,
    audience: {
      recorded: false,
      attendedCount: null,
      selfAttended: false,
      people: null,
      guests: null,
    },
    notes: null,
    recordingUrl: null,
    place: NO_PLACE,
    placeOverride: NO_PLACE,
    seriesPlace: NO_PLACE,
    seriesTimeZone: null,
    sections: [
      {
        id: 5,
        sessionId: 7,
        position: 0,
        sectionTypeId: 1,
        sectionType: "Talks",
        sectionTypeIcon: null,
        sectionTypeAccentColor: null,
        title: null,
        durationMinutes: 60,
        slots: [
          slot(1, "Faster builds with remote caching"),
          slot(2, "What the incident reviews taught"),
          slot(3, "Tracing across service borders"),
        ],
      },
    ],
    createdAt: NEXT,
    updatedAt: NEXT,
    closedAt: null,
    wrapUpReleaseAt: null,
    wrapUpStatus: null,
    upcomingReleaseAt: null,
    upcomingStatus: null,
  },
};
