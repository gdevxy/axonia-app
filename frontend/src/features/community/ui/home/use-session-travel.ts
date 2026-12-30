import {
  type RefObject,
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import { useSearchParams } from "react-router-dom";

import {
  currentStop,
  placeOfSession,
  type Stop,
  swipeDirection,
  WHEEL_STEP,
} from "@/features/community/domain/time-travel";

const PARAM = "session";
const WRITTEN_AFTER_MS = 300;
const WHEEL_REST_MS = 220;
const OWN_ARROWS =
  "input, textarea, select, [contenteditable='true'], [role='dialog'], [role='alertdialog'], [role='menu'], [role='listbox'], [role='radiogroup'], [role='tablist']";

export interface SessionTravel {
  readonly place: number;
  readonly current: number;
  readonly goTo: (place: number) => void;
}

/** Keeps the session in the address, so the way back from its page leads to where the reader stood. */
function useRememberedInAddress(sessionId: number | null): void {
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const url = new URL(window.location.href);
      if (sessionId === null) url.searchParams.delete(PARAM);
      else url.searchParams.set(PARAM, String(sessionId));
      if (url.href !== window.location.href)
        window.history.replaceState(window.history.state, "", url);
    }, WRITTEN_AFTER_MS);
    return () => window.clearTimeout(timer);
  }, [sessionId]);
}

function useArrowKeys(move: (by: number) => void): void {
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.defaultPrevented || event.altKey || event.metaKey) return;
      if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
      const { target } = event;
      if (target instanceof Element && target.closest(OWN_ARROWS) !== null)
        return;
      event.preventDefault();
      move(event.key === "ArrowRight" ? 1 : -1);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [move]);
}

/** A sideways wheel moves one session at a time; the pause after each one swallows the glide. */
function useSidewaysWheel(
  stage: RefObject<HTMLElement | null>,
  move: (by: number) => void,
): void {
  useEffect(() => {
    const element = stage.current;
    if (element === null) return;
    let gone = 0;
    let restedAt = 0;
    const onWheel = (event: WheelEvent) => {
      if (Math.abs(event.deltaX) <= Math.abs(event.deltaY)) return;
      event.preventDefault();
      if (event.timeStamp < restedAt) return;
      gone += event.deltaX;
      if (Math.abs(gone) < WHEEL_STEP) return;
      move(Math.sign(gone));
      gone = 0;
      restedAt = event.timeStamp + WHEEL_REST_MS;
    };
    element.addEventListener("wheel", onWheel, { passive: false });
    return () => element.removeEventListener("wheel", onWheel);
  }, [stage, move]);
}

function useSwipe(
  stage: RefObject<HTMLElement | null>,
  move: (by: number) => void,
): void {
  useEffect(() => {
    const element = stage.current;
    if (element === null) return;
    let from: { x: number; y: number } | null = null;
    const start = (event: TouchEvent) => {
      const [touch] = event.touches;
      const onSlider =
        event.target instanceof HTMLInputElement ||
        event.touches.length !== 1 ||
        touch === undefined;
      from = onSlider ? null : { x: touch.clientX, y: touch.clientY };
    };
    const end = (event: TouchEvent) => {
      const [touch] = event.changedTouches;
      if (from === null || touch === undefined) return;
      const way = swipeDirection(
        touch.clientX - from.x,
        touch.clientY - from.y,
      );
      from = null;
      if (way !== null) move(way);
    };
    element.addEventListener("touchstart", start, { passive: true });
    element.addEventListener("touchend", end, { passive: true });
    return () => {
      element.removeEventListener("touchstart", start);
      element.removeEventListener("touchend", end);
    };
  }, [stage, move]);
}

/** Which session a guild's home stands at, and every way to move along them. */
export function useSessionTravel(
  stops: readonly Stop[],
  stage: RefObject<HTMLElement | null>,
): SessionTravel {
  const [params] = useSearchParams();
  const [chosen, setChosen] = useState<number | null>(() => {
    const asked = Number(params.get(PARAM));
    return asked > 0 ? asked : null;
  });
  const place = placeOfSession(stops, chosen);
  const current = currentStop(stops);
  const known = useRef({ stops, place, current });
  useEffect(() => {
    known.current = { stops, place, current };
  });

  const goTo = useCallback((wanted: number) => {
    const { stops: all, current: next } = known.current;
    const reached = Math.max(0, Math.min(all.length - 1, wanted));
    known.current = { ...known.current, place: reached };
    setChosen(reached === next ? null : (all[reached]?.id ?? null));
  }, []);
  const move = useCallback(
    (by: number) => goTo(known.current.place + by),
    [goTo],
  );

  useRememberedInAddress(place === current ? null : (stops[place]?.id ?? null));
  useArrowKeys(move);
  useSidewaysWheel(stage, move);
  useSwipe(stage, move);
  return { place, current, goTo };
}
