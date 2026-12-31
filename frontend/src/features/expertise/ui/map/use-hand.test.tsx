import { fireEvent, render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useHand } from "@/features/expertise/ui/map/use-hand";

const onDrag = vi.fn();
const onPinch = vi.fn();
const onHold = vi.fn();
const onTap = vi.fn();
const moved = vi.fn<() => boolean>();

function Picture() {
  const hand = useHand({ onDrag, onPinch, onHold, onTap });
  moved.mockImplementation(hand.moved);
  return <div data-testid="picture" {...hand.handlers} />;
}

function hand(pointerId = 1) {
  const picture = screen.getByTestId("picture");
  const at = (x: number, y: number) => ({
    pointerId,
    clientX: x,
    clientY: y,
    button: 0,
  });
  return {
    down: (x: number, y: number) => fireEvent.pointerDown(picture, at(x, y)),
    move: (x: number, y: number) => fireEvent.pointerMove(picture, at(x, y)),
    up: (x: number, y: number) => fireEvent.pointerUp(picture, at(x, y)),
    cancel: () => fireEvent.pointerCancel(picture, at(0, 0)),
  };
}

describe("useHand", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    render(<Picture />);
  });

  it("taps when a press lets go where it began, give or take a wandering hand", () => {
    // given
    const { down, move, up } = hand();

    // when
    down(10, 10);
    move(12, 11);
    up(12, 11);

    // then
    expect(onTap).toHaveBeenCalledOnce();
    expect(onDrag).not.toHaveBeenCalled();
    expect(moved()).toBe(false);
  });

  it("drags by what the hand moved, and taps nothing at the end", () => {
    // given
    const { down, move, up } = hand();

    // when
    down(10, 10);
    move(30, 10);
    move(35, 12);
    up(35, 12);

    // then
    expect(onDrag.mock.calls).toStrictEqual([
      [20, 0],
      [5, 2],
    ]);
    expect(onHold.mock.calls).toStrictEqual([[true], [false]]);
    expect(onTap).not.toHaveBeenCalled();
    expect(moved()).toBe(true);
  });

  it("pinches by how much further apart two fingers went", () => {
    // given
    const one = hand(1);
    const other = hand(2);

    // when
    one.down(0, 0);
    other.down(100, 0);
    other.move(200, 0);
    other.up(200, 0);
    one.up(0, 0);

    // then
    expect(onPinch.mock.calls).toStrictEqual([[2]]);
    expect(onDrag).not.toHaveBeenCalled();
    expect(onTap).not.toHaveBeenCalled();
  });

  it("holds the picture as soon as the second finger lands", () => {
    // when
    hand(1).down(0, 0);
    hand(2).down(100, 0);

    // then
    expect(onHold.mock.calls).toStrictEqual([[true]]);
  });

  it("lets go of a mouse whose button came up outside the picture", () => {
    // given
    const picture = screen.getByTestId("picture");
    const mouse = { pointerId: 1, pointerType: "mouse", clientY: 0 };
    fireEvent.pointerDown(picture, { ...mouse, button: 0, clientX: 0 });

    // when
    fireEvent.pointerMove(picture, { ...mouse, buttons: 0, clientX: 80 });

    // then
    expect(onDrag).not.toHaveBeenCalled();
    expect(onHold).toHaveBeenLastCalledWith(false);
  });

  it("leaves alone a pointer that only passes over, and the other mouse buttons", () => {
    // given
    const { move, up } = hand();

    // when
    move(50, 50);
    up(50, 50);
    fireEvent.pointerDown(screen.getByTestId("picture"), {
      pointerId: 1,
      button: 2,
    });
    move(90, 90);

    // then
    expect(onDrag).not.toHaveBeenCalled();
    expect(onTap).not.toHaveBeenCalled();
  });

  it("lets go when the browser takes the gesture over", () => {
    // given
    const { down, move, cancel } = hand();
    down(0, 0);
    move(20, 0);

    // when
    cancel();
    move(60, 0);

    // then
    expect(onHold).toHaveBeenLastCalledWith(false);
    expect(onDrag).toHaveBeenCalledOnce();
  });
});
