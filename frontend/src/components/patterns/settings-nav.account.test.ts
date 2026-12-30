import { KeyRound } from "lucide-react";
import { describe, expect, it } from "vitest";

import { accountSettingsGroups } from "@/components/patterns/settings-nav.account";

const extra = { path: "extra", label: "Extra", icon: KeyRound };

function items(groups: ReturnType<typeof accountSettingsGroups>) {
  return groups.flatMap((group) => group.items);
}

function labels(groups: ReturnType<typeof accountSettingsGroups>) {
  return items(groups).map((item) => item.label);
}

describe("accountSettingsGroups", () => {
  it("offers Privacy only when data rights apply", () => {
    expect(labels(accountSettingsGroups({ dataRights: true }))).toEqual([
      "Profile",
      "API keys",
      "Notifications",
      "Privacy",
    ]);
    expect(labels(accountSettingsGroups({ dataRights: false }))).toEqual([
      "Profile",
      "API keys",
      "Notifications",
    ]);
  });

  it("paths the Account section as profile, not account", () => {
    const [account] = accountSettingsGroups({ dataRights: true });
    expect(account?.items[0]?.path).toBe("profile");
  });

  it("lists every account path relative, with no leading slash", () => {
    const paths = items(accountSettingsGroups({ dataRights: true })).map(
      (item) => item.path,
    );
    expect(paths.length).toBeGreaterThan(0);
    expect(paths.every((path) => !path.startsWith("/"))).toBe(true);
  });

  it("places a page an edition adds after Notifications and ahead of Privacy", () => {
    // when
    const actual = accountSettingsGroups({ dataRights: true }, [extra]);

    // then
    expect(actual).toHaveLength(1);
    expect(labels(actual)).toEqual([
      "Profile",
      "API keys",
      "Notifications",
      "Extra",
      "Privacy",
    ]);
  });

  it("offers a person with no organization only what needs none", () => {
    // when
    const actual = accountSettingsGroups({ dataRights: true, orgless: true }, [
      extra,
    ]);

    // then
    expect(labels(actual)).toEqual(["Extra", "Privacy"]);
  });
});
