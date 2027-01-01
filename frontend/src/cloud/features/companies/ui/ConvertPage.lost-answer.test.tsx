import { onlineManager } from "@tanstack/react-query";
import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { deferred } from "@/test/deferred";
import { jsonResponse } from "@/test/fetch";

import { requestsOf } from "../company.test-helpers";
import {
  CIRCLE,
  CONVERSION,
  GUILD,
  renderConvertPage,
} from "../conversion.test-helpers";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));
vi.mock("./CompanyCeremony", () => ({
  CompanyCeremony: ({ companyName }: { companyName: string }) => (
    <p>{companyName} ceremony</p>
  ),
}));

const POST = `POST ${CONVERSION}`;
const ORGANIZATION = "/axonia/organizations/current";
const COMPANY = { ...GUILD, name: "Northwind", kind: "ENTERPRISE" };
const UNCHANGED = "Something went wrong. Nothing has changed.";
const UNKNOWN = "The outcome is unknown.";

const unavailable = () => jsonResponse({}, 503);
const unreachable = () => Promise.reject(new TypeError("Failed to fetch"));
const refused = (status: number) => () => jsonResponse({ status }, status);

const mainButton = () =>
  screen.findByRole("button", { name: /Make it a company space/ });
const lookAgain = () => screen.findByRole("button", { name: /Look again/ });

/** `reads` is what the organization answers, one after another and the last for good; the first
 *  opens the page. */
function open(post: () => unknown, ...reads: readonly (() => unknown)[]) {
  const left = [() => GUILD, ...reads];
  const { spy } = renderConvertPage({
    [POST]: post,
    [ORGANIZATION]: () => (left.length > 1 ? left.shift() : left[0])?.(),
  });
  const count = (request: string) =>
    requestsOf(spy).filter((made) => made === request).length;
  return {
    posts: () => count(POST),
    reads: () => count(`GET ${ORGANIZATION}`),
  };
}

async function convert() {
  await userEvent.click(await mainButton());
}

afterEach(() => {
  onlineManager.setOnline(true);
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("ConvertPage without an answer to the conversion", () => {
  it.each([
    ["the network failed", unreachable],
    ["the server failed", unavailable],
    ["the wait timed out", refused(408)],
    ["the answer is unreadable", () => ({})],
  ])("leads on when %s and it is a company now", async (_, post) => {
    // given
    open(post, () => COMPANY);

    // when
    await convert();

    // then
    expect(await screen.findByText("Northwind ceremony")).toBeVisible();
  });

  it("stays busy and says nothing until it knows", async () => {
    // given
    const read = deferred<Response>();
    const { posts, reads } = open(unavailable, () => read.promise);

    // when
    await convert();

    // then
    await waitFor(() => expect(reads()).toBe(2));
    expect(await mainButton()).toHaveAttribute("data-pending", "true");
    expect(screen.queryByRole("alert")).toBeNull();
    await convert();
    expect(posts()).toBe(1);

    // when
    act(() => read.resolve(jsonResponse(GUILD)));

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(UNCHANGED);
    await convert();
    expect(posts()).toBe(2);
  });

  it("says the outcome is unknown, and finds the company on a second look", async () => {
    // given
    const { posts } = open(unreachable, unreachable, () => COMPANY);
    await convert();
    expect(await screen.findByRole("alert")).toHaveTextContent(UNKNOWN);

    // when
    await userEvent.click(await lookAgain());

    // then
    expect(await screen.findByText("Northwind ceremony")).toBeVisible();
    expect(posts()).toBe(1);
  });

  it("finds the community on a second look, and hands the focus to the button", async () => {
    // given
    open(unavailable, unavailable, () => GUILD);
    await convert();

    // when
    await userEvent.click(await lookAgain());

    // then
    await waitFor(() =>
      expect(screen.getByRole("alert")).toHaveTextContent(UNCHANGED),
    );
    expect(screen.queryByRole("button", { name: /Look again/ })).toBeNull();
    expect(await mainButton()).toHaveFocus();
  });

  it("keeps the focus on a second look that fails as well", async () => {
    // given
    const { reads } = open(unavailable, unavailable);
    await convert();

    // when
    await userEvent.click(await lookAgain());

    // then
    await waitFor(() => expect(reads()).toBe(3));
    expect(await screen.findByText(UNKNOWN)).toBeVisible();
    expect(await lookAgain()).toHaveFocus();
  });

  it("does not take a refusal for an answer while the outcome is unknown", async () => {
    // given
    const answers = [unavailable, refused(404)];
    open(
      () => answers.shift()?.(),
      unavailable,
      () => COMPANY,
    );
    await convert();
    await lookAgain();

    // when
    await convert();

    // then
    expect(await screen.findByText("Northwind ceremony")).toBeVisible();
  });

  describe.each(["HUB", "ENTERPRISE"])(
    "while another organization, a %s, is open by now",
    (kind) => {
      const other = () => ({ ...CIRCLE, kind });

      it("leaves for the address after the first press", async () => {
        // given
        const { posts } = open(unreachable, other);

        // when
        await convert();

        // then
        expect(
          await screen.findByText("at /communities/guild-id"),
        ).toBeVisible();
        expect(posts()).toBe(1);
      });

      it.each([
        ["a second look", lookAgain],
        ["a second press", mainButton],
      ])("leaves for the address after %s", async (_, button) => {
        // given
        open(unreachable, unreachable, other);
        await convert();
        await lookAgain();

        // when
        await userEvent.click(await button());

        // then
        expect(
          await screen.findByText("at /communities/guild-id"),
        ).toBeVisible();
      });
    },
  );

  it("leads on by itself once the connection is back", async () => {
    // given
    open(unreachable, unreachable, () => COMPANY);
    await convert();
    await lookAgain();

    // when
    act(() => {
      onlineManager.setOnline(false);
      onlineManager.setOnline(true);
    });

    // then
    expect(await screen.findByText("Northwind ceremony")).toBeVisible();
  });

  it.each([400, 403, 409])(
    "needs no second read after a %i",
    async (status) => {
      // given
      const { reads } = open(refused(status));

      // when
      await convert();

      // then
      expect(await screen.findByRole("alert")).toHaveTextContent(
        "Nothing has changed.",
      );
      expect(reads()).toBe(1);
    },
  );
});
