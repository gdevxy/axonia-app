import { Fingerprint } from "lucide-react";

import type { AccountPage } from "@/edition";

import { SignedInSessionsPage } from "./ui/SignedInSessionsPage";

/**
 * Named for what Keycloak actually records - a session, reached from an address at a time - and
 * so not for a device, a browser or a place, none of which the identity provider keeps. The icon
 * follows the same rule: a monitor or a phone would promise a fact no row can state.
 */
export const sessionsAccountPage: AccountPage = {
  item: { path: "sessions", label: "Sessions", icon: Fingerprint },
  Page: SignedInSessionsPage,
  moved: [],
};
