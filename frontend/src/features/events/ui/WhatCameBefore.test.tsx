import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { WhatCameBefore } from "@/features/events/ui/WhatCameBefore";
import { stubFetchRoutes } from "@/test/fetch-routes";
import {
  homeRoutes,
  MIDNIGHT_IN_ZURICH,
  NEXT,
  PAST,
} from "@/test/guild-home-view";
import { renderInGuild } from "@/test/guild-session-view";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("WhatCameBefore", () => {
  it("leads to the last talk on the same subject", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderInGuild(<WhatCameBefore slug="guild" sessionId={NEXT.id} />);

    // then
    expect(await screen.findByRole("link", { name: "Hooks" })).toHaveAttribute(
      "href",
      `/communities/guild/sessions/${PAST.id}`,
    );
    expect(screen.getByText("React, January 10, 2026")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { level: 2, name: "What came before" }),
    ).toBeInTheDocument();
  });

  it("dates the earlier session on the clock of its series", async () => {
    // given
    stubFetchRoutes(homeRoutes([MIDNIGHT_IN_ZURICH, NEXT]));

    // when
    renderInGuild(<WhatCameBefore slug="guild" sessionId={NEXT.id} />);

    // then
    expect(
      await screen.findByText("React, November 4, 2026"),
    ).toBeInTheDocument();
  });

  it("names the session when it does not know which talk it was", async () => {
    // given
    const untagged = { ...PAST, displayTitle: "January session", sections: [] };
    stubFetchRoutes(homeRoutes([untagged, NEXT]));

    // when
    renderInGuild(<WhatCameBefore slug="guild" sessionId={NEXT.id} />);

    // then
    expect(
      await screen.findByRole("link", { name: "January session" }),
    ).toBeInTheDocument();
  });
});
