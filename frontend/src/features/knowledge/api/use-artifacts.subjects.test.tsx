import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { expect, it, vi } from "vitest";

import { expertiseKeys } from "@/features/expertise/api/query-keys";
import {
  useEditArtifact,
  useRemoveArtifact,
} from "@/features/knowledge/api/use-artifacts";

vi.mock("@/features/knowledge/adapters/http-knowledge-gateway", () => ({
  httpKnowledgeGateway: {
    edit: vi.fn().mockResolvedValue({}),
    remove: vi.fn().mockResolvedValue(undefined),
  },
}));

it.each(["edit", "remove"])(
  "marks what a subject shows of the library stale after an artifact's %s",
  async (verb) => {
    // given
    const client = new QueryClient();
    const contributions = expertiseKeys.mapContributions("backend-guild");
    client.setQueryData(contributions, []);
    const { result } = renderHook(
      () => ({
        edit: useEditArtifact("backend-guild"),
        remove: useRemoveArtifact("backend-guild"),
      }),
      {
        wrapper: ({ children }: { children: ReactNode }) => (
          <QueryClientProvider client={client}>{children}</QueryClientProvider>
        ),
      },
    );

    // when
    if (verb === "remove") result.current.remove.mutate(1);
    else
      result.current.edit.mutate({
        id: 1,
        input: {
          title: "Renamed",
          typeId: 3,
          url: "https://example.com/talk",
        },
      });

    // then
    await waitFor(() =>
      expect(client.getQueryState(contributions)?.isInvalidated).toBe(true),
    );
  },
);
