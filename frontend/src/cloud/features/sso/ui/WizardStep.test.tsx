import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

describe("WizardStep", () => {
  it("names the step by its title and states what the step is for", () => {
    render(
      <WizardStep
        title="Domains"
        description="Prove the domains sign-in routes."
      >
        <p>body</p>
      </WizardStep>,
    );

    expect(screen.getByRole("region", { name: "Domains" })).toBeVisible();
    expect(screen.getByText("Prove the domains sign-in routes.")).toBeVisible();
    expect(screen.getByText("body")).toBeVisible();
  });

  // The repo's dialog footer convention, and the reason this shell exists rather than five
  // hand-rolled footers: the retreating action reads first, the advancing one lands last.
  it("puts the retreating action before the advancing one", () => {
    render(
      <WizardStep title="Domains" onBack={vi.fn()} onContinue={vi.fn()}>
        <p>body</p>
      </WizardStep>,
    );

    // The body carries no control of its own, so every button on screen is the footer's.
    const labels = screen
      .getAllByRole("button")
      .map((button) => button.textContent);
    expect(labels).toEqual(["Back", "Continue"]);
  });

  it("reports each action to its own handler", async () => {
    const onBack = vi.fn();
    const onContinue = vi.fn();
    render(
      <WizardStep title="Domains" onBack={onBack} onContinue={onContinue}>
        <p>body</p>
      </WizardStep>,
    );

    await user.click(screen.getByRole("button", { name: "Back" }));
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(onBack).toHaveBeenCalledOnce();
    expect(onContinue).toHaveBeenCalledOnce();
  });

  it("names the advancing action after what it does when a step asks it to", () => {
    render(
      <WizardStep
        title="Test sign-in"
        onContinue={vi.fn()}
        continueLabel="Finish"
      >
        <p>body</p>
      </WizardStep>,
    );

    expect(screen.getByRole("button", { name: "Finish" })).toBeVisible();
  });

  it("holds the advancing action shut while the step is unsatisfied", () => {
    const onContinue = vi.fn();
    render(
      <WizardStep title="Domains" onContinue={onContinue} isContinueDisabled>
        <p>body</p>
      </WizardStep>,
    );

    expect(screen.getByRole("button", { name: "Continue" })).toBeDisabled();
  });

  it("offers no way back from the first step", () => {
    render(
      <WizardStep title="Provider" onContinue={vi.fn()}>
        <p>body</p>
      </WizardStep>,
    );

    expect(
      screen.queryByRole("button", { name: "Back" }),
    ).not.toBeInTheDocument();
  });

  it("draws no action row at all for a step with neither action", () => {
    render(
      <WizardStep title="Domains">
        <p>body</p>
      </WizardStep>,
    );

    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
