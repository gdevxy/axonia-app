import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type {
  ConnectionStepView,
  StepId,
  StepState,
} from "@/cloud/features/sso/domain/connection-steps";
import { ConnectionStepRail } from "@/cloud/features/sso/ui/ConnectionStepRail";

const LABELS: Record<StepId, string> = {
  provider: "Provider",
  credentials: "Credentials",
  connect: "Connect",
  domains: "Domains",
  test: "Test sign-in",
};

/** The five steps of an OIDC walk, every one open, with the named ones overridden. */
function rail(
  overrides: Partial<Record<StepId, StepState>> = {},
): readonly ConnectionStepView[] {
  return (Object.keys(LABELS) as StepId[]).map((id) => ({
    id,
    label: LABELS[id],
    state: overrides[id] ?? "open",
  }));
}

const EVERY_STEP = [
  /provider/i,
  /credentials/i,
  /connect/i,
  /domains/i,
  /test sign-in/i,
];

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

describe("ConnectionStepRail", () => {
  it("lets a completed step be revisited", async () => {
    const onSelect = vi.fn();
    render(
      <ConnectionStepRail
        steps={rail({ provider: "done" })}
        viewing="credentials"
        onSelect={onSelect}
      />,
    );

    await user.click(screen.getByRole("button", { name: /provider/i }));

    expect(onSelect).toHaveBeenCalledWith("provider");
  });

  // Nothing on the rail is ever disabled: a step not started yet is one an administrator may
  // read ahead to.
  it("keeps a step not started yet enterable, not disabled", async () => {
    const onSelect = vi.fn();
    render(
      <ConnectionStepRail
        steps={rail({ connect: "open" })}
        viewing="provider"
        onSelect={onSelect}
      />,
    );

    const connect = screen.getByRole("button", { name: /connect/i });
    expect(connect).not.toBeDisabled();

    await user.click(connect);

    expect(onSelect).toHaveBeenCalledWith("connect");
  });

  // The rail used to mark where the walk *stood*, which is a fact about outstanding work rather
  // than about where an administrator is: pressing Continue moved the card and left the accent
  // behind on a step nobody was reading any more.
  it("marks the step on screen, not the one the walk stands at", () => {
    render(
      <ConnectionStepRail
        steps={rail({ credentials: "unproved" })}
        viewing="connect"
        onSelect={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: /connect/i })).toHaveAttribute(
      "aria-current",
      "step",
    );
    expect(
      screen.getByRole("button", { name: /credentials/i }),
    ).not.toHaveAttribute("aria-current");
  });

  it("draws the step on screen apart from every other one", () => {
    render(
      <ConnectionStepRail
        steps={rail({ credentials: "unproved" })}
        viewing="connect"
        onSelect={vi.fn()}
      />,
    );

    const viewed = screen.getByRole("button", { name: /connect/i });
    const standing = screen.getByRole("button", { name: /credentials/i });

    expect(viewed.className).toMatch(/border-primary/);
    expect(standing.className).not.toMatch(/border-primary/);
  });

  // The pill carries position; the marker inside it carries the step's own checked fact. So a step
  // can be amber and be the one being read at once, which is what one mark trying to say both
  // could not do: that is how a fresh Entra SAML connection opened on its last step.
  it("keeps a viewed step's own state readable beside its position", () => {
    render(
      <ConnectionStepRail
        steps={rail({ provider: "done", connect: "unproved" })}
        viewing="connect"
        onSelect={vi.fn()}
      />,
    );

    const connect = screen.getByRole("button", {
      name: /connect.*not proved yet/i,
    });
    expect(connect).toHaveAttribute("aria-current", "step");
    expect(connect.className).toMatch(/border-primary/);
    expect(
      screen.getByRole("button", { name: /provider.*completed/i }),
    ).not.toHaveAttribute("aria-current");
  });

  it("marks nothing when no step is on screen", () => {
    render(
      <ConnectionStepRail
        steps={rail()}
        viewing={undefined}
        onSelect={vi.fn()}
      />,
    );

    for (const name of EVERY_STEP) {
      expect(screen.getByRole("button", { name })).not.toHaveAttribute(
        "aria-current",
      );
    }
    expect(screen.queryByText(/Step \d of \d/)).not.toBeInTheDocument();
  });

  it("renders a failed step visibly differently from a done one and one not started", () => {
    render(
      <ConnectionStepRail
        steps={rail({
          provider: "done",
          credentials: "failed",
          connect: "open",
        })}
        viewing={undefined}
        onSelect={vi.fn()}
      />,
    );

    const done = screen.getByRole("button", { name: /provider/i });
    const failed = screen.getByRole("button", { name: /credentials/i });
    const notStarted = screen.getByRole("button", { name: /connect/i });

    expect(done.className).not.toBe(failed.className);
    expect(failed.className).not.toBe(notStarted.className);
    expect(failed.className).toMatch(/danger/);
  });

  /**
   * The state the walk was rebuilt around, and the one a rail with four states could not draw: a
   * step axonia checked as far as it can see, whose subject is still unproved. Drawn as done, it
   * ticked a Connect step where nobody had registered anything; drawn as not started, it would
   * throw away the fact that the metadata really did arrive.
   */
  it("draws an unproved step apart from both a done one and one not started", () => {
    render(
      <ConnectionStepRail
        steps={rail({
          provider: "done",
          connect: "unproved",
          domains: "open",
        })}
        viewing={undefined}
        onSelect={vi.fn()}
      />,
    );

    const done = screen.getByRole("button", { name: /provider/i });
    const unproved = screen.getByRole("button", { name: /connect/i });
    const notStarted = screen.getByRole("button", { name: /domains/i });

    expect(unproved.className).not.toBe(done.className);
    expect(unproved.className).not.toBe(notStarted.className);
    expect(unproved.className).toMatch(/warning/);
  });

  it("tells assistive technology what each step's state is, not only its label", () => {
    render(
      <ConnectionStepRail
        steps={rail({
          provider: "done",
          credentials: "failed",
          connect: "open",
          test: "unproved",
        })}
        viewing={undefined}
        onSelect={vi.fn()}
      />,
    );

    expect(
      screen.getByRole("button", { name: /provider.*completed/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /credentials.*failed/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /connect.*not started yet/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /test sign-in.*not proved yet/i }),
    ).toBeInTheDocument();
  });

  // Four separators for five pills: the card an administrator is reading gives no clue that
  // anything follows it, so the rail has to say the pills are an order rather than a set of tabs.
  it("draws the pills as a sequence rather than as a set", () => {
    const { container } = render(
      <ConnectionStepRail
        steps={rail()}
        viewing="provider"
        onSelect={vi.fn()}
      />,
    );

    expect(container.querySelectorAll("li > svg")).toHaveLength(4);
  });

  it("names every step so the rail is navigable by an administrator, not just by state", () => {
    render(
      <ConnectionStepRail
        steps={rail()}
        viewing="provider"
        onSelect={vi.fn()}
      />,
    );

    for (const name of EVERY_STEP) {
      expect(screen.getByRole("button", { name })).toBeInTheDocument();
    }
  });

  it("tells a narrow viewport where the walk stands without five pills on one line", () => {
    render(
      <ConnectionStepRail
        steps={rail({ provider: "done", credentials: "unproved" })}
        viewing="credentials"
        onSelect={vi.fn()}
      />,
    );

    expect(
      screen.getByText("Step 2 of 5 · Credentials · Not proved yet"),
    ).toBeInTheDocument();
  });

  it("follows the step on screen in the phone line too", () => {
    render(
      <ConnectionStepRail
        steps={rail({ provider: "done", credentials: "failed" })}
        viewing="provider"
        onSelect={vi.fn()}
      />,
    );

    expect(
      screen.getByText("Step 1 of 5 · Provider · Completed"),
    ).toBeInTheDocument();
  });
});
