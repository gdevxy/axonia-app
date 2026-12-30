import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api-client";

import { GetHelpDialog } from "./GetHelpDialog";

const submitReport = vi.fn<(...args: unknown[]) => Promise<unknown>>();
vi.mock("@/cloud/features/support/adapters/http-support-gateway", () => ({
  httpSupportGateway: {
    submitReport: (...args: unknown[]) => submitReport(...args),
  },
}));

// ReportForm reads the reply-to address off useMe first, then off the oidc profile - mirrors
// the shape AccountMenu.data-rights.test.tsx already uses for both.
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { sub: "sub-1", email: "alice@axonia.dev" } },
  }),
}));

function renderDialog(onOpenChange = vi.fn()) {
  const client = new QueryClient({
    defaultOptions: { mutations: { retry: false } },
  });
  render(
    <QueryClientProvider client={client}>
      <GetHelpDialog isOpen onOpenChange={onOpenChange} />
    </QueryClientProvider>,
  );
  return onOpenChange;
}

/**
 * `renderDialog` above pins `isOpen` to a constant, which is enough to prove a callback fired but
 * not enough to prove what happens across an actual close-then-reopen cycle. This wrapper gives
 * `GetHelpDialog` a real, stateful `isOpen` so a test can drive it through both.
 */
function ControlledDialog() {
  const [isOpen, setIsOpen] = useState(true);
  return (
    <>
      <button type="button" onClick={() => setIsOpen(true)}>
        reopen
      </button>
      <GetHelpDialog isOpen={isOpen} onOpenChange={setIsOpen} />
    </>
  );
}

function renderControlledDialog() {
  const client = new QueryClient({
    defaultOptions: { mutations: { retry: false } },
  });
  render(
    <QueryClientProvider client={client}>
      <ControlledDialog />
    </QueryClientProvider>,
  );
}

/** The fill sequence shared by every test that gets an incident to a submittable state. */
async function fillIncidentForm(user: ReturnType<typeof userEvent.setup>) {
  await user.click(
    screen.getByRole("button", { name: /report something broken/i }),
  );
  await user.type(
    screen.getByLabelText(/one line/i),
    "Publish blanks the page",
  );
  await user.click(screen.getByRole("radio", { name: /critical/i }));
  await user.type(
    screen.getByLabelText(/what happened/i),
    "I clicked Publish.",
  );
}

