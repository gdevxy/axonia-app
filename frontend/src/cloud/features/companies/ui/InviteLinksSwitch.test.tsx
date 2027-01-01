import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { bodyOf, jsonResponse } from "@/test/fetch";

import { renderInCompany, requestsOf } from "../company.test-helpers";
import { InviteLinksSwitch } from "./InviteLinksSwitch";

const PUT = "PUT /axonia/companies/current/invite-links";

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("InviteLinksSwitch", () => {
  it("lets an Owner switch the links on", async () => {
    // given
    const { spy } = renderInCompany(<InviteLinksSwitch />, {
      company: { openedByPerson: false, inviteLinks: false },
      routes: { [PUT]: jsonResponse(null, 204) },
    });
    const control = await screen.findByRole("switch", { name: "Invite links" });
    expect(control).not.toBeChecked();

    // when
    await userEvent.click(control);

    // then
    await waitFor(() => expect(requestsOf(spy)).toContain(PUT));
    expect(bodyOf(spy, requestsOf(spy).indexOf(PUT))).toEqual({
      enabled: true,
    });
  });

  it("says that only an Owner can when refused", async () => {
    // given
    renderInCompany(<InviteLinksSwitch />, {
      routes: { [PUT]: jsonResponse({}, 403) },
    });

    // when
    await userEvent.click(
      await screen.findByRole("switch", { name: "Invite links" }),
    );

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Only an Owner can do this.",
    );
    expect(screen.getByRole("switch")).toBeChecked();
  });

  it("is absent for everybody else", async () => {
    // when
    const { container, spy } = renderInCompany(<InviteLinksSwitch />, {
      permissions: ["invite:write"],
    });

    // then
    await waitFor(() =>
      expect(requestsOf(spy)).toContain("GET /axonia/companies/current"),
    );
    expect(container).toBeEmptyDOMElement();
  });
});
