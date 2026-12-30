import type { DndContextProps } from "@dnd-kit/core";
import { act, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { vi } from "vitest";

import {
  useCurationSuggestions,
  useCurationVocabulary,
} from "@/features/expertise/api/use-curation";
import { useExpertiseMap } from "@/features/expertise/api/use-expertise-map";
import {
  useNamedAreaActions,
  useNamedAreas,
} from "@/features/expertise/api/use-named-areas";
import { useTagDismissal } from "@/features/expertise/api/use-tag-dismissal";
import {
  useTagLifecycle,
  useTagUsage,
} from "@/features/expertise/api/use-tag-lifecycle";
import { useTagMerge } from "@/features/expertise/api/use-tag-merge";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import { TagCurationView } from "@/features/expertise/ui/TagCurationView";
import { renderInQueryClient } from "@/test/query-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

/** Shared by the curation suites; each declares its own `vi.mock` of the hook modules, this only feeds them. */

export const actions = {
  createNamedArea: vi.fn(),
  renameNamedArea: vi.fn(),
  deleteNamedArea: vi.fn(),
  placeInNamedArea: vi.fn(),
  removeFromNamedArea: vi.fn(),
  mergeInto: vi.fn(),
  splitOff: vi.fn(),
  dismissPair: vi.fn(),
  renameTag: vi.fn(),
  deleteTag: vi.fn(),
};

export const STREAMING: NamedArea = {
  id: 3,
  name: "Streaming",
  tags: ["kafka", "cobol"],
};
export const DELIVERY: NamedArea = { id: 4, name: "Delivery", tags: [] };

const VOCABULARY = [
  { canonicalTag: "kafka", variants: [], peopleCount: 4 },
  { canonicalTag: "flink", variants: [], peopleCount: 6 },
  { canonicalTag: "git", variants: [], peopleCount: 1 },
  { canonicalTag: "ddd", variants: ["ddd", "domain-driven"], peopleCount: 5 },
];

const loaded = (data: unknown) =>
  ({ data, isSuccess: true, isError: false, isLoading: false }) as never;

export function reads({
  vocabulary = VOCABULARY,
  namedAreas = [STREAMING, DELIVERY],
  suggestions = [],
  map = {
    topics: ["kafka", "flink", "git"].map((canonicalTag) => ({ canonicalTag })),
    links: [{ a: "kafka", b: "flink", weight: 2 }],
  },
}: Readonly<{
  vocabulary?: unknown;
  namedAreas?: unknown;
  suggestions?: unknown;
  map?: unknown;
}> = {}) {
  vi.mocked(useCurationVocabulary).mockReturnValue(loaded(vocabulary));
  vi.mocked(useNamedAreas).mockReturnValue(loaded(namedAreas));
  vi.mocked(useCurationSuggestions).mockReturnValue(loaded(suggestions));
  vi.mocked(useExpertiseMap).mockReturnValue(loaded(map));
  vi.mocked(useNamedAreaActions).mockReturnValue(actions);
  vi.mocked(useTagMerge).mockReturnValue(actions);
  vi.mocked(useTagDismissal).mockReturnValue(actions);
  vi.mocked(useTagLifecycle).mockReturnValue({ ...actions, isPending: false });
  vi.mocked(useTagUsage).mockReturnValue(
    loaded({
      artifacts: 3,
      topics: 2,
      talks: 0,
      declarations: 1,
      learningIntents: 0,
    }),
  );
}

export function showCuration() {
  renderInQueryClient(
    <ThemeProvider>
      <MemoryRouter>
        <TagCurationView slug="guild" />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

export const chip = (name: string | RegExp) =>
  screen.getByRole("button", { name, pressed: false });

/** Drives the drag as dnd-kit reports it; the pointer itself is the e2e's. */
export function dragWith(context: () => DndContextProps) {
  const event = (tag: string, over: string | null) =>
    ({
      active: { id: `tag:${tag}` },
      over: over === null ? null : { id: over },
    }) as never;
  return {
    lift: (tag: string) => act(() => context().onDragStart?.(event(tag, null))),
    letGo: (tag: string, over: string | null) =>
      act(() => context().onDragEnd?.(event(tag, over))),
    giveUp: (tag: string) =>
      act(() => context().onDragCancel?.(event(tag, null))),
  };
}
