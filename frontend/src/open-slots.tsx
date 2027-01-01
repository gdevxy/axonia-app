import type { PropsWithChildren } from "react";
import { Navigate } from "react-router-dom";

import type { EditionSlots } from "@/edition";

function CommunitiesRedirect() {
  return <Navigate to="/communities" replace />;
}

function PassThrough({ children }: Readonly<PropsWithChildren>) {
  return <>{children}</>;
}

export const openSlots: EditionSlots = {
  settingsSections: [],
  accountPages: [],
  accountMenuItems: [],
  AvatarDecoration: null,
  RootRedirect: CommunitiesRedirect,
  ShellGate: PassThrough,
  LinkedOrganizationGate: PassThrough,
  HelpEntry: null,
  OrganizationPicker: null,
  CommunityInvite: null,
  CommunityDeletion: null,
  MemberRemoval: null,
  CommunitiesOpening: null,
  OrganizationNaming: null,
  OrganizationControls: null,
  OrganizationSettingsGate: PassThrough,
  OrganizationDeparture: null,
  OrganizationNotice: null,
  CommunitiesClosing: null,
  PrivacyNotice: null,
  notificationsCard: null,
  organizationScope: "token",
  InstallationVersion: null,
};
