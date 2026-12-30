import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import type { Session } from "@/features/events/domain/session";
import { SessionActions } from "@/features/events/ui/SessionActions";
import { aScheduledSession, aSection } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-section-types", () => ({
  useSectionTypes: () => ({ data: [] }),
}));
vi.mock("@/features/events/api/use-sessions", () => ({
  useRescheduleSession: () => ({ mutate: vi.fn(), reset: vi.fn() }),
  useSkipOccurrence: () => ({ mutate: vi.fn() }),
}));
vi.mock("@/features/events/ui/SessionStructureEditor", () => ({
  SessionStructureEditor: () => <div data-testid="structure-editor" />,
}));

const scheduled: Session = aScheduledSession();

describe("SessionActions on a held session", () => {
  it("offers Edit structure on a held session that has been opened for editing, so a past session can be corrected or backfilled", async () => {
    render(
      <SessionActions
        slug="g"
        session={{ ...scheduled, status: "HELD" }}
        canEditStructure={true}
        canManage={false}
        editing={true}
      />,
    );
    await userEvent.click(
      screen.getByRole("button", { name: /session actions/i }),
    );
    expect(
      screen.getByRole("menuitem", { name: /^edit$/i }),
    ).toBeInTheDocument();
  });

  it("offers it on a held session without a section, and keeps the dialog once the first is saved", async () => {
    // given
    const held: Session = { ...scheduled, status: "HELD" };
    const actions = (session: Session) => (
      <SessionActions
        slug="g"
        session={session}
        canEditStructure
        canManage={false}
      />
    );
    const { rerender } = render(actions({ ...held, sections: [] }));
    await userEvent.click(
      screen.getByRole("button", { name: /session actions/i }),
    );
    await userEvent.click(screen.getByRole("menuitem", { name: /^edit$/i }));

    // when
    rerender(actions({ ...held, sections: [aSection()] }));

    // then
    expect(
      screen.getByRole("dialog", { name: "Edit session" }),
    ).toBeInTheDocument();
  });

  it("hides Edit structure on a held session whose Edit toggle is still off, so the kebab menu cannot restructure sections behind the toggle's back", () => {
    const { container } = render(
      <SessionActions
        slug="g"
        session={{
          ...scheduled,
          status: "HELD",
          sections: [aSection()],
        }}
        canEditStructure={true}
        canManage={false}
        editing={false}
      />,
    );
    expect(container.firstChild).toBeNull();
  });
});
