import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";

import { ThemeProvider } from "@/theme/ThemeProvider";

import { CONTROLLER } from "../domain/controller";
import { effectiveDateOf } from "../domain/effective-dates";
import { LEGAL_PAGES } from "../domain/legal-pages";
import { LegalPage } from "./LegalPage";

// Deliberately not `new URL(..., import.meta.url)`: Vite rewrites that pattern into an asset
// import, which hands back the compiled MDX component instead of a path to the source.
const CONTENT_DIR = join(
  dirname(fileURLToPath(import.meta.url)),
  "..",
  "content",
);

function sourceOf(slug: string): string {
  return readFileSync(join(CONTENT_DIR, `${slug}.mdx`), "utf8");
}

describe("LegalPage", () => {
  it("renders the privacy notice with the controller's name from the record", () => {
    render(<LegalPage slug="privacy" />);

    expect(
      screen.getByRole("heading", { level: 1, name: /privacy/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(new RegExp(CONTROLLER.legalName)),
    ).toBeInTheDocument();
  });

  it("states plainly that no consent banner is needed, so nobody later adds one", () => {
    render(<LegalPage slug="privacy" />);

    expect(
      screen.getByText(
        /all needed to sign in, which is why there is no cookie banner/i,
      ),
    ).toBeInTheDocument();
  });

  // Each document prints its own date, so revising one never re-dates another.
  it.each(["privacy", "terms", "security"])(
    "prints the %s document's own effective date",
    (slug) => {
      render(<LegalPage slug={slug} />);

      expect(
        screen.getByText(`Effective ${effectiveDateOf(slug)}.`),
      ).toBeInTheDocument();
    },
  );

  it("renders the terms", () => {
    render(<LegalPage slug="terms" />);

    expect(
      screen.getByRole("heading", { level: 1, name: /terms/i }),
    ).toBeInTheDocument();
  });

  it("states that axonia is free, and that a coffee buys nothing in it", () => {
    render(<LegalPage slug="terms" />);
    expect(
      screen.getByText(/axonia costs nothing, for a person or for a company/i),
    ).toBeInTheDocument();
    expect(screen.getByText(/buys nothing in axonia/i)).toBeInTheDocument();
  });

  it("states that axonia keeps the service's own intellectual property", () => {
    render(<LegalPage slug="terms" />);
    expect(
      screen.getByText(/remain the property of axonia/i),
    ).toBeInTheDocument();
  });

  it("gives a contact address", () => {
    render(<LegalPage slug="terms" />);
    expect(
      screen.getByText(CONTROLLER.supportEmail, { exact: false }),
    ).toBeInTheDocument();
  });

  // Payment records outlive the payments: the sentence leaves with the tables that hold them.
  it("keeps one sentence about payments taken before axonia was free", () => {
    render(<LegalPage slug="privacy" />);
    expect(screen.getByText(/takes no payments/i)).toHaveTextContent(
      /last four digits/,
    );
    expect(screen.getAllByText(/paddle/i)).toHaveLength(1);
  });

  it.each(["terms", "security"])("says nothing of a provider in %s", (slug) => {
    render(<LegalPage slug={slug} />);
    expect(screen.queryByText(/paddle|refund/i)).not.toBeInTheDocument();
  });

  it("renders the imprint", () => {
    render(<LegalPage slug="imprint" />);

    expect(
      screen.getByRole("heading", { level: 1, name: /imprint|legal notice/i }),
    ).toBeInTheDocument();
  });

  // These documents exist to be found, so the header is the only route home for a reader who
  // arrived from a search engine and has no history to go back through.
  it("offers a way back to axonia from every document", () => {
    render(<LegalPage slug="privacy" />);

    expect(screen.getByRole("link", { name: /axonia home/i })).toHaveAttribute(
      "href",
      "/",
    );
  });

  // Was: assert the container renders nothing at all. A blank white page is what a stale link or
  // a typo produced, with no way onward, so an unknown slug now gets the app's own not-found page.
  it("shows the not-found page for an unknown slug rather than a blank document", () => {
    render(
      <ThemeProvider>
        <MemoryRouter>
          <LegalPage slug="not-a-page" />
        </MemoryRouter>
      </ThemeProvider>,
    );

    expect(
      screen.getByRole("heading", { level: 1, name: /page not found/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Go home" })).toBeInTheDocument();
  });
});

// The identity lives in one record so that incorporating later is a single edit. A document that
// spelled the name or the address out in prose would still render correctly today and quietly
// break that property, so the source files are asserted on, not only the output.
describe("the documents take the controller from the record", () => {
  it("shows the controller's name and contact address on the imprint", () => {
    render(<LegalPage slug="imprint" />);

    expect(screen.getByText(CONTROLLER.legalName)).toBeInTheDocument();
    expect(
      screen.getByText(CONTROLLER.contactEmail, { exact: false }),
    ).toBeInTheDocument();
  });

  it("never hardcodes the identity in any document's source", () => {
    for (const { slug } of LEGAL_PAGES) {
      const source = sourceOf(slug);

      expect(source).not.toContain(CONTROLLER.legalName);
      expect(source).not.toContain(CONTROLLER.contactEmail);
      expect(source).not.toContain(CONTROLLER.supportEmail);
    }
  });
});
