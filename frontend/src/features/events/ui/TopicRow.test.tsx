import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render as rtlRender, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useDeleteTopic,
  useEditTopic,
  useProposeTopic,
  useUnvoteTopic,
  useVoteTopic,
} from "@/features/events/api/use-topics";
import type { Topic } from "@/features/events/domain/topic";
import { TopicRow } from "@/features/events/ui/TopicRow";
import type { User } from "@/features/identity/domain/user";

vi.mock("@/auth/current-user", () => ({ currentUserId: () => "user-3" }));
vi.mock("@/features/events/api/use-topics", () => ({
  useVoteTopic: vi.fn(),
  useUnvoteTopic: vi.fn(),
  useDeleteTopic: vi.fn(),
  useProposeTopic: vi.fn(),
  useEditTopic: vi.fn(),
}));

// TopicRow reads pending state via useIsMutating, which needs a QueryClient.
function render(ui: ReactElement) {
  const client = new QueryClient();
  return rtlRender(
    <QueryClientProvider client={client}>{ui}</QueryClientProvider>,
  );
}

const mockUseVote = vi.mocked(useVoteTopic);
const mockUseUnvote = vi.mocked(useUnvoteTopic);

const topic: Topic = {
  id: 5,
  communityId: 1,
  kind: "REQUEST",
  title: "Intro to event sourcing",
  description: "please",
  tags: [],
  proposerUserId: "user-1",
  proposerDisplayName: "Alice",
  speakerUserIds: [],
  canManageSpeakers: false,
  canClose: false,
  canReopen: false,
  voteCount: 2,
  hasVoted: false,
  canEdit: false,
  canDelete: false,
  status: "PROPOSED",
  scheduledFor: null,
  createdAt: "x",
  updatedAt: "x",
};

function person(id: string, displayName: string, avatarUrl?: string): User {
  return {
    id,
    displayName,
    email: null,
    memberStatus: "PRESENT",
    avatarIsOwn: false,
    timeZoneIsOwn: false,
    ...(avatarUrl ? { avatarUrl } : {}),
  };
}

const users: Record<string, User> = {
  "user-1": person("user-1", "Alice", "https://img/alice.png"),
  "user-2": person("user-2", "Bob Brown"),
};

const mockUseDelete = vi.mocked(useDeleteTopic);
const mockUsePropose = vi.mocked(useProposeTopic);
const mockUseEdit = vi.mocked(useEditTopic);

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  mockUseVote.mockReturnValue({ mutate: vi.fn(), isPending: false } as never);
  mockUseUnvote.mockReturnValue({ mutate: vi.fn(), isPending: false } as never);
  mockUseDelete.mockReturnValue({ mutate: vi.fn(), isPending: false } as never);
  mockUsePropose.mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
    isError: false,
  } as never);
  mockUseEdit.mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
    isError: false,
  } as never);
});

