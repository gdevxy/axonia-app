import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it, vi } from "vitest";

import { MapPanel } from "@/features/expertise/ui/map/MapPanel";

function Picture() {
  const [about, setAbout] = useState<string | null>(null);
  return (
    <>
      <button type="button" onClick={() => setAbout("kafka")}>
        Knot
      </button>
      {about !== null && (
        <MapPanel about={about} onClose={() => setAbout(null)}>
          <button key={about} type="button" onClick={() => setAbout("outbox")}>
            Beside {about}
          </button>
        </MapPanel>
      )}
    </>
  );
}

describe("MapPanel", () => {
  it("keeps the keyboard in it when what was pressed is gone, and hands it back when it closes", async () => {
    // given
    Element.prototype.scrollIntoView = vi.fn();
    const user = userEvent.setup();
    render(<Picture />);
    await user.click(screen.getByRole("button", { name: "Knot" }));

    // when
    await user.click(screen.getByRole("button", { name: "Beside kafka" }));

    // then
    expect(
      screen.getByRole("complementary", { name: "Picked on the map" }),
    ).toHaveFocus();

    // when
    await user.click(screen.getByRole("button", { name: "Close" }));

    // then
    expect(screen.getByRole("button", { name: "Knot" })).toHaveFocus();
  });
});
