import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import { TalkFacts } from "@/features/community/ui/home/TalkRow";
import { LibraryFeed } from "@/features/community/ui/LibraryFeed";
import { TopicByline } from "@/features/events/ui/TopicByline";
import type { Practitioner } from "@/features/expertise/domain/expertise";
import { ExpertiseHeader } from "@/features/expertise/ui/ExpertiseHeader";
import { PractitionerCard } from "@/features/expertise/ui/PractitionerCard";
import { SpeakerSuggestions } from "@/features/expertise/ui/SpeakerSuggestions";
import type { Artifact } from "@/features/knowledge/domain/artifact";
import { ArtifactRow } from "@/features/knowledge/ui/ArtifactRow";
import { LearnersList } from "@/features/learning/ui/LearnersList";
import { ImpactHeader } from "@/features/recognition/ui/ImpactHeader";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { ringKeys } from "../api/query-keys";

// One case per surface that draws a person: each must hand its avatar the person it draws, and
// `subject={null}` is the shape a copy from ContributionStrip would bring, so every case seeds that
// person's ring and expects it worn.

vi.mock("../adapters/http-ring-gateway", () => ({
  httpRingGateway: { resolveRings: vi.fn(() => Promise.resolve([])) },
}));

const BOB = "bob";

const practitioner: Practitioner = {
  userId: BOB,
  displayName: "Bob Lee",
  avatarUrl: null,
  orgUnit: null,
  tier: "PRACTITIONER",
  evidence: {
    presentedCount: 1,
    contributedCount: 0,
    offeredCount: 0,
    recent: [],
  },
  openToQuestions: false,
  declaredAt: null,
};

const artifact: Artifact = {
  id: 1,
  communityId: 2,
  typeId: 3,
  type: "Recording",
  title: "Hexagonal talk",
  description: "",
  url: "https://www.example.com/talk",
  tags: [],
  contributorUserId: BOB,
  loveCount: 0,
  provenance: null,
  status: "ACTIVE",
  createdAt: "2026-06-06T10:00:00Z",
  updatedAt: "2026-06-06T10:00:00Z",
};

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: { id: "bob", displayName: "Bob Lee" } }),
}));
vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: () => ({ data: undefined }),
}));
vi.mock("@/features/learning/api/use-learning", () => ({
  useLearners: () => ({
    data: [
      {
        userId: "bob",
        displayName: "Bob Lee",
        avatarUrl: null,
        declaredAt: "2026-06-06T10:00:00Z",
      },
    ],
    isLoading: false,
    isError: false,
  }),
}));
vi.mock("@/features/community/api/use-organizer", () => ({
  useIsOrganizer: () => true,
}));
vi.mock("@/features/expertise/api/use-speaker-suggestions", () => ({
  useSpeakerSuggestions: () => ({ data: [practitioner] }),
}));
vi.mock("@/features/knowledge/api/use-artifacts", () => ({
  useArtifacts: () => ({
    data: { content: [artifact] },
    isPending: false,
    isError: false,
  }),
}));
vi.mock("@/features/knowledge/api/use-artifact-types", () => ({
  useArtifactTypes: () => ({ data: [] }),
}));

const SURFACES: ReadonlyArray<[string, () => ReactElement]> = [
  [
    "a backlog topic's creator",
    () => <TopicByline userId={BOB} name="Bob Lee" user={undefined} />,
  ],
  ["the learners of an area", () => <LearnersList slug="eng" tag="rust" />],
  [
    "a practitioner card",
    () => <PractitionerCard practitioner={practitioner} term="rust" />,
  ],
  [
    "the speakers suggested to an organizer",
    () => <SpeakerSuggestions slug="eng" topicId={5} tags={["rust"]} />,
  ],
  [
    "an artifact card's contributor",
    () => <ArtifactRow slug="eng" artifact={artifact} />,
  ],
  [
    "a facepile",
    () => (
      <MemberFacepile
        members={[{ id: BOB, name: "Bob Lee", hue: "#888", src: null }]}
      />
    ),
  ],
  [
    "a talk's presenter on a guild's home",
    () => <TalkFacts presenterIds={[BOB]} people={{}} minutes={20} />,
  ],
  ["a library row's contributor", () => <LibraryFeed slug="eng" />],
  [
    "the expertise header",
    () => (
      <ExpertiseHeader
        view={{
          optedOut: false,
          paused: false,
          areas: [],
          declarations: [],
          declarableCommunities: [],
        }}
      />
    ),
  ],
  ["the impact header", () => <ImpactHeader items={[]} />],
];

function renderRinged(ui: ReactElement) {
  const client = new QueryClient();
  client.setQueryData(ringKeys.worn(BOB), "EMBER");
  return renderInEdition(
    <ThemeProvider>
      <QueryClientProvider client={client}>
        <MemoryRouter>{ui}</MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

describe("the avatar ring on every list and header that draws a person", () => {
  it.each(SURFACES)("wears the ring of the person drawn on %s", (_, ui) => {
    renderRinged(ui());

    const rings = screen.getAllByTestId("avatar-ring");
    for (const ring of rings) {
      expect(ring).toHaveAttribute("data-ring", "EMBER");
    }
  });
});
