import type { Edition } from "@/edition";
import { openSlots } from "@/open-slots";
import { installationVersionSlot } from "@/selfhosted/features/installation-version/installation-version-slot";
import { mailServerNotificationsCard } from "@/selfhosted/features/mail-server/notifications-card";

export const selfHostedEdition: Edition = {
  ...openSlots,
  organizationScope: "installation",
  publicRoutes: [],
  authenticatedRoutes: [],
  sessionlessPaths: [],
  notificationsCard: mailServerNotificationsCard,
  InstallationVersion: installationVersionSlot,
};
