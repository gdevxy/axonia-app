import { cloudAuthenticatedRoutes } from "@/cloud/authenticated-routes";
import { coffeeMenuItem } from "@/cloud/features/coffee/menu-item";
import { CommunitiesCoffee } from "@/cloud/features/coffee/ui/CommunitiesCoffee";
import { DeleteHubDialog } from "@/cloud/features/hubs/ui/DeleteHubDialog";
import { InviteDialog } from "@/cloud/features/hubs/ui/InviteDialog";
import { PrivacyNoticeLink } from "@/cloud/features/legal/ui/PrivacyNoticeLink";
import { LeaveCompany } from "@/cloud/features/members/ui/LeaveCompany";
import { MemberRemoval } from "@/cloud/features/members/ui/MemberRemoval";
import { OrganizationPicker } from "@/cloud/features/organizations/OrganizationPicker";
import { ringAccountPage } from "@/cloud/features/ring/account-page";
import { WornRing } from "@/cloud/features/ring/ui/WornRing";
import { sessionsAccountPage } from "@/cloud/features/sessions/account-page";
import { ssoSettingsSection } from "@/cloud/features/sso/settings-section";
import { GetHelpDialog } from "@/cloud/features/support/ui/GetHelpDialog";
import {
  CloudLinkedOrganizationGate,
  CloudRootRedirect,
  CloudShellGate,
} from "@/cloud/organization-gates";
import { cloudPublicRoutes } from "@/cloud/public-routes";
import type { Edition } from "@/edition";
import { openSlots } from "@/open-slots";

export const cloudEdition: Edition = {
  ...openSlots,
  RootRedirect: CloudRootRedirect,
  ShellGate: CloudShellGate,
  LinkedOrganizationGate: CloudLinkedOrganizationGate,
  HelpEntry: GetHelpDialog,
  OrganizationPicker,
  CommunityInvite: InviteDialog,
  CommunityDeletion: DeleteHubDialog,
  MemberRemoval,
  OrganizationDeparture: LeaveCompany,
  CommunitiesClosing: CommunitiesCoffee,
  PrivacyNotice: PrivacyNoticeLink,
  AvatarDecoration: WornRing,
  settingsSections: [ssoSettingsSection],
  accountPages: [ringAccountPage, sessionsAccountPage],
  accountMenuItems: [coffeeMenuItem],
  publicRoutes: cloudPublicRoutes,
  authenticatedRoutes: cloudAuthenticatedRoutes,
  sessionlessPaths: ["/sso-test-complete"],
};
