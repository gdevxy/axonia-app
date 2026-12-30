import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";

import { ProjectedPane } from "@/features/community/ui/home/ProjectedPane";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { inQueryClient } from "@/test/query-client";
import { aScheduleEntry, aSection, aSlot } from "@/test/session-fixture";

function renderPane(at: string, sections: ScheduleEntry["sections"] = []) {
  render(
    <MemoryRouter>
      <ProjectedPane
        slug="guild"
        at={at}
        entry={aScheduleEntry({
          virtual: true,
          sessionId: null,
          scheduledAt: null,
          hasTime: false,
          occurrenceDate: at.slice(0, 10),
          sections,
        })}
      />
    </MemoryRouter>,
    inQueryClient(),
  );
}

describe("ProjectedPane", () => {
  it("leaves the day unsaid when the date is today", () => {
    // when
    renderPane(new Date().toISOString());

    // then
    expect(screen.getByText("Today, time to be confirmed")).toBeInTheDocument();
  });

  it("says the places are free only when the date has some", () => {
    // when
    renderPane("2099-05-10T10:00:00Z", [
      aSection({ slots: [aSlot({ title: null, presenterUserIds: [] })] }),
    ]);

    // then
    expect(screen.getByText("Every place is still free.")).toBeInTheDocument();
  });

  it("names the day of a date further ahead", () => {
    // when
    renderPane("2099-05-10T10:00:00Z");

    // then
    expect(
      screen.getByText(/^In \d+ weeks, .*May 10, time to be confirmed$/),
    ).toBeInTheDocument();
  });
});
