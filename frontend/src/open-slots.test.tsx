import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it } from "vitest";

import { openSlots } from "@/open-slots";
import { selfHostedEdition } from "@/selfhosted/edition";

describe("the open core's slots", () => {
  it("lands a member at the root on the communities list", () => {
    // given
    const { RootRedirect } = openSlots;

    // when
    render(
      <MemoryRouter initialEntries={["/"]}>
        <Routes>
          <Route path="/" element={<RootRedirect />} />
          <Route path="/communities" element={<p>communities list</p>} />
        </Routes>
      </MemoryRouter>,
    );

    // then
    expect(screen.getByText("communities list")).toBeInTheDocument();
  });

  it("renders what its shell gate wraps, and nothing else", () => {
    // given
    const { ShellGate } = openSlots;

    // when
    const { container } = render(
      <ShellGate>
        <p>shell content</p>
      </ShellGate>,
    );

    // then
    expect(container.innerHTML).toBe("<p>shell content</p>");
  });

  it("adds nothing a closed slice would", () => {
    // when
    const actual = {
      settingsSections: openSlots.settingsSections,
      accountPages: openSlots.accountPages,
      accountMenuItems: openSlots.accountMenuItems,
      AvatarDecoration: openSlots.AvatarDecoration,
      HelpEntry: openSlots.HelpEntry,
      OrganizationPicker: openSlots.OrganizationPicker,
      PrivacyNotice: openSlots.PrivacyNotice,
      organizationScope: openSlots.organizationScope,
      CommunityInvite: openSlots.CommunityInvite,
      CommunityDeletion: openSlots.CommunityDeletion,
      MemberRemoval: openSlots.MemberRemoval,
      CommunitiesOpening: openSlots.CommunitiesOpening,
      OrganizationNaming: openSlots.OrganizationNaming,
      OrganizationControls: openSlots.OrganizationControls,
      OrganizationDeparture: openSlots.OrganizationDeparture,
      OrganizationNotice: openSlots.OrganizationNotice,
      CommunitiesClosing: openSlots.CommunitiesClosing,
      notificationsCard: openSlots.notificationsCard,
      InstallationVersion: openSlots.InstallationVersion,
    };

    // then
    expect(actual).toEqual({
      settingsSections: [],
      accountPages: [],
      accountMenuItems: [],
      AvatarDecoration: null,
      HelpEntry: null,
      OrganizationPicker: null,
      PrivacyNotice: null,
      organizationScope: "token",
      CommunityInvite: null,
      CommunityDeletion: null,
      MemberRemoval: null,
      CommunitiesOpening: null,
      OrganizationNaming: null,
      OrganizationControls: null,
      OrganizationDeparture: null,
      OrganizationNotice: null,
      CommunitiesClosing: null,
      notificationsCard: null,
      InstallationVersion: null,
    });
  });

  it("Self-hosted offers no removal", () => {
    // when
    const { MemberRemoval, OrganizationDeparture } = selfHostedEdition;

    // then
    expect(MemberRemoval).toBeNull();
    expect(OrganizationDeparture).toBeNull();
  });

  it("Self-hosted never offers to make a community a company", () => {
    // when
    const { OrganizationControls, OrganizationNotice, authenticatedRoutes } =
      selfHostedEdition;

    // then
    expect(OrganizationControls).toBeNull();
    expect(OrganizationNotice).toBeNull();
    expect(
      authenticatedRoutes.filter(({ path }) => path?.includes("company")),
    ).toEqual([]);
  });

  it("Self-hosted offers no invite, no renaming and no switch, and withholds no settings", () => {
    // when
    const {
      CommunityInvite,
      CommunitiesOpening,
      OrganizationNaming,
      OrganizationControls,
      OrganizationSettingsGate,
    } = selfHostedEdition;

    // then
    expect(CommunityInvite).toBeNull();
    expect(CommunitiesOpening).toBeNull();
    expect(OrganizationNaming).toBeNull();
    expect(OrganizationControls).toBeNull();
    expect(OrganizationSettingsGate).toBe(openSlots.OrganizationSettingsGate);
  });
});
