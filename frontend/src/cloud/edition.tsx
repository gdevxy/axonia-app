import { cloudAuthenticatedRoutes } from "@/cloud/authenticated-routes";
import { coffeeMenuItem } from "@/cloud/features/coffee/menu-item";
import { CommunitiesCoffee } from "@/cloud/features/coffee/ui/CommunitiesCoffee";
import { companiesSettingsSection } from "@/cloud/features/companies/settings-section";
import { CompanyLoginGate } from "@/cloud/features/companies/ui/CompanyLoginGate";
import { CompanyWaysOut } from "@/cloud/features/companies/ui/CompanyWaysOut";
import { ConversionNotice } from "@/cloud/features/companies/ui/ConversionNotice";
import { InviteBar } from "@/cloud/features/companies/ui/InviteBar";
import { OwnerDecisions } from "@/cloud/features/companies/ui/OwnerDecisions";
import { RenameCompany } from "@/cloud/features/companies/ui/RenameCompany";
import { DeleteHubDialog } from "@/cloud/features/hubs/ui/DeleteHubDialog";
import { InviteDialog } from "@/cloud/features/hubs/ui/InviteDialog";
import { InviteOffer } from "@/cloud/features/hubs/ui/InviteOffer";
import { PrivacyNoticeLink } from "@/cloud/features/legal/ui/PrivacyNoticeLink";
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
  CommunityInvite: { Offer: InviteOffer, Dialog: InviteDialog },
  CommunityDeletion: DeleteHubDialog,
  MemberRemoval,
  OrganizationNaming: RenameCompany,
  OrganizationControls: OwnerDecisions,
  OrganizationSettingsGate: CompanyLoginGate,
  OrganizationDeparture: CompanyWaysOut,
  OrganizationNotice: ConversionNotice,
  CommunitiesOpening: InviteBar,
  CommunitiesClosing: CommunitiesCoffee,
  PrivacyNotice: PrivacyNoticeLink,
  AvatarDecoration: WornRing,
  settingsSections: [companiesSettingsSection, ssoSettingsSection],
  accountPages: [ringAccountPage, sessionsAccountPage],
  accountMenuItems: [coffeeMenuItem],
  publicRoutes: cloudPublicRoutes,
  authenticatedRoutes: cloudAuthenticatedRoutes,
  sessionlessPaths: ["/sso-test-complete"],
};
