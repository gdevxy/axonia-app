import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import { PrivacySettingsPage } from "@/features/privacy/ui/PrivacySettingsPage";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ user: { profile: { sub: "sub-1" } } }),
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: undefined }),
}));
vi.mock("@/features/privacy/api/use-download-export", () => ({
  useDownloadExport: () => ({ isPending: false, mutate: vi.fn() }),
  classifyDownloadError: vi.fn(),
  downloadExportErrorMessage: vi.fn(),
}));

describe("the privacy page's notice, in the Cloud", () => {
  it("links to the privacy notice in a new tab", () => {
    renderInEdition(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <PrivacySettingsPage canExport />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    const link = screen.getByRole("link", { name: /Privacy notice/ });
    expect(link).toHaveAttribute("href", "/legal/privacy");
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", expect.stringContaining("noopener"));
  });
});
