import { act, render, screen } from "@testing-library/react";
import { expect, it } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { StillNerve } from "@/components/nerve/StillNerve";

const scene = (kind: "ring" | "hint") => ({
  data: UNBORN,
  view: { kind },
  highlight: null,
});
const fibres = () =>
  screen.queryByTestId("still-nerve")?.querySelectorAll("path").length;

it("stands only behind a page that asks for a picture, without fibres under lists", () => {
  // given
  const store = new NerveStore();
  render(<StillNerve store={store} />);
  expect(fibres()).toBeUndefined();

  // when
  act(() => store.showPlace(scene("hint")));

  // then
  expect(fibres()).toBe(0);

  // when
  act(() => store.showPage(scene("ring")));

  // then
  expect(fibres()).toBe(9);
  expect(screen.getByTestId("still-nerve")).toHaveAttribute("aria-hidden");
});
