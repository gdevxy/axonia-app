import type { LucideIcon } from "lucide-react";
import type { ComponentType, PropsWithChildren } from "react";
import type { RouteObject } from "react-router-dom";

import type {
  SettingsGroup,
  SettingsNavItem,
} from "@/components/patterns/settings-nav";
import type { PermissionGroupContribution } from "@/features/admin/domain/edition-permissions";
import type { Community } from "@/features/community/domain/community";

export type CommunityDialogProps = Readonly<{
  slug: string;
  community: Community;
  isOpen: boolean;
  onOpenChange: (isOpen: boolean) => void;
}>;

/** Inviting into a community: `Offer` shows what it wraps to whoever may invite there. */
type CommunityInviteSlot = Readonly<{
  Offer: ComponentType<PropsWithChildren<Readonly<{ slug: string }>>>;
  Dialog: ComponentType<CommunityDialogProps>;
}>;

export type MemberRemovalProps = Readonly<{ userId: string; name: string }>;

/** A card an edition puts first on the organization Notifications page. It gates itself; holders
 *  of any of `reveals` are offered the page as holders of `communication:write` are, and
 *  `permissionGroup` is what the roles matrix offers for it. */
export type NotificationsCard = Readonly<{
  Card: ComponentType;
  reveals: ReadonlyArray<string>;
  permissionGroup: PermissionGroupContribution;
}>;

/** Where a session's organization comes from: the token's `org` claim, which a session may lack
 *  until it enters one, or the installation itself, which has exactly one and no IdP to name it. */
type OrganizationScope = "token" | "installation";

export type Edition = {
  publicRoutes: RouteObject[];
  authenticatedRoutes: RouteObject[];
  settingsSections: SettingsSection[];
  accountPages: AccountPage[];
  /** Links to other sites, below help in the account menu and each opened in a new tab. */
  accountMenuItems: AccountMenuItem[];
  AvatarDecoration: ComponentType<{ subject: string }> | null;
  RootRedirect: ComponentType;
  ShellGate: ComponentType<PropsWithChildren>;
  /** Wraps every signed-in page, so a link that names another organization can enter it first. */
  LinkedOrganizationGate: ComponentType<PropsWithChildren>;
  HelpEntry: ComponentType<HelpEntryProps> | null;
  OrganizationPicker: ComponentType<OrganizationPickerProps> | null;
  CommunityInvite: CommunityInviteSlot | null;
  CommunityDeletion: ComponentType<CommunityDialogProps> | null;
  /** Ends or restores one person's membership of the organization. Offered to an Owner, never for
   *  their own account; it reads that person's membership as soon as it is mounted. */
  MemberRemoval: ComponentType<MemberRemovalProps> | null;
  /** The first thing on the communities page, above the front. It gates itself. */
  CommunitiesOpening: ComponentType | null;
  /** Renames the organization, beside its name on the tenant page. It gates itself. */
  OrganizationNaming: ComponentType | null;
  /** What an edition lets an Owner decide on the tenant page. It gates itself. */
  OrganizationControls: ComponentType | null;
  /** Wraps the organization settings, and may withhold sections through `WithheldSections`. */
  OrganizationSettingsGate: ComponentType<PropsWithChildren>;
  /** The ways out of the organization, at the foot of the tenant page. */
  OrganizationDeparture: ComponentType | null;
  /** What a member is told once about the organization, over whichever page they open first. It
   *  gates itself. */
  OrganizationNotice: ComponentType | null;
  /** The last thing on the communities page, below every shelf. */
  CommunitiesClosing: ComponentType | null;
  sessionlessPaths: ReadonlyArray<string>;
  PrivacyNotice: ComponentType | null;
  notificationsCard: NotificationsCard | null;
  organizationScope: OrganizationScope;
  /** The running version, at the foot of the account menu, and the dialog its row opens. */
  InstallationVersion: InstallationVersionSlot | null;
};

export type EditionSlots = Omit<
  Edition,
  "publicRoutes" | "authenticatedRoutes" | "sessionlessPaths"
>;

export type SettingsSection = Readonly<{
  group: SettingsGroup;
  pages: Readonly<Record<string, ComponentType>>;
  /** Set when the items join an open group rather than standing as a group of their own. */
  joins?: "people-and-access";
  /** Old paths that redirect to one of `pages`, relative like `MOVED`. */
  moved?: ReadonlyArray<readonly [string, string]>;
  /** The permissions the section's pages are gated on, offered by the roles matrix as a group of
   *  their own. An edition without the section neither offers nor knows them. */
  permissionGroup?: PermissionGroupContribution;
}>;

export type AccountPage = Readonly<{
  item: SettingsNavItem;
  Page: ComponentType;
  moved: ReadonlyArray<readonly [string, string]>;
}>;

export type AccountMenuItem = Readonly<{
  id: string;
  label: string;
  href: string;
  icon: LucideIcon;
}>;

export type OrganizationPickerProps = Readonly<{
  returnTo: string;
  layout: "select" | "list" | "groups";
}>;

type HelpEntryProps = Readonly<{
  isOpen: boolean;
  onOpenChange: (isOpen: boolean) => void;
}>;

export type InstallationVersionSlot = Readonly<{
  /** Mounted with the account menu, open or closed, so the row's state is read before it first opens. */
  Prefetch: ComponentType;
  MenuRow: ComponentType;
  AboutDialog: ComponentType<HelpEntryProps>;
}>;
