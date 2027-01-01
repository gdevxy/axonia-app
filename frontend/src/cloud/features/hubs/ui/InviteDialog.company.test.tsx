import { screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import {
  DAY_MS,
  renderInCompany,
  requestsOf,
} from "@/cloud/features/companies/company.test-helpers";
import type { Community } from "@/features/community/domain/community";
import { signOutOfTest } from "@/test/access-token";
import { jsonResponse } from "@/test/fetch";

import { InviteDialog } from "./InviteDialog";

const LINK = "/axonia/companies/current/invite-link";
const held = (code: string) => ({
  link: { code, expiresAt: new Date(Date.now() + 2 * DAY_MS).toISOString() },
});

function openDialog(routes: Record<string, unknown>) {
  return renderInCompany(
    <InviteDialog
      slug="platform-guild"
      community={
        { slug: "platform-guild", name: "Platform Guild" } as Community
      }
      isOpen
      onOpenChange={vi.fn()}
    />,
    { routes },
  );
}

const urlFor = (code: string) =>
  `${window.location.origin}/invite/${code}?community=platform-guild`;

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("inviting into a company's community", () => {
  it("hands out the company's link, naming the community", async () => {
    // when
    const { spy } = openDialog({ [LINK]: held("abc") });

    // then
    expect(await screen.findByText(urlFor("abc"))).toBeVisible();
    expect(
      screen.getByText("Anyone with the link can join. Expires in 2 days."),
    ).toBeVisible();
    expect(requestsOf(spy)).not.toContain(`POST ${LINK}`);
  });

  it("makes the link once when there is none", async () => {
    // when
    const { spy } = openDialog({
      [LINK]: { link: null },
      [`POST ${LINK}`]: held("new"),
    });

    // then
    expect(await screen.findByText(urlFor("new"))).toBeVisible();
    expect(
      requestsOf(spy).filter((request) => request === `POST ${LINK}`),
    ).toHaveLength(1);
  });

  it("says that links are switched off", async () => {
    // when
    openDialog({ [LINK]: jsonResponse({ code: "invite_links_off" }, 409) });

    // then
    await waitFor(() =>
      expect(screen.getByRole("alert")).toHaveTextContent(
        "Invite links are switched off.",
      ),
    );
  });
});
