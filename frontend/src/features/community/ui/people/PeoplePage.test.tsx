import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { currentUserId } from "@/auth/current-user";
import { useEdition } from "@/edition-context";
import { useCommunity } from "@/features/community/api/use-communities";
import { useGuildPeople } from "@/features/community/api/use-guild-people";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import { useMayInvite } from "@/features/community/api/use-may-invite";
import type { GuildPerson } from "@/features/community/domain/people";
import { PeoplePage } from "@/features/community/ui/people/PeoplePage";
import { openSlots } from "@/open-slots";

vi.mock("@/auth/current-user", () => ({ currentUserId: vi.fn() }));
vi.mock("@/features/community/api/use-communities", () => ({
  useCommunity: vi.fn(),
}));
vi.mock("@/features/community/api/use-guild-people", () => ({
  useGuildPeople: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(),
}));
vi.mock("@/edition-context", () => ({ useEdition: vi.fn() }));
vi.mock("@/features/community/ui/community-chrome", () => ({
  useCommunityCrumbs: vi.fn(),
}));
vi.mock("@/features/community/api/use-may-invite", () => ({
  useMayInvite: vi.fn(),
}));

const LONG_AGO = "2020-01-01T00:00:00Z";
const STRANDS = [
  { key: "tag:react", name: "React", talks: 4, lastAt: LONG_AGO },
  { key: "tag:testing", name: "Testing", talks: 2, lastAt: LONG_AGO },
];

function person(overrides: Partial<GuildPerson>): GuildPerson {
  return {
    userId: overrides.name ?? "someone",
    name: "Someone",
    avatarUrl: null,
    status: "PRESENT",
    unit: "",
    role: "MEMBER",
    joinedAt: LONG_AGO,
    subjects: [],
    openOn: [],
    ...overrides,
  };
}

const ada = person({
  name: "Ada Moreau",
  role: "ORGANIZER",
  unit: "Checkout",
  subjects: [0, 1],
});
const bo = person({ name: "Bo Lind", openOn: ["kafka"] });
const chloe = person({
  name: "Chloe Park",
  joinedAt: new Date().toISOString(),
});

const read = { data: {}, errorUpdateCount: 0, isFetching: false };
const refetch = vi.fn();

function given(people: GuildPerson[] | undefined, roster: object = read) {
  vi.mocked(useGuildPeople).mockReturnValue({
    people,
    strands: STRANDS,
    roster,
    names: read,
  } as never);
}

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/communities/ring/people"]}>
      <Routes>
        <Route path="/communities/:slug/people" element={<PeoplePage />} />
      </Routes>
    </MemoryRouter>,
  );
}

const everyone = () =>
  screen.getAllByRole("listitem").map((item) => item.textContent ?? "");
const entryOf = (name: string) => {
  const register = screen.getByRole("region", { name: name.slice(0, 1) });
  return within(register).getByText(name).closest("li") as HTMLElement;
};

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(currentUserId).mockReturnValue("Bo Lind");
  vi.mocked(useCommunity).mockReturnValue({ data: { id: 1 } } as never);
  vi.mocked(useMayInvite).mockReturnValue(false);
  vi.mocked(useEdition).mockReturnValue(openSlots);
  vi.mocked(useManagementAccess).mockReturnValue({ members: false } as never);
  given([ada, bo, chloe]);
});

describe("PeoplePage", () => {
  it("counts the people and lists them under their letters", () => {
    // when
    renderPage();

    // then
    expect(
      screen.getByRole("heading", { level: 1, name: "3 people" }),
    ).toBeVisible();
    expect(
      screen
        .getAllByRole("heading", { level: 3 })
        .map((heading) => heading.textContent),
    ).toEqual(["A", "B", "C"]);
    expect(
      screen.getByText("1 person to ask, 1 new face this month"),
    ).toBeVisible();
  });

  it("says who organizes, where they work and which entry is the reader's own", () => {
    // when
    renderPage();

    // then
    expect(
      within(entryOf("Ada Moreau")).getByText("Organizer, Checkout"),
    ).toBeVisible();
    expect(within(entryOf("Bo Lind")).getByText("Me")).toBeVisible();
  });

  it("links what a person spoke about and takes questions on", () => {
    // when
    renderPage();

    // then
    const spokeAbout = within(entryOf("Ada Moreau")).getAllByRole("link");
    expect(spokeAbout.map((link) => link.textContent)).toEqual([
      "React",
      "Testing",
    ]);
    expect(
      within(entryOf("Bo Lind")).getByRole("link", { name: "kafka" }),
    ).toHaveAttribute(
      "href",
      "/communities/ring/expertise?view=search&term=kafka",
    );
  });

  it("shows whoever joined lately above the register", () => {
    // when
    renderPage();

    // then
    const faces = screen.getByRole("region", { name: "New faces" });
    expect(within(faces).getByText("Chloe Park")).toBeVisible();
    expect(within(faces).queryByText("Ada Moreau")).not.toBeInTheDocument();
  });

  it("lists people once while everybody is new", () => {
    // given
    given([chloe]);

    // when
    renderPage();

    // then
    expect(
      screen.queryByRole("region", { name: "New faces" }),
    ).not.toBeInTheDocument();
    expect(screen.getAllByText("Chloe Park")).toHaveLength(1);
  });

  it("searches names and subjects as they are typed", async () => {
    // given
    renderPage();

    // when
    await user.type(screen.getByRole("searchbox"), "testing");

    // then
    expect(entryOf("Ada Moreau")).toBeVisible();
    expect(everyone().join()).not.toContain("Bo Lind");
  });

  it("says so when nobody matches", async () => {
    // given
    renderPage();

    // when
    await user.type(screen.getByRole("searchbox"), "zzz");

    // then
    expect(screen.getByText("Nobody matches this search.")).toBeVisible();
  });

  it("narrows to the people who take questions", async () => {
    // given
    renderPage();

    // when
    await user.click(screen.getByRole("radio", { name: /To ask/ }));

    // then
    expect(entryOf("Bo Lind")).toBeVisible();
    expect(everyone().join()).not.toContain("Ada Moreau");
  });

  it("takes only whoever manages members to the roles", () => {
    // given
    vi.mocked(useManagementAccess).mockReturnValue({ members: true } as never);

    // when
    renderPage();

    // then
    expect(
      screen.getByRole("link", { name: "Members and roles" }),
    ).toHaveAttribute("href", "/communities/ring/settings/members");
  });

  it("shows a member no way into the roles or the invitation", () => {
    // when
    renderPage();

    // then
    expect(
      screen.queryByRole("link", { name: "Members and roles" }),
    ).toBeNull();
    expect(screen.queryByRole("button", { name: "Invite people" })).toBeNull();
  });

  it("opens the invitation for whoever may invite", async () => {
    // given
    vi.mocked(useMayInvite).mockReturnValue(true);
    vi.mocked(useEdition).mockReturnValue({
      ...openSlots,
      CommunityInvite: ({ isOpen }) => (isOpen ? <p>the invitation</p> : null),
    });
    renderPage();

    // when
    await user.click(screen.getByRole("button", { name: "Invite people" }));

    // then
    expect(screen.getByText("the invitation")).toBeVisible();
  });

  it("offers to try again when the roster fails to load", async () => {
    // given
    given(undefined, {
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch,
    });
    renderPage();

    // when
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the people here.",
    );
    expect(refetch).toHaveBeenCalledOnce();
  });
});
