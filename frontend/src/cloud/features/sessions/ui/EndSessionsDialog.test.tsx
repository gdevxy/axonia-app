import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { EndIntent } from "@/cloud/features/sessions/ui/EndSessionsDialog";
import { EndSessionsDialog } from "@/cloud/features/sessions/ui/EndSessionsDialog";
import { ApiError } from "@/lib/api-client";

const INTENTS: ReadonlyArray<readonly [string, EndIntent]> = [
  [
    "another session",
    {
      kind: "one",
      id: "a",
      device: "Chrome on macOS",
      address: "198.51.100.7",
    },
  ],
  ["the current session", { kind: "current", id: "b" }],
  ["every session", { kind: "all" }],
];

function show(intent: EndIntent, error: Error | null = null) {
  render(
    <EndSessionsDialog
      intent={intent}
      isOpen
      isPending={false}
      error={error}
      onCancel={() => undefined}
      onConfirm={() => undefined}
    />,
  );
  return screen.getByRole("alertdialog").textContent ?? "";
}

// This used to ban device and platform words too, back when the dialog could only name a
// session by address. Axonia now observes the device a session was reached from and the row
// names it, so the dialog naming it too states something the product genuinely knows, and the
// ban on those words came off. A place is different: Keycloak records an address and two
// timestamps and nothing that locates the address, so "location", "city" and "country" would
// still claim knowledge the product does not have, and stay banned. "browser" is not among
// either list: "this browser" and "that browser" point at one without identifying it, which is
// the only way the copy is allowed to use the word, and that rule is unchanged.
const IDENTIFYING = /\b(location|city|country)\b/i;
const DEICTIC = ["this browser", "that browser", "another browser"];

function occurrences(text: string, phrase: string): number {
  return text.split(phrase).length - 1;
}

/** Every mention of the word is one of the deictic phrases, and none stands on its own. */
function everyBrowserMentionPointsRatherThanNames(text: string): boolean {
  const pointed = DEICTIC.reduce(
    (count, phrase) => count + occurrences(text, phrase),
    0,
  );
  return occurrences(text, "browser") === pointed;
}

describe("the copy across every confirmation", () => {
  it.each(INTENTS)("names no place for %s", (_label, intent) => {
    const text = show(intent);

    expect(text).not.toMatch(IDENTIFYING);
    expect(everyBrowserMentionPointsRatherThanNames(text)).toBe(true);
  });

  // Revocation lands at the identity provider. The other browser keeps a sealed edge cookie
  // until its next refresh is refused, so no wording here may report it as already signed out.
  it("promises the session rather than the other screen", () => {
    expect(show(INTENTS[0]![1])).toContain(
      "may keep working for a few more minutes",
    );
    expect(show(INTENTS[2]![1])).toContain(
      "may keep working for a few more minutes",
    );
  });
});

describe("what each confirmation asks", () => {
  it("names the session by both its device and its address when both were recorded", () => {
    expect(show(INTENTS[0]![1])).toContain(
      "The Chrome on macOS session from 198.51.100.7",
    );
  });

  it("names the session by its device alone when no address was recorded", () => {
    const text = show({
      kind: "one",
      id: "a",
      device: "Chrome on macOS",
      address: null,
    });

    expect(text).toContain("The Chrome on macOS session ends");
  });

  it("falls back to the address when no device was recorded", () => {
    const text = show({
      kind: "one",
      id: "a",
      device: null,
      address: "198.51.100.7",
    });

    expect(text).toContain("The session from 198.51.100.7");
  });

  it("never reads a missing device or address out as though it were one", () => {
    const text = show({ kind: "one", id: "a", device: null, address: null });

    expect(text).toContain("The session ends");
    expect(text).not.toContain("Device not recorded");
    expect(text).not.toContain("Address not recorded");
  });

  it("says the current session goes with the rest when signing out everywhere", () => {
    expect(show(INTENTS[2]![1])).toContain(
      "Every session ends, the current one included",
    );
  });

  it("changes the verb where the act signs this browser out", () => {
    show(INTENTS[1]![1]);
    expect(
      screen.getByRole("button", { name: "Sign out" }),
    ).toBeInTheDocument();
  });
});

describe("a refusal", () => {
  it("names the budget behind a 429 rather than inviting an instant retry", () => {
    show(INTENTS[0]![1], new ApiError(429, "slow down"));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Too many attempts in a short time.",
    );
  });

  it("falls back to the plural where every session was asked for", () => {
    show(INTENTS[2]![1], new Error("boom"));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not end the sessions.",
    );
  });
});
