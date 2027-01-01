import { expect, test } from "@playwright/test";

import { shellOfCommunity, stubReads } from "../community-home";
import { lobbyItem, stubLobby } from "../lobby-support";

const LINK = "/axonia/companies/current/invite-link";
const inThreeDays = new Date(Date.now() + 3 * 86_400_000 - 60_000);
const link = (code: string) => ({
  link: { code, expiresAt: inThreeDays.toISOString() },
});

test("the lobby of a company hands out its invite link, and resets it", async ({
  page,
  context,
  baseURL,
}) => {
  // given
  let code = "firstCode";
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await stubReads(page, { ...shellOfCommunity, "/axonia/lobby/rhythm": [] });
  await stubLobby(page, {
    billboard: [],
    shelves: [{ key: "JOINED", items: [lobbyItem({ role: "MEMBER" })] }],
  });
  const answers: Record<string, () => unknown> = {
    "GET /axonia/access/me": () => ({ permissions: ["invite:write"] }),
    "GET /axonia/companies/current": () => ({
      openedByPerson: true,
      inviteLinks: true,
      companyLogin: false,
      loginConnected: false,
    }),
    [`GET ${LINK}`]: () => link(code),
    [`POST ${LINK}/reset`]: () => {
      code = "secondCode";
      return link(code);
    },
  };
  await page.route("**/axonia/**", (route) => {
    const request = route.request();
    const { pathname } = new URL(request.url());
    const answer = answers[`${request.method()} ${pathname}`];
    return answer ? route.fulfill({ json: answer() }) : route.fallback();
  });
  const bar = page.getByRole("region", { name: "Invite colleagues" });
  const copied = () => page.evaluate(() => navigator.clipboard.readText());

  // when
  await page.goto("/communities");

  // then
  await expect(bar).toContainText(
    "Anyone with the link can join. Expires in 3 days.",
  );
  await bar.getByRole("button", { name: "Copy link" }).click();
  await expect(bar.getByText("Copied", { exact: true })).toBeVisible();
  expect(await copied()).toBe(`${baseURL}/invite/firstCode`);

  // when
  await bar.getByRole("button", { name: "Reset" }).click();

  // then
  await expect(bar).toContainText("/invite/secondCode");
  await expect(bar).not.toContainText("firstCode");
  await bar.getByRole("button", { name: "Copy link" }).click();
  await expect.poll(copied).toBe(`${baseURL}/invite/secondCode`);
});
