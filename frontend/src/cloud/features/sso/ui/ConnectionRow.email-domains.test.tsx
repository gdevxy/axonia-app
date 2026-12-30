import { screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { renderRow } from "@/cloud/features/sso/ui/ConnectionRow.test-helpers";

describe("ConnectionRow - email domain routing", () => {
  it("marks a declared domain as not routing when the connection does not route it", () => {
    // a domain on a connection is a request, not a fact: it routes sign-in only once actually provisioned,
    // and the row used to read "acme.example, gmail.com" flat
    renderRow({
      emailDomains: ["acme.example", "gmail.com"],
      routedDomains: ["acme.example"],
    });

    expect(screen.getByText("acme.example")).toBeInTheDocument();
    expect(screen.getByText("routing")).toBeInTheDocument();
    expect(screen.getByText("gmail.com")).toBeInTheDocument();
    expect(screen.getByText("not routing")).toBeInTheDocument();
  });

  it("marks a domain typed in another case by what its lower-cased route reports", () => {
    renderRow({
      emailDomains: ["ACME.Example"],
      routedDomains: ["acme.example"],
    });

    expect(screen.getByText("routing")).toBeInTheDocument();
    expect(screen.queryByText("not routing")).not.toBeInTheDocument();
  });

  it("marks a domain proved but no longer routed as not routing, not as routing", () => {
    // routedDomains is a stricter fact than "declared": a domain can be typed and proved yet still not
    // route, which is exactly the distinction the marker exists to show
    renderRow({
      emailDomains: ["acme.example", "acme.co.uk"],
      routedDomains: ["acme.example"],
    });

    expect(screen.getByText("acme.co.uk").parentElement).toHaveTextContent(
      "not routing",
    );
  });

  it("wraps the marked line instead of truncating it", () => {
    // truncate is nowrap plus overflow:hidden, so at a phone width the trailing "not routing" is the
    // first thing clipped: the one word the marking exists to show
    renderRow({
      emailDomains: ["acme.example", "gmail.com"],
      routedDomains: ["acme.example"],
    });

    expect(screen.getByText("not routing").closest("p")).not.toHaveClass(
      "truncate",
    );
    expect(screen.getByText("not routing")).toHaveClass("whitespace-nowrap");
  });

  it("renders a domain typed twice without a duplicate React key", () => {
    // emailDomains is deduplicated nowhere, and a duplicate key is a console error rather than a failure
    const consoleError = vi
      .spyOn(console, "error")
      .mockImplementation(() => {});

    renderRow({
      emailDomains: ["acme.example", "acme.example"],
      routedDomains: [],
    });

    expect(screen.getAllByText("acme.example")).toHaveLength(2);
    expect(consoleError).not.toHaveBeenCalled();
    consoleError.mockRestore();
  });
});
