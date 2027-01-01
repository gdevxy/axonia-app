import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { stubClipboard } from "@/test/clipboard";
import { deferred } from "@/test/deferred";
import { jsonResponse, urlOf } from "@/test/fetch";

import {
  DAY_MS,
  renderInCompany,
  requestsOf,
  type Situation,
} from "../company.test-helpers";
import { InviteBar } from "./InviteBar";

const LINK = "/axonia/companies/current/invite-link";
const inDays = (days: number) =>
  new Date(Date.now() + days * DAY_MS - 60_000).toISOString();
const link = (code: string, days = 7) => ({
  link: { code, expiresAt: inDays(days) },
});
const urlFor = (code: string) => `${window.location.origin}/invite/${code}`;
const copy = () => screen.findByRole("button", { name: "Copy link" });

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

async function hidden(situation: Situation) {
  const { container, spy } = renderInCompany(<InviteBar />, situation);
  await waitFor(() =>
    expect(requestsOf(spy)).toContain("GET /axonia/access/me"),
  );
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(container).toBeEmptyDOMElement();
  expect(requestsOf(spy)).not.toContain(`GET ${LINK}`);
}

describe("InviteBar", () => {
  it("hides from somebody who may not invite", async () => {
    await hidden({ permissions: ["organization:delete"] });
  });

  it("hides while invite links are off", async () => {
    await hidden({ company: { inviteLinks: false } });
  });

  it("hides in a community of its own", async () => {
    await hidden({ organization: { id: "rust", name: "Rust", kind: "HUB" } });
  });

  it("says how many days the link has left", async () => {
    // when
    renderInCompany(<InviteBar />, { routes: { [LINK]: link("abc", 3) } });

    // then
    expect(
      await screen.findByText(
        "Anyone with the link can join. Expires in 3 days.",
      ),
    ).toBeVisible();
    expect(screen.getByText(urlFor("abc"))).toBeVisible();
  });

  it("copies in one click", async () => {
    // given
    const writeText = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup();
    stubClipboard({ writeText });
    const { spy } = renderInCompany(<InviteBar />, {
      routes: { [LINK]: link("abc") },
    });
    await screen.findByText(urlFor("abc"));

    // when
    await user.click(await copy());

    // then
    expect(writeText).toHaveBeenCalledExactlyOnceWith(urlFor("abc"));
    expect(requestsOf(spy)).not.toContain(`POST ${LINK}`);
  });

  it("makes a link in the same click when there is none", async () => {
    // given
    const writeText = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup();
    stubClipboard({ writeText });
    renderInCompany(<InviteBar />, {
      routes: { [LINK]: { link: null }, [`POST ${LINK}`]: link("new") },
    });
    await waitFor(async () => expect(await copy()).toBeEnabled());
    expect(screen.queryByRole("button", { name: "Reset" })).toBeNull();

    // when
    await user.click(await copy());

    // then
    await waitFor(() =>
      expect(writeText).toHaveBeenCalledExactlyOnceWith(urlFor("new")),
    );
    expect(await screen.findByText(urlFor("new"))).toBeVisible();
  });

  it("resets before showing", async () => {
    // given
    const answer = deferred<Response>();
    let shownWhenAsked: boolean | undefined;
    const { spy } = renderInCompany(<InviteBar />, {
      routes: { [LINK]: link("old") },
    });
    await screen.findByText(urlFor("old"));
    const others = spy.getMockImplementation();
    spy.mockImplementation((input, init) => {
      if (!urlOf(input).endsWith("/reset")) {
        return others?.(input, init) ?? Promise.reject(new Error("unstubbed"));
      }
      shownWhenAsked = screen.queryByText(urlFor("old")) !== null;
      return answer.promise;
    });

    // when
    await userEvent.click(screen.getByRole("button", { name: "Reset" }));

    // then
    await waitFor(() => expect(shownWhenAsked).toBeDefined());
    expect(screen.queryByText(urlFor("old"))).not.toBeInTheDocument();
    expect(await copy()).toBeDisabled();
    answer.resolve(jsonResponse(link("new")));
    expect(await screen.findByText(urlFor("new"))).toBeVisible();
  });

  it("keeps the focus through a reset and says when it is done", async () => {
    // given
    const answer = deferred<Response>();
    const { spy } = renderInCompany(<InviteBar />, {
      routes: { [LINK]: link("old") },
    });
    await screen.findByText(urlFor("old"));
    spy.mockReturnValue(answer.promise);
    const reset = screen.getByRole("button", { name: "Reset" });

    // when
    await userEvent.click(reset);
    await userEvent.click(reset);

    // then
    await waitFor(() =>
      expect(screen.queryByText(urlFor("old"))).not.toBeInTheDocument(),
    );
    expect(reset).toHaveFocus();
    expect(screen.queryByText("New link ready.")).not.toBeInTheDocument();
    answer.resolve(jsonResponse(link("new")));
    const said = await screen.findByText("New link ready.");
    expect(said).toHaveAttribute("aria-live", "polite");
    expect(reset).toHaveFocus();
    expect(
      requestsOf(spy).filter((request) => request.endsWith("/reset")),
    ).toHaveLength(1);
  });

  it("drops the reason of a failed reset once a link is made", async () => {
    // given
    const user = userEvent.setup();
    stubClipboard({ writeText: vi.fn().mockResolvedValue(undefined) });
    const reads = [link("old"), { link: null }];
    renderInCompany(<InviteBar />, {
      routes: {
        [LINK]: () => reads.shift(),
        [`POST ${LINK}/reset`]: jsonResponse({}, 500),
        [`POST ${LINK}`]: link("new"),
      },
    });
    await user.click(await screen.findByRole("button", { name: "Reset" }));
    await screen.findByRole("alert");
    await waitFor(async () => expect(await copy()).toBeEnabled());

    // when
    await user.click(await copy());

    // then
    expect(await screen.findByText(urlFor("new"))).toBeVisible();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("says why a reset failed and reads the link again", async () => {
    // given
    renderInCompany(<InviteBar />, {
      routes: {
        [LINK]: link("old"),
        [`POST ${LINK}/reset`]: jsonResponse({}, 500),
      },
    });
    await screen.findByText(urlFor("old"));

    // when
    await userEvent.click(screen.getByRole("button", { name: "Reset" }));

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Something went wrong. Please try again.",
    );
    expect(await screen.findByText(urlFor("old"))).toBeVisible();
  });

  it("offers to try again when the link could not be read", async () => {
    // when
    renderInCompany(<InviteBar />, {
      routes: { [LINK]: () => jsonResponse({}, 500) },
    });

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load the invite link.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeVisible();
    expect(screen.queryByRole("button", { name: "Copy link" })).toBeNull();
  });
});
