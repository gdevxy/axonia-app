import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSectionTypes } from "@/features/events/api/use-section-types";
import type { Session } from "@/features/events/domain/session";
import type { SessionMode } from "@/features/events/ui/session-mode";
import {
  programmeShows,
  SessionProgramme,
} from "@/features/events/ui/SessionProgramme";
import { aScheduledSession, aSection } from "@/test/session-fixture";

const add = vi.hoisted(() => ({
  mutate:
    vi.fn<
      (
        section: unknown,
        options: { onSuccess: (session: Session) => void },
      ) => void
    >(),
  isPending: false,
  error: null as Error | null,
}));

vi.mock("@/features/events/api/use-section-types", () => ({
  useSectionTypes: vi.fn(),
}));
vi.mock("@/features/events/api/use-session-structure", () => ({
  useAddSection: () => add,
}));
vi.mock("@/features/events/ui/RunSheet", () => ({
  RunSheet: ({ foot }: { foot?: ReactNode }) => (
    <div>
      <p>the run sheet</p>
      {foot}
    </div>
  ),
}));
vi.mock("@/features/events/ui/SlotDialog", () => ({
  SlotDialog: ({
    mode,
    section,
    isOpen,
  }: {
    mode: string;
    section: { id: number };
    isOpen: boolean;
  }) =>
    isOpen ? (
      <p>
        {mode} a talk in {section.id}
      </p>
    ) : null,
}));

const ICE_BREAKER = {
  id: 1,
  label: "Ice Breaker",
  expectsPresenter: false,
  icon: null,
  accentColor: null,
};
const DEEP_DIVE = {
  ...ICE_BREAKER,
  id: 2,
  label: "Deep Dive",
  expectsPresenter: true,
};

function givenSectionTypes(...data: (typeof DEEP_DIVE)[]) {
  vi.mocked(useSectionTypes).mockReturnValue({
    data,
    errorUpdateCount: 0,
    isFetching: false,
    refetch: vi.fn(),
  } as never);
}

function renderProgramme(
  session: Session,
  {
    mode = "contribute",
    canEditStructure = true,
    onStarted = vi.fn(),
  }: {
    mode?: SessionMode;
    canEditStructure?: boolean;
    onStarted?: () => void;
  } = {},
) {
  return render(
    <SessionProgramme
      slug="dojo"
      session={session}
      mode={mode}
      canEditStructure={canEditStructure}
      onStarted={onStarted}
    />,
  );
}

async function pick(button: string, type: string) {
  const user = userEvent.setup({ delay: null });
  await user.click(screen.getByRole("button", { name: button }));
  await user.click(await screen.findByRole("menuitem", { name: type }));
}

function whenTheSectionIsAdded(planned: Session) {
  add.mutate.mockImplementation((_, options) => options.onSuccess(planned));
}

const WITH_A_SECTION = aScheduledSession({
  sections: [aSection({ id: 31, slots: [] })],
});

beforeEach(() => {
  add.mutate.mockReset();
  add.error = null;
  givenSectionTypes(ICE_BREAKER, DEEP_DIVE);
});

describe("SessionProgramme", () => {
  it("takes the focus before the talk form opens, so closing it leads back here", async () => {
    renderProgramme(aScheduledSession());
    await pick("Add a talk", "Deep Dive");
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "Add a talk" })).toHaveFocus(),
    );

    act(() => add.mutate.mock.lastCall?.[1].onSuccess(WITH_A_SECTION));

    expect(screen.getByRole("group", { name: "Programme" })).toHaveFocus();
  });

  it("adds the first talk to a session nobody planned", async () => {
    whenTheSectionIsAdded(WITH_A_SECTION);
    renderProgramme(aScheduledSession());
    expect(screen.getByText("No talk is planned yet.")).toBeInTheDocument();

    await pick("Add a talk", "Deep Dive");

    expect(add.mutate).toHaveBeenCalledWith(
      { sectionTypeId: 2, title: null, durationMinutes: null },
      expect.anything(),
    );
    expect(screen.getByText("add a talk in 31")).toBeInTheDocument();
  });

  it("offers a talk only the section types that hold one", async () => {
    renderProgramme(aScheduledSession());

    await userEvent.click(screen.getByRole("button", { name: "Add a talk" }));

    expect(
      (await screen.findAllByRole("menuitem")).map((item) => item.textContent),
    ).toEqual(["Deep Dive"]);
  });

  it("offers a talk every section type when none is said to hold one", async () => {
    givenSectionTypes(ICE_BREAKER);
    renderProgramme(aScheduledSession());

    await userEvent.click(screen.getByRole("button", { name: "Add a talk" }));

    expect(
      await screen.findByRole("menuitem", { name: "Ice Breaker" }),
    ).toBeInTheDocument();
  });

  it("adds a section without asking for a talk", async () => {
    whenTheSectionIsAdded(WITH_A_SECTION);
    renderProgramme(aScheduledSession());

    await pick("Add a section", "Ice Breaker");

    expect(add.mutate).toHaveBeenCalledOnce();
    expect(screen.queryByText(/a talk in/)).not.toBeInTheDocument();
  });

  it("adds a further section under the ones already there", () => {
    renderProgramme(WITH_A_SECTION);

    expect(screen.getByText("the run sheet")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Add a section" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Add a talk" }),
    ).not.toBeInTheDocument();
  });

  it("records the first talk of a held session and opens it for editing", async () => {
    const onStarted = vi.fn();
    whenTheSectionIsAdded(WITH_A_SECTION);
    renderProgramme(aScheduledSession({ status: "HELD" }), {
      mode: "capture",
      onStarted,
    });
    expect(screen.getByText("No talk was recorded.")).toBeInTheDocument();

    await pick("Add a talk", "Deep Dive");

    expect(onStarted).toHaveBeenCalledOnce();
    expect(screen.getByText("record a talk in 31")).toBeInTheDocument();
  });

  it("tells a member who may not plan it that nothing is planned", () => {
    renderProgramme(aScheduledSession(), { canEditStructure: false });

    expect(screen.getByText("No talk is planned yet.")).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  it("says so when the section could not be added", () => {
    add.error = new Error("refused");
    renderProgramme(aScheduledSession());

    expect(screen.getByRole("alert")).toBeInTheDocument();
  });

  it("asks for a section type when the organization has none", () => {
    givenSectionTypes();
    renderProgramme(aScheduledSession());

    expect(screen.getByText(/No section types yet/)).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});

describe("programmeShows", () => {
  const empty = aScheduledSession();
  const held = aScheduledSession({ status: "HELD" });

  it.each([
    {
      name: "an upcoming session without a section",
      session: empty,
      mode: "contribute",
      plans: false,
      shows: true,
    },
    {
      name: "a held one its reader may fill in",
      session: held,
      mode: "capture",
      plans: true,
      shows: true,
    },
    {
      name: "a held one its reader may only read",
      session: held,
      mode: "capture",
      plans: false,
      shows: false,
    },
    {
      name: "a skipped one",
      session: empty,
      mode: "readonly",
      plans: true,
      shows: false,
    },
    {
      name: "any session with a section",
      session: WITH_A_SECTION,
      mode: "readonly",
      plans: false,
      shows: true,
    },
  ] as const)("$name: $shows", ({ session, mode, plans, shows }) => {
    expect(programmeShows(session, mode, plans)).toBe(shows);
  });
});
