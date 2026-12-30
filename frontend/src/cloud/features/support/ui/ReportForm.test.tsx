import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { DETAIL_MAX } from "@/cloud/features/support/domain/report";

import { ReportForm } from "./ReportForm";

vi.mock("@/cloud/features/support/adapters/http-support-gateway", () => ({
  httpSupportGateway: { submitReport: vi.fn() },
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: undefined }),
}));

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { sub: "sub-1", email: "alice@axonia.dev" } },
  }),
}));

function renderForm() {
  const client = new QueryClient({
    defaultOptions: { mutations: { retry: false } },
  });
  render(
    <QueryClientProvider client={client}>
      <ReportForm
        category="INCIDENT"
        summary=""
        detail=""
        blocking={undefined}
        onSummaryChange={vi.fn()}
        onDetailChange={vi.fn()}
        onBlockingChange={vi.fn()}
        onSent={vi.fn()}
        onCancel={vi.fn()}
      />
    </QueryClientProvider>,
  );
}

describe("ReportForm", () => {
  /**
   * TextArea.test.tsx proves a given maxLength reaches the DOM; this proves ReportForm actually
   * hands it DETAIL_MAX. Deleting that prop from ReportForm would fail nothing without this test,
   * since nothing else pins the two together - the same revert-proof shape as the Content-Type
   * bug that shipped past both gates once already.
   */
  it("caps the detail field at DETAIL_MAX", () => {
    renderForm();

    expect(screen.getByLabelText(/what happened/i)).toHaveAttribute(
      "maxLength",
      String(DETAIL_MAX),
    );
  });
});