describe("TopicRow", () => {
  it("renders the title and vote count", () => {
    render(<TopicRow slug="backend-guild" topic={topic} users={{}} />);
    expect(screen.getByText("Intro to event sourcing")).toBeInTheDocument();
    expect(screen.getByText("2")).toBeInTheDocument();
  });

  it("votes when the wish is given", async () => {
    const mutate = vi.fn();
    mockUseVote.mockReturnValue({ mutate, isPending: false } as never);
    render(<TopicRow slug="backend-guild" topic={topic} users={{}} />);
    await user.click(screen.getByRole("button", { name: /^want it/i }));
    expect(mutate).toHaveBeenCalledWith(5);
  });

  it("unvotes when clicked in voted state", async () => {
    const unvoteMutate = vi.fn();
    mockUseUnvote.mockReturnValue({
      mutate: unvoteMutate,
      isPending: false,
    } as never);
    const votedTopic: Topic = { ...topic, hasVoted: true };
    render(<TopicRow slug="backend-guild" topic={votedTopic} users={{}} />);
    await user.click(screen.getByRole("button", { name: /^wanted/i }));
    expect(unvoteMutate).toHaveBeenCalledWith(5);
  });

  it("says in words that it counts who wants the talk", () => {
    // when
    render(
      <TopicRow
        slug="backend-guild"
        topic={{ ...topic, voteCount: 1 }}
        users={{}}
      />,
    );

    // then
    expect(screen.getByText("wants it")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /^want it/i })).toHaveTextContent(
      "Want it",
    );
  });

  it("leaves out a description nobody wrote", () => {
    // when
    render(
      <TopicRow
        slug="backend-guild"
        topic={{ ...topic, description: "" }}
        users={{}}
      />,
    );

    // then
    expect(screen.queryByText(/description/i)).not.toBeInTheDocument();
  });

  it("shows the subjects of the idea and the way to plan it", () => {
    // when
    render(
      <TopicRow
        slug="backend-guild"
        topic={{ ...topic, tags: ["kafka"] }}
        users={{}}
        plan={<button type="button">Plan it</button>}
      />,
    );

    // then
    expect(screen.getByText("#kafka")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Plan it" })).toBeInTheDocument();
  });

  it("opens EditTopicDialog when the edit button is clicked", async () => {
    const editTopic: Topic = { ...topic, canEdit: true };
    render(<TopicRow slug="backend-guild" topic={editTopic} users={{}} />);
    await user.click(screen.getByRole("button", { name: /^edit/i }));
    expect(screen.getByText("Save")).toBeInTheDocument();
  });

  it("opens DeleteTopicPopover when the delete button is clicked", async () => {
    const deleteTopic: Topic = { ...topic, canDelete: true };
    render(<TopicRow slug="backend-guild" topic={deleteTopic} users={{}} />);
    await user.click(screen.getByRole("button", { name: /^delete/i }));
    expect(screen.getByText(/from the ideas\?/i)).toBeInTheDocument();
  });

  it("renders the actions slot", () => {
    render(
      <TopicRow
        slug="backend-guild"
        topic={topic}
        users={{}}
        actions={<span>Custom action</span>}
      />,
    );
    expect(screen.getByText("Custom action")).toBeInTheDocument();
  });

  it("shows one kind badge and the creator's face beside the byline", () => {
    // when
    render(<TopicRow slug="backend-guild" topic={topic} users={users} />);

    // then
    expect(screen.getAllByText(/^(request|offer)$/i)).toHaveLength(1);
    const byline = screen.getByText("by").parentElement;
    expect(byline).toHaveTextContent("byAlice");
    expect(
      within(byline as HTMLElement).getByRole("img", { name: "Alice" }),
    ).toHaveAttribute("src", "https://img/alice.png");
  });

  it("invites a speaker to a talk nobody gives yet", () => {
    // when
    render(<TopicRow slug="backend-guild" topic={topic} users={users} />);

    // then
    expect(
      screen.getByRole("button", {
        name: "Add speaker to Intro to event sourcing",
      }),
    ).toBeInTheDocument();
    expect(screen.getByText("Nobody to give it yet")).toBeInTheDocument();
  });

  it("keeps edit and delete visible on a screen that cannot hover", () => {
    // when
    render(
      <TopicRow
        slug="backend-guild"
        topic={{ ...topic, canEdit: true, canDelete: true }}
        users={{}}
      />,
    );

    // then
    expect(
      screen
        .getByRole("button", { name: /^edit/i })
        .closest(String.raw`.\[\@media\(hover\:none\)\]\:opacity-100`),
    ).not.toBeNull();
  });

  it("shows the speakers of an offer as faces", () => {
    // given
    const offer: Topic = {
      ...topic,
      kind: "OFFER",
      speakerUserIds: ["user-2"],
    };

    // when
    render(<TopicRow slug="backend-guild" topic={offer} users={users} />);

    // then
    expect(
      screen.getByRole("button", { name: "Bob Brown" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Offer")).toBeInTheDocument();
  });
});
