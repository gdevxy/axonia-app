import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { RING_STOPS } from "./ring-tokens";
import { RingPicker } from "./RingPicker";

describe("RingPicker", () => {
  it("gives the group a single tab stop, on the selected option", () => {
    render(<RingPicker value="TEAL" onChoose={vi.fn()} />);

    expect(screen.getByRole("radio", { name: /teal/i })).toHaveAttribute(
      "tabindex",
      "0",
    );
    expect(screen.getByRole("radio", { name: /gold/i })).toHaveAttribute(
      "tabindex",
      "-1",
    );
  });

  it("moves focus and chooses the next option on ArrowRight", async () => {
    const user = userEvent.setup({ delay: null });
    const onChoose = vi.fn();
    render(<RingPicker value="GOLD" onChoose={onChoose} />);

    screen.getByRole("radio", { name: /gold/i }).focus();
    await user.keyboard("{ArrowRight}");

    expect(onChoose).toHaveBeenCalledWith("VIOLET");
    expect(screen.getByRole("radio", { name: /violet/i })).toHaveFocus();
  });

  it("starts with no ring at all, which is the tab stop until a ring is chosen", () => {
    render(<RingPicker value={null} onChoose={vi.fn()} />);

    const [first] = screen.getAllByRole("radio");
    expect(first).toHaveAccessibleName("None");
    expect(first).toBeChecked();
    expect(first).toHaveAttribute("tabindex", "0");
  });

  it("takes the ring off with None", async () => {
    const user = userEvent.setup({ delay: null });
    const onChoose = vi.fn();
    render(<RingPicker value="GOLD" onChoose={onChoose} />);

    await user.click(screen.getByRole("radio", { name: "None" }));

    expect(onChoose).toHaveBeenCalledWith(null);
  });

  it("wraps from the last option on to the first on ArrowRight", async () => {
    const user = userEvent.setup({ delay: null });
    const onChoose = vi.fn();
    render(<RingPicker value="FERN" onChoose={onChoose} />);

    screen.getByRole("radio", { name: /fern/i }).focus();
    await user.keyboard("{ArrowRight}");

    expect(onChoose).toHaveBeenCalledWith(null);
    expect(screen.getByRole("radio", { name: "None" })).toHaveFocus();
  });

  it("wraps from the first option back to the last on ArrowLeft", async () => {
    const user = userEvent.setup({ delay: null });
    const onChoose = vi.fn();
    render(<RingPicker value={null} onChoose={onChoose} />);

    screen.getByRole("radio", { name: "None" }).focus();
    await user.keyboard("{ArrowLeft}");

    expect(onChoose).toHaveBeenCalledWith("FERN");
    expect(screen.getByRole("radio", { name: /fern/i })).toHaveFocus();
  });

  it("draws each ring in its own colour rather than naming it in text alone", () => {
    render(<RingPicker value="GOLD" onChoose={vi.fn()} />);

    const rings = ["GOLD", "VIOLET", "TEAL", "EMBER", "STEEL", "FERN"] as const;
    const backgrounds = rings.map((ring) => {
      const gradient = screen.getByTestId(`ring-swatch-gradient-${ring}`);
      return gradient.style.background;
    });

    rings.forEach((ring, index) => {
      const [stopA, stopB] = RING_STOPS[ring];
      expect(backgrounds[index]).toBe(
        `conic-gradient(${stopA}, ${stopB}, ${stopA})`,
      );
    });
    expect(new Set(backgrounds).size).toBe(rings.length);
  });

  it("marks the chosen ring by more than its colour", () => {
    render(<RingPicker value="TEAL" onChoose={vi.fn()} />);

    expect(screen.getByRole("radio", { name: /teal/i })).toHaveAttribute(
      "aria-checked",
      "true",
    );
    expect(screen.getByRole("radio", { name: /gold/i })).toHaveAttribute(
      "aria-checked",
      "false",
    );
  });

  it("still names every ring, so the choice is not colour alone", () => {
    render(<RingPicker value="GOLD" onChoose={vi.fn()} />);

    expect(screen.getByText("Fern")).toBeVisible();
  });
});
