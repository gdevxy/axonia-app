import { describe, expect, it } from "vitest";

import { accountSettingsGroups } from "@/components/patterns/settings-nav.account";

import { sessionsAccountPage } from "./account-page";

function labels(groups: ReturnType<typeof accountSettingsGroups>) {
  return groups.flatMap((group) => group.items.map((item) => item.label));
}

describe("sessions in the Cloud's account settings", () => {
  it("joins the Account group where it has always sat", () => {
    // when
    const groups = accountSettingsGroups({ dataRights: true }, [
      sessionsAccountPage.item,
    ]);

    // then
    expect(groups.map((group) => group.label)).toEqual(["Account"]);
    expect(labels(groups)).toEqual([
      "Profile",
      "API keys",
      "Notifications",
      "Sessions",
      "Privacy",
    ]);
  });

  it("is offered to a person with no organization", () => {
    // when
    const groups = accountSettingsGroups({ dataRights: true, orgless: true }, [
      sessionsAccountPage.item,
    ]);

    // then
    expect(labels(groups)).toEqual(["Sessions", "Privacy"]);
  });

  it("lives at sessions", () => {
    expect(sessionsAccountPage.item.path).toBe("sessions");
  });
});
