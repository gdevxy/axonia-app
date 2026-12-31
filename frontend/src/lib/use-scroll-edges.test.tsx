import { fireEvent, render, screen } from "@testing-library/react";
import { useRef } from "react";
import { describe, expect, it } from "vitest";

import { useScrollEdges } from "@/lib/use-scroll-edges";

/** jsdom lays nothing out, so the box is told how tall it is and how much it holds. */
function sized(content: number) {
  return (box: HTMLDivElement | null) => {
    if (box === null) return;
    Object.defineProperty(box, "scrollHeight", { value: content });
    Object.defineProperty(box, "clientHeight", { value: 100 });
  };
}

function Probe({ content }: Readonly<{ content: number }>) {
  const box = useRef<HTMLDivElement>(null);
  const { above, below } = useScrollEdges(box);
  return (
    <div
      data-testid="box"
      ref={(element) => {
        box.current = element;
        sized(content)(element);
      }}
    >
      <p>{`above ${String(above)}, below ${String(below)}`}</p>
    </div>
  );
}

describe("useScrollEdges", () => {
  it("hides nothing where everything fits", () => {
    render(<Probe content={100} />);
    expect(screen.getByText("above false, below false")).toBeInTheDocument();
  });

  it("follows the scroll from the first line to the last", () => {
    // given
    render(<Probe content={300} />);
    const box = screen.getByTestId("box");
    expect(screen.getByText("above false, below true")).toBeInTheDocument();

    // when
    fireEvent.scroll(box, { target: { scrollTop: 80 } });

    // then
    expect(screen.getByText("above true, below true")).toBeInTheDocument();

    // when
    fireEvent.scroll(box, { target: { scrollTop: 200 } });

    // then
    expect(screen.getByText("above true, below false")).toBeInTheDocument();
  });
});