describe("GetHelpDialog", () => {
  beforeEach(() => {
    submitReport.mockReset();
    submitReport.mockResolvedValue({ reference: "AX-7FK3Q2" });
  });

  it("opens on the three routes", () => {
    renderDialog();

    expect(
      screen.getByRole("button", { name: /report something broken/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /suggest an improvement/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: /email a question/i }),
    ).toHaveAttribute(
      "href",
      expect.stringContaining("mailto:support@axonia.dev"),
    );
  });

  it("files an incident and shows the reference", async () => {
    const user = userEvent.setup({ delay: null });
    renderDialog();

    await fillIncidentForm(user);
    await user.click(screen.getByRole("button", { name: /send report/i }));

    await waitFor(() =>
      expect(screen.getByText("AX-7FK3Q2")).toBeInTheDocument(),
    );
    // Pins the exact draft shape rather than objectContaining: the gateway - not the form -
    // is the only thing allowed to attach `page`/`browser`, and objectContaining would still
    // pass if the form leaked either of them in.
    expect(submitReport).toHaveBeenCalledWith({
      category: "INCIDENT",
      blocking: "CRITICAL",
      summary: "Publish blanks the page",
      detail: "I clicked Publish.",
    });
  });

  it("asks an enhancement for no blocking level", async () => {
    const user = userEvent.setup({ delay: null });
    renderDialog();

    await user.click(
      screen.getByRole("button", { name: /suggest an improvement/i }),
    );

    // Asserts the whole blocking group is absent, not just one of its options - a group
    // rendered with an empty option list would still pass a check on "Critical" alone.
    expect(
      screen.queryByText(/how much is it blocking you/i),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole("radio")).not.toBeInTheDocument();
  });

  /**
   * The single most important behaviour in this feature. Losing somebody's bug report while telling them the bug
   * reporter is broken is the worst available first impression of it.
   */
  it("keeps the typed text when the send fails", async () => {
    submitReport.mockRejectedValue(
      new ApiError(502, "nope", "REPORT_UNDELIVERABLE"),
    );
    const user = userEvent.setup({ delay: null });
    renderDialog();

    await fillIncidentForm(user);
    await user.click(screen.getByRole("button", { name: /send report/i }));

    await waitFor(() =>
      expect(screen.getByText(/could not send that/i)).toBeInTheDocument(),
    );
    expect(screen.getByLabelText(/what happened/i)).toHaveValue(
      "I clicked Publish.",
    );
    expect(screen.getByLabelText(/one line/i)).toHaveValue(
      "Publish blanks the page",
    );
    expect(
      screen.getByRole("button", { name: /try again/i }),
    ).toBeInTheDocument();
  });

  it("tells the member where a reply will land", async () => {
    const user = userEvent.setup({ delay: null });
    renderDialog();

    await user.click(
      screen.getByRole("button", { name: /report something broken/i }),
    );

    expect(screen.getByText(/a reply will go to/i)).toBeInTheDocument();
  });

  it("closes on the mailto route without filing anything", async () => {
    const user = userEvent.setup({ delay: null });
    const onOpenChange = renderDialog();

    const mailLink = screen.getByRole("link", { name: /email a question/i });
    // jsdom cannot open a mail app; following the link only logs "Not implemented".
    mailLink.addEventListener("click", (event) => event.preventDefault());
    await user.click(mailLink);

    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(submitReport).not.toHaveBeenCalled();
  });

  /**
   * A member holding a report they have not sent yet is one stray Escape or backdrop click away
   * from losing it. The dialog stays dismissable - that trades one annoyance for another - but the
   * typed draft must survive the accidental dismissal and be there when the form is reopened.
   */
  it("keeps the typed draft, blocking level included, across an accidental dismissal and reopen", async () => {
    const user = userEvent.setup({ delay: null });
    renderControlledDialog();

    await user.click(
      screen.getByRole("button", { name: /report something broken/i }),
    );
    await user.type(
      screen.getByLabelText(/one line/i),
      "Publish blanks the page",
    );
    await user.click(screen.getByRole("radio", { name: /critical/i }));
    await user.type(
      screen.getByLabelText(/what happened/i),
      "I clicked Publish.",
    );

    await user.keyboard("{Escape}");
    expect(
      screen.queryByRole("button", { name: /report something broken/i }),
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "reopen" }));
    await user.click(
      screen.getByRole("button", { name: /report something broken/i }),
    );

    expect(screen.getByLabelText(/one line/i)).toHaveValue(
      "Publish blanks the page",
    );
    expect(screen.getByLabelText(/what happened/i)).toHaveValue(
      "I clicked Publish.",
    );
    expect(screen.getByRole("radio", { name: /critical/i })).toBeChecked();
  });

  /** The flip side of the test above: once a report is actually sent, the draft must not haunt the next visit. */
  it("does not leave stale text behind on reopen once a report was sent", async () => {
    const user = userEvent.setup({ delay: null });
    renderControlledDialog();

    await fillIncidentForm(user);
    await user.click(screen.getByRole("button", { name: /send report/i }));

    await waitFor(() =>
      expect(screen.getByText("AX-7FK3Q2")).toBeInTheDocument(),
    );
    await user.click(screen.getByRole("button", { name: /done/i }));

    await user.click(screen.getByRole("button", { name: "reopen" }));
    await user.click(
      screen.getByRole("button", { name: /report something broken/i }),
    );

    expect(screen.getByLabelText(/one line/i)).toHaveValue("");
    expect(screen.getByLabelText(/what happened/i)).toHaveValue("");
  });
});
