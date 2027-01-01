import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { signOutOfTest } from "@/test/access-token";
import { bodyOf, jsonResponse } from "@/test/fetch";

import { renderInCompany, requestsOf } from "../company.test-helpers";
import { DeleteCompany } from "./DeleteCompany";

const signinRedirect = vi.hoisted(() => vi.fn(() => Promise.resolve()));
vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));

const DELETE = "DELETE /axonia/companies/northwind-id";
const entry = () =>
  screen.findByRole("button", { name: "Delete this company" });

beforeEach(() => {
  signinRedirect.mockClear();
  setStoredActiveOrganizationId("northwind-id");
});

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
  localStorage.clear();
});

async function confirmWith(name: string) {
  await userEvent.click(await entry());
  await userEvent.type(
    screen.getByLabelText('Type "Northwind" to confirm'),
    name,
  );
  return screen.getByRole("button", { name: "Delete" });
}

describe("deleting a company", () => {
  it("waits for its name", async () => {
    // given
    renderInCompany(<DeleteCompany />);

    // when
    const button = await confirmWith("northwind");

    // then
    expect(button).toBeDisabled();
  });

  it("deletes it by its name and signs in without it", async () => {
    // given
    const { spy } = renderInCompany(<DeleteCompany />, {
      routes: { [DELETE]: jsonResponse(null, 204) },
    });

    // when
    await userEvent.click(await confirmWith("Northwind"));

    // then
    await waitFor(() =>
      expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
        scope: "openid profile email",
        state: { returnTo: "/" },
      }),
    );
    expect(bodyOf(spy, requestsOf(spy).indexOf(DELETE))).toEqual({
      name: "Northwind",
    });
    expect(storedActiveOrganizationId()).toBeUndefined();
  });

  it.each([
    [400, undefined, "The name does not match."],
    [403, undefined, "Only an Owner can do this."],
    [409, "company_login_connected", "Remove the company login first."],
    [409, "provisioned_company", "This company cannot be deleted here."],
  ])(
    "keeps the dialog with the reason after %s %s",
    async (status, code, reason) => {
      // given
      renderInCompany(<DeleteCompany />, {
        routes: { [DELETE]: jsonResponse({ code }, status) },
      });

      // when
      await userEvent.click(await confirmWith("Northwind"));

      // then
      expect(await screen.findByRole("alert")).toHaveTextContent(reason);
      expect(signinRedirect).not.toHaveBeenCalled();
    },
  );

  it("asks for the company login to go first", async () => {
    // when
    renderInCompany(<DeleteCompany />, {
      company: { companyLogin: true, loginConnected: true },
    });

    // then
    expect(await entry()).toBeDisabled();
    expect(screen.getByText("Remove the company login first.")).toBeVisible();
  });

  it("stays available with only a directory in use", async () => {
    // when
    renderInCompany(<DeleteCompany />, {
      company: { companyLogin: true, loginConnected: false },
    });

    // then
    expect(await entry()).toBeEnabled();
    expect(
      screen.queryByText("Remove the company login first."),
    ).not.toBeInTheDocument();
  });

  it.each([
    ["a provisioned company", { company: { openedByPerson: false } }],
    ["somebody who is no Owner", { permissions: ["invite:write"] }],
  ])("is absent for %s", async (_, situation) => {
    // when
    const { container, spy } = renderInCompany(<DeleteCompany />, situation);

    // then
    await waitFor(() =>
      expect(requestsOf(spy)).toContain("GET /axonia/companies/current"),
    );
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(container).toBeEmptyDOMElement();
  });
});
