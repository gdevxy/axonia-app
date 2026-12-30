import { render } from "@testing-library/react";
import { useLayoutEffect } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { BringIntoSight } from "@/features/community/ui/ceremony/BringIntoSight";

const log: string[] = [];

function Page() {
  useLayoutEffect(() => {
    log.push("page back at the top");
  }, []);
  const target = { current: document.createElement("div") };
  return (
    <>
      <BringIntoSight target={target} />
      <Measuring />
    </>
  );
}

function Measuring() {
  useLayoutEffect(() => {
    log.push("stage measures");
  }, []);
  return null;
}

beforeEach(() => {
  log.length = 0;
  vi.spyOn(HTMLElement.prototype, "scrollIntoView").mockImplementation(
    (options) => {
      expect(options).toEqual({ block: "center", behavior: "instant" });
      log.push("card in sight");
    },
  );
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe("BringIntoSight", () => {
  it("shows the card before the stage measures it, and again after the shell's own scroll", () => {
    // when
    render(<Page />);

    // then
    expect(log).toEqual([
      "card in sight",
      "stage measures",
      "page back at the top",
      "card in sight",
    ]);
  });
});
