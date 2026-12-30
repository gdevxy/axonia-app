import { CircleUserRound } from "lucide-react";

import { ACCOUNT_SETTINGS } from "@/components/patterns/settings-nav";
import type { AccountPage } from "@/edition";

import { RingPage } from "./ui/RingPage";

const RING_PATH = "ring";
const RING_SETTINGS = `${ACCOUNT_SETTINGS}/${RING_PATH}`;

export const ringAccountPage: AccountPage = {
  item: { path: RING_PATH, label: "Avatar ring", icon: CircleUserRound },
  Page: RingPage,
  moved: ["axonian", "standing"].map(
    (former) => [`${ACCOUNT_SETTINGS}/${former}`, RING_SETTINGS] as const,
  ),
};
