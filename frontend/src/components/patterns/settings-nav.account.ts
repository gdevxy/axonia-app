import { Bell, Bot, ShieldUser, UserRound } from "lucide-react";

import type {
  SettingsGroup,
  SettingsNavItem,
} from "@/components/patterns/settings-nav";
import { ACCOUNT_SETTINGS } from "@/components/patterns/settings-nav";

/** The account half of the settings catalogue, moved out from `settings-nav.tsx` when the two
 *  halves together crossed that file's 300-line ceiling. The shared model - the section and
 *  group types, `visibleGroups`, `toNavGroups` - stays there, alongside the organization half. */

const PROFILE: SettingsNavItem = {
  path: "profile",
  label: "Profile",
  icon: UserRound,
};

const API_KEYS: SettingsNavItem = {
  path: "api-keys",
  label: "API keys",
  icon: Bot,
};

const NOTIFICATIONS: SettingsNavItem = {
  path: "notifications",
  label: "Notifications",
  icon: Bell,
};

const PRIVACY: SettingsNavItem = {
  path: "privacy",
  label: "Privacy",
  icon: ShieldUser,
};

/** Relative, exactly like {@link ACCOUNT_SETTINGS}, and derived from the sections above rather
 *  than spelled out again: anything linking straight at one of these leaves - the notification
 *  panel's own footer - follows a rename of that path instead of quietly 404ing. */
export const ACCOUNT_NOTIFICATION_SETTINGS = `${ACCOUNT_SETTINGS}/${NOTIFICATIONS.path}`;

/** Privacy is offered only where the member, not the organization, controls the data:
 *  a hub session. Elsewhere the backend refuses both actions,
 *  so listing them would only invite a refusal. Profile, API keys and Notifications are each held
 *  per organization, so a person with no organization (`orgless`) is offered none of them.
 *  The pages an edition adds (`contributed`) sit after Notifications and ahead of Privacy. */
export function accountSettingsGroups(
  options: Readonly<{ dataRights: boolean; orgless?: boolean }>,
  contributed: ReadonlyArray<SettingsNavItem> = [],
): ReadonlyArray<SettingsGroup> {
  return [
    {
      label: "Account",
      items: [
        ...(options.orgless === true ? [] : [PROFILE, API_KEYS, NOTIFICATIONS]),
        ...contributed,
        ...(options.dataRights ? [PRIVACY] : []),
      ],
    },
  ];
}
