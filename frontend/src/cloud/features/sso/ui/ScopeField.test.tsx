import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { ScopeField } from "@/cloud/features/sso/ui/ScopeField";

const user = userEvent.setup({ delay: null });

describe("ScopeField", () => {
  it("shows the three scopes a new connection asks for", () => {
    render(<ScopeField value="openid email profile" onChange={vi.fn()} />);

    expect(screen.getByText("openid")).toBeInTheDocument();
    expect(screen.getByText("email")).toBeInTheDocument();
    expect(screen.getByText("profile")).toBeInTheDocument();
  });

  // openid is not a choice: Keycloak prepends it to whatever the connection asks for, measured
  // against a live realm. A badge an administrator could take off would be a control over nothing.
  it("offers no way to remove openid", () => {
    render(<ScopeField value="openid email profile" onChange={vi.fn()} />);

    expect(
      screen.queryByRole("button", { name: /openid/i }),
    ).not.toBeInTheDocument();
  });

  it("says in a few words what a removed scope costs, and stays quiet about the ones kept", () => {
    render(<ScopeField value="openid profile" onChange={vi.fn()} />);

    expect(screen.getByText("email off: no member address")).toBeVisible();
    expect(screen.queryByText(/profile off/)).not.toBeInTheDocument();
  });

  it("drops a scope from the list when its badge is removed", async () => {
    const onChange = vi.fn();
    render(<ScopeField value="openid email profile" onChange={onChange} />);

    await user.click(screen.getByRole("button", { name: "Remove tag email" }));

    expect(onChange).toHaveBeenCalledWith("openid profile");
  });

  // A scope that was removed is offered back in place rather than left to be remembered and typed.
  it("puts a scope back when the badge offering it is pressed", async () => {
    const onChange = vi.fn();
    render(<ScopeField value="openid profile" onChange={onChange} />);

    await user.click(screen.getByRole("button", { name: "Add email" }));

    expect(onChange).toHaveBeenCalledWith("openid email profile");
  });

  it("stops offering a scope the list already names", () => {
    render(<ScopeField value="openid email profile" onChange={vi.fn()} />);

    expect(
      screen.queryByRole("button", { name: "Add email" }),
    ).not.toBeInTheDocument();
  });

  // Scopes reach the provider space-separated, so a space is what ends one rather than a character
  // inside it.
  it("takes a scope a provider needs and the catalogue never named", async () => {
    const onChange = vi.fn();
    render(<ScopeField value="openid email profile" onChange={onChange} />);

    await user.type(
      screen.getByRole("textbox", { name: /scopes/i }),
      "offline ",
    );

    expect(onChange).toHaveBeenCalledWith("openid email profile offline");
  });

  it("draws a scope typed by hand as a badge rather than as text", () => {
    render(<ScopeField value="openid  email" onChange={vi.fn()} />);

    expect(
      screen.getByRole("button", { name: "Remove tag email" }),
    ).toBeInTheDocument();
  });
});
