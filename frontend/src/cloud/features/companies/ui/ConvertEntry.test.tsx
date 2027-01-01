import { screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";

import { renderInCompany, requestsOf } from "../company.test-helpers";
import { GUILD } from "../conversion.test-helpers";
import { ConvertEntry } from "./ConvertEntry";

const LINK = { name: "Make this a company space" };
const entry = (
  <MemoryRouter>
    <ConvertEntry />
  </MemoryRouter>
);

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("ConvertEntry", () => {
  it("leads an Owner of a community to the page", async () => {
    // when
    renderInCompany(entry, { organization: GUILD });

    // then
    expect(await screen.findByRole("link", LINK)).toHaveAttribute(
      "href",
      "/communities/guild-id/company-space",
    );
  });

  it.each([
    ["somebody who is no Owner", { organization: GUILD, permissions: [] }],
    ["an Owner of a company", {}],
  ])("is not shown to %s", async (_, situation) => {
    // when
    const { spy } = renderInCompany(entry, situation);

    // then
    await waitFor(() =>
      expect(requestsOf(spy)).toEqual(
        expect.arrayContaining([
          "GET /axonia/access/me",
          "GET /axonia/organizations/current",
        ]),
      ),
    );
    expect(screen.queryByRole("link", LINK)).toBeNull();
  });
});
