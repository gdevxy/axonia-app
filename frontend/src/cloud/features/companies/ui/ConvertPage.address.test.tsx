import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { jsonResponse } from "@/test/fetch";

import { requestsOf } from "../company.test-helpers";
import {
  CIRCLE,
  CONVERSION,
  conversionOf,
  GUILD,
  renderConvertPage,
  ROBIN,
} from "../conversion.test-helpers";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));

const ORGANIZATION = "/axonia/organizations/current";
const CIRCLES_CONVERSION = "/axonia/hubs/circle-id/conversion";
const gone = () => jsonResponse({ status: 404 }, 404);
const mainButton = () =>
  screen.findByRole("button", { name: "Make it a company space" });

/** The organization answers `first` when the page opens and `then` from there on. */
function turning(first: unknown, then: unknown) {
  const left = [first];
  return () => left.pop() ?? then;
}

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("ConvertPage and the community its address names", () => {
  it("says which community this is", async () => {
    // when
    renderConvertPage();

    // then
    await mainButton();
    expect(screen.getByText("Platform Guild")).toBeVisible();
  });

  it("leads to the community in the address while another is open", async () => {
    // when
    const { spy } = renderConvertPage(
      { [CIRCLES_CONVERSION]: conversionOf([ROBIN]) },
      undefined,
      CIRCLE,
      GUILD.id,
    );

    // then
    expect(await screen.findByText("at /communities/guild-id")).toBeVisible();
    expect(
      requestsOf(spy).filter((made) => made.includes("conversion")),
    ).toEqual([]);
  });

  it("leaves when the press finds another community open", async () => {
    // given
    const { spy } = renderConvertPage({
      [ORGANIZATION]: turning(GUILD, CIRCLE),
      [`POST ${CONVERSION}`]: gone,
      [CIRCLES_CONVERSION]: conversionOf([ROBIN]),
    });

    // when
    await userEvent.click(await mainButton());

    // then
    expect(await screen.findByText("at /communities/guild-id")).toBeVisible();
    expect(
      requestsOf(spy).filter((made) => made.includes("circle-id")),
    ).toEqual([]);
  });

  it("leads out when the community became a company elsewhere", async () => {
    // when
    renderConvertPage({
      [ORGANIZATION]: turning(GUILD, {
        ...GUILD,
        name: "Northwind",
        kind: "ENTERPRISE",
      }),
      [CONVERSION]: gone,
    });

    // then
    expect(await screen.findByText("at /communities")).toBeVisible();
  });

  it("offers a retry when the members are missing though it is a community", async () => {
    // when
    const { spy } = renderConvertPage({ [CONVERSION]: gone });

    // then
    expect(
      await screen.findByRole("button", { name: "Try again" }),
    ).toBeVisible();
    await waitFor(() =>
      expect(
        requestsOf(spy).filter((made) => made === `GET ${ORGANIZATION}`),
      ).toHaveLength(2),
    );
  });

  it("counts one person as one", async () => {
    // when
    renderConvertPage({ [CONVERSION]: conversionOf([ROBIN]) });

    // then
    await mainButton();
    expect(screen.getByText("1 comes along")).toBeVisible();
  });
});
