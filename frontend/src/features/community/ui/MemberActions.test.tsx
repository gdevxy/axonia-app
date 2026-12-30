import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { currentUserId } from "@/auth/current-user";
import type { EditionSlots } from "@/edition";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { MemberActions } from "@/features/community/ui/MemberActions";
import { openSlots } from "@/open-slots";
import { inEdition } from "@/test/edition-fixtures";
import { permissionState } from "@/test/permissions";

vi.mock("@/auth/current-user", () => ({ currentUserId: vi.fn() }));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

const mounted = vi.fn();

const WITH_REMOVAL: EditionSlots = {
  ...openSlots,
  MemberRemoval: ({ userId, name }) => {
    mounted();
    return (
      <p>
        removal of {name} ({userId})
      </p>
    );
  },
};

function currentlyIn(kind: "HUB" | "ENTERPRISE") {
  vi.mocked(useCurrentOrganization).mockReturnValue({
    data: { id: "o", name: "O", kind },
  } as never);
}

function renderActions(edition: EditionSlots = WITH_REMOVAL) {
  return render(<MemberActions userId="bob" name="Bob Lee" />, {
    wrapper: inEdition(edition),
  });
}

beforeEach(() => {
  vi.clearAllMocks();
  currentlyIn("HUB");
  vi.mocked(currentUserId).mockReturnValue("alice");
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
});

describe("MemberActions", () => {
  it("mounts the edition's removal only once the row's menu opens", async () => {
    // given
    renderActions();
    expect(mounted).not.toHaveBeenCalled();

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "Actions for Bob Lee" }),
    );

    // then
    expect(screen.getByText("removal of Bob Lee (bob)")).toBeInTheDocument();
  });

  it("has no menu in an organization of many communities", () => {
    // given
    currentlyIn("ENTERPRISE");

    // when
    const { container } = renderActions();

    // then
    expect(container).toBeEmptyDOMElement();
  });

  it("has no menu for an organizer who is not an Owner", () => {
    // given
    vi.mocked(usePermissions).mockReturnValue(
      permissionState((code) => code !== "organization:delete"),
    );

    // when
    const { container } = renderActions();

    // then
    expect(container).toBeEmptyDOMElement();
  });

  it("has no menu on the caller's own row", () => {
    // given
    vi.mocked(currentUserId).mockReturnValue("bob");

    // when
    const { container } = renderActions();

    // then
    expect(container).toBeEmptyDOMElement();
  });

  it("has no menu where the edition removes nobody", () => {
    // when
    const { container } = renderActions(openSlots);

    // then
    expect(container).toBeEmptyDOMElement();
  });
});
