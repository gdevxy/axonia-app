import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

import type { ScheduleEntry } from "@/features/events/domain/schedule";
import type { Topic } from "@/features/events/domain/topic";
import { PlanTopicDialog } from "@/features/events/ui/PlanTopicDialog";

const { notify, present, queue, schedule } = vi.hoisted(() => ({
  notify: vi.fn(),
  present: vi.fn(),
  queue: vi.fn(),
  schedule: vi.fn(),
}));
const mutation = (mutate: unknown) => ({
  mutate,
  isPending: false,
  error: null,
});
vi.mock(import("@/components/ui/notice-queue"), async (importOriginal) => ({
  ...(await importOriginal()),
  notify,
}));
vi.mock("@/features/events/api/use-backlog-pull", () => ({
  usePresentFromBacklog: (_slug: string, session: number, section: number) =>
    mutation((input: object, { onSuccess }: { onSuccess: () => void }) => {
      present(session, section, input);
      onSuccess();
    }),
  useQueueTopic: (_slug: string, session: number, section: number) =>
    mutation((input: object) => {
      queue(session, section, input);
    }),
}));
vi.mock("@/features/events/api/use-schedule", () => ({
  useSchedule: schedule,
}));

const TOPIC = {
  id: 4,
  title: "Reading a flame graph",
  description: "On a real trace",
  speakerUserIds: [],
} as unknown as Topic;

function sessions(...ids: number[]): { data: ScheduleEntry[] } {
  const data = ids.map((id) => ({
    sessionId: id,
    status: "SCHEDULED",
    virtual: false,
    displayTitle: `Session ${id}`,
    scheduledAt: new Date(Date.now() + id * 864e5).toISOString(),
    seriesTimeZone: null,
    sections: [
      {
        id: id * 10,
        sessionId: id,
        title: null,
        sectionType: "Talks",
        durationMinutes: 60,
        slots: [],
      },
    ],
  }));
  return { data: data as unknown as ScheduleEntry[] };
}

async function open(canLeaveOpen: boolean) {
  const user = userEvent.setup({ delay: null });
  render(
    <MemoryRouter>
      <PlanTopicDialog slug="guild" topic={TOPIC} canLeaveOpen={canLeaveOpen} />
    </MemoryRouter>,
  );
  await user.click(
    screen.getByRole("button", { name: "Plan Reading a flame graph" }),
  );
  return user;
}

beforeEach(() => {
  vi.clearAllMocks();
  schedule.mockReturnValue(sessions(1, 2));
});

it("puts the idea on the next session, given by whoever plans it", async () => {
  // given
  const user = await open(false);
  expect(screen.queryByRole("radio")).not.toBeInTheDocument();

  // when
  await user.click(screen.getByRole("button", { name: "Plan it" }));

  // then
  expect(present).toHaveBeenCalledExactlyOnceWith(
    1,
    10,
    expect.objectContaining({
      topicId: 4,
      title: "Reading a flame graph",
      notes: "On a real trace",
    }),
  );
});

it("dates a session on the clock of its series, before and after planning", async () => {
  // given
  schedule.mockReturnValue({
    data: sessions(1).data.map((entry) => ({
      ...entry,
      scheduledAt: "2099-11-03T23:00:00Z",
      seriesTimeZone: "Europe/Zurich",
    })),
  });
  const user = await open(false);
  expect(screen.getByRole("button", { name: /Session/ })).toHaveTextContent(
    "Wed 4 Nov",
  );

  // when
  await user.click(screen.getByRole("button", { name: "Plan it" }));

  // then
  expect(notify).toHaveBeenCalledExactlyOnceWith(
    "Reading a flame graph is planned for Wednesday 4 November",
    expect.anything(),
  );
});

it("lets whoever may queue leave the place free", async () => {
  // given
  const user = await open(true);

  // when
  await user.click(screen.getByRole("radio", { name: "Leave open" }));
  await user.click(screen.getByRole("button", { name: "Plan it" }));

  // then
  expect(queue).toHaveBeenCalledOnce();
  expect(present).not.toHaveBeenCalled();
});

it.each([
  ["no session is ahead", []],
  [
    "a series has only dates nobody opened",
    sessions(1).data.map((entry) => ({
      ...entry,
      sessionId: null,
      virtual: true,
      sections: entry.sections.map((section) => ({
        ...section,
        id: null,
        sessionId: null,
      })),
    })),
  ],
  [
    "the session ahead has no sections",
    sessions(1).data.map((entry) => ({ ...entry, sections: [] })),
  ],
])("says so when %s", async (_case, data) => {
  // given
  schedule.mockReturnValue({ data });

  // when
  await open(false);

  // then
  expect(
    screen.getByText(
      "No session in the next three months is open for talks yet.",
    ),
  ).toBeInTheDocument();
});
