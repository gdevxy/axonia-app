import type { NerveData } from "@/components/nerve/nerve-data";

/** An invented guild. No name, title or date in it belongs to anybody. */
export const SUBJECTS = [
  "Accessibility",
  "Design system",
  "State",
  "Architecture",
  "Testing",
  "Build",
  "Performance",
  "Release",
] as const;

const SESSIONS: ReadonlyArray<readonly number[]> = [
  [3, 5],
  [1],
  [4, 2],
  [0],
  [3, 7],
  [2],
  [1, 0],
  [6],
  [5, 6],
  [7],
  [4, 1],
  [2],
  [0],
  [3, 6],
  [7],
  [4],
  [5, 2],
  [1],
  [6, 0],
  [4],
  [3],
  [1, 7],
  [6],
  [5, 4, 2, 0],
];

export const STORY: NerveData = {
  strands: SUBJECTS,
  columns: SESSIONS.map((subjects) =>
    SUBJECTS.map((_, subject) => (subjects.includes(subject) ? 1 : 0)),
  ),
  now: SESSIONS.length - 1,
};

export const LAST_SESSION = STORY.now;

export const FOLLOWED_SUBJECT = SUBJECTS.indexOf("Testing");

/** The talks of the followed subject, oldest first, by the session they were given in. */
export const FOLLOWED_TALKS = [
  { session: 2, title: "What to test, and what not", month: "February" },
  { session: 10, title: "Testing a component library", month: "June" },
  { session: 15, title: "Mocking less", month: "August" },
  { session: 19, title: "Testing without a browser", month: "October" },
  { session: 23, title: "Tests that fail at random", month: "December" },
] as const;

const MONTHS = [
  "January",
  "February",
  "March",
  "April",
  "May",
  "June",
  "July",
  "August",
  "September",
  "October",
  "November",
  "December",
] as const;

/** The month a share of the year has reached. */
export function monthAt(share: number): string {
  const index = Math.min(
    MONTHS.length - 1,
    Math.max(0, Math.floor(share * MONTHS.length)),
  );
  return MONTHS[index] ?? MONTHS[0];
}
