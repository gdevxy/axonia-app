import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { StageFan } from "@/features/health/ui/questions/StageFan";

const SHARES = [0.3, 0.25, 0.2, 0.15, 0.1];

function speakers(container: HTMLElement): HTMLElement[] {
  return [...container.querySelectorAll<HTMLElement>("[data-speaker]")];
}

describe("StageFan", () => {
  it("draws one ribbon per speaker, as tall as the share of the talks", () => {
    // when
    const { container } = render(<StageFan shares={SHARES} strong={2} />);

    // then
    const heights = speakers(container).map((mark) =>
      Number.parseFloat(mark.style.height),
    );
    const total = heights.reduce((sum, height) => sum + height, 0);
    heights.forEach((height, index) =>
      expect(height / total).toBeCloseTo(SHARES[index] ?? 0),
    );
  });

  it("lights only the speakers who give the first half", () => {
    // when
    const { container } = render(<StageFan shares={SHARES} strong={2} />);

    // then
    expect(speakers(container).map((mark) => mark.dataset.speaker)).toEqual([
      "half",
      "half",
      "rest",
      "rest",
      "rest",
    ]);
  });

  it("gives a speaker no name, no title and no focus, because position is the only identity", () => {
    // when
    const { container } = render(<StageFan shares={SHARES} strong={2} />);

    // then
    for (const mark of speakers(container)) {
      expect(mark).toBeEmptyDOMElement();
      expect(mark).not.toHaveAttribute("aria-label");
      expect(mark).not.toHaveAttribute("title");
      expect(mark).not.toHaveAttribute("tabindex");
    }
    expect(container.querySelector("[data-stage-fan]")).toHaveAttribute(
      "aria-hidden",
      "true",
    );
  });

  it("fills the whole stage when one person gives every talk", () => {
    // when
    const { container } = render(<StageFan shares={[1]} strong={1} />);

    // then
    expect(speakers(container)[0]?.style.height).toBe("100%");
  });
});
