import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { EMPTY_PLACE } from "@/features/events/domain/meeting-place";
import type { Session } from "@/features/events/domain/session";
import { SessionPlace } from "@/features/events/ui/SessionPlace";
import { aScheduledSession } from "@/test/session-fixture";

const DIAL_IN = "Dial +352 27 00 00\nID 123 456 789";

function renderPlace(
  joiningDetails: string | null,
  status: Session["status"] = "SCHEDULED",
) {
  const place = { ...EMPTY_PLACE, location: "Room 4B", joiningDetails };
  return render(
    <SessionPlace session={aScheduledSession({ status, place })} />,
  );
}

describe("SessionPlace", () => {
  /**
   * A dial-in block is written as several lines - a number, an ID, a passcode. Collapsed into one
   * run, a member reads the conference ID as part of the phone number.
   */
  it("keeps the line breaks of a multi-line dial-in block", () => {
    renderPlace(DIAL_IN);

    const details = screen.getByText(/Dial \+352 27 00 00/);
    expect(details.textContent).toBe(DIAL_IN);
    expect(details.className).toContain("whitespace-pre-line");
  });

  /** A credential with nothing left to open: a session's page stays for good, its passcode does not. */
  it.each(["CANCELLED", "SKIPPED", "HELD"] as const)(
    "leaves the spent joining details off a %s session",
    (status) => {
      const { container } = renderPlace(DIAL_IN, status);

      expect(container).toBeEmptyDOMElement();
    },
  );

  it("renders nothing for a session that needs no details to get in", () => {
    const { container } = renderPlace(null);

    expect(container).toBeEmptyDOMElement();
  });

  /** A passcode exists to be pasted into a meeting client, so retyping it correctly is not the
   *  member's problem to have. */
  it("offers the joining details on the clipboard", () => {
    renderPlace("Meeting ID 274 991 004");

    expect(
      screen.getByRole("button", { name: "Copy the joining details" }),
    ).toBeInTheDocument();
  });
});
