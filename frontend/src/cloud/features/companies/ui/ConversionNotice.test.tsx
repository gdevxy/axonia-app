import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { jsonResponse } from "@/test/fetch";

import { renderInCompany, requestsOf } from "../company.test-helpers";
import { GUILD } from "../conversion.test-helpers";
import { ConversionNotice } from "./ConversionNotice";

const signinRedirect = vi.hoisted(() => vi.fn(() => Promise.resolve()));
vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));

const NOTICE = "/axonia/companies/current/notice";
const TITLE = "Platform Guild now belongs to Northwind.";
const ROUTES = {
  [NOTICE]: {
    notice: { communityName: "Platform Guild", companyName: "Northwind" },
  },
  [`DELETE ${NOTICE}`]: () => jsonResponse(undefined, 204),
  "DELETE /axonia/me/membership": () => jsonResponse(undefined, 204),
};

const notice = () => screen.findByRole("dialog", { name: TITLE });

afterEach(() => {
  vi.restoreAllMocks();
  vi.clearAllMocks();
  signOutOfTest();
  localStorage.clear();
});

describe("ConversionNotice", () => {
  it("shows once and offers the way to leave", async () => {
    // given
    const { spy } = renderInCompany(<ConversionNotice />, { routes: ROUTES });
    await notice();
    expect(
      screen.getByRole("button", { name: "Leave this company" }),
    ).toBeVisible();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Close" }));

    // then
    await waitFor(() => expect(screen.queryByText(TITLE)).toBeNull());
    expect(requestsOf(spy)).toContain(`DELETE ${NOTICE}`);
  });

  it("says it otherwise when the company kept the community's name", async () => {
    // when
    renderInCompany(<ConversionNotice />, {
      routes: {
        ...ROUTES,
        [NOTICE]: {
          notice: {
            communityName: "Platform Guild",
            companyName: "Platform Guild",
          },
        },
      },
    });

    // then
    expect(
      await screen.findByRole("dialog", {
        name: "Platform Guild is now a company space.",
      }),
    ).toBeVisible();
  });

  it("asks before leaving, and returns to the notice when that is cancelled", async () => {
    // given
    const { spy } = renderInCompany(<ConversionNotice />, { routes: ROUTES });
    await notice();

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "Leave this company" }),
    );

    // then
    await screen.findByRole("alertdialog", { name: "Leave Northwind?" });
    expect(requestsOf(spy).some((made) => made.startsWith("DELETE"))).toBe(
      false,
    );

    // when
    await userEvent.click(screen.getByRole("button", { name: "Cancel" }));

    // then
    expect(await notice()).toBeVisible();
  });

  it("leaves and signs in without the company", async () => {
    // given
    renderInCompany(<ConversionNotice />, { routes: ROUTES });
    await notice();
    await userEvent.click(
      screen.getByRole("button", { name: "Leave this company" }),
    );

    // when
    await userEvent.click(await screen.findByRole("button", { name: "Leave" }));

    // then
    await waitFor(() => expect(signinRedirect).toHaveBeenCalledOnce());
  });

  it("shows nothing to somebody without a notice", async () => {
    // given
    const { spy } = renderInCompany(<ConversionNotice />, {
      routes: { [NOTICE]: { notice: null } },
    });

    // when
    await waitFor(() => expect(requestsOf(spy)).toContain(`GET ${NOTICE}`));

    // then
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("asks nothing in a community of its own", async () => {
    // when
    const { spy } = renderInCompany(<ConversionNotice />, {
      organization: GUILD,
    });

    // then
    await waitFor(() =>
      expect(requestsOf(spy)).toContain("GET /axonia/organizations/current"),
    );
    expect(requestsOf(spy)).not.toContain(`GET ${NOTICE}`);
  });
});
