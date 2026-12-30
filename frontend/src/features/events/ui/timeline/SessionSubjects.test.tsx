import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { SessionSubjects } from "@/features/events/ui/timeline/SessionSubjects";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { homeRoutes, PAST } from "@/test/guild-home-view";
import { renderInGuild } from "@/test/guild-session-view";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("SessionSubjects", () => {
  it("names each subject the session took up", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderInGuild(<SessionSubjects sessionId={PAST.id} />);

    // then
    expect(await screen.findByText("React")).toBeInTheDocument();
  });
});
