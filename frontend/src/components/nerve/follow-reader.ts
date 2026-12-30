import { Bell } from "@/components/nerve/bell";
import type { NerveRenderer } from "@/components/nerve/nerve-renderer";

const CONTROLS = "a, button, input, select, textarea, label, dialog, [role]";

/** How far a finger may drift, in pixels, and still have tapped rather than scrolled or selected. */
const DRIFT = 10;
const TAP_MS = 500;

const clipX = (event: PointerEvent) =>
  (event.clientX / window.innerWidth) * 2 - 1;

const holdsWords = (element: Element) =>
  [...element.childNodes].some(
    (node) => node instanceof Text && node.data.trim() !== "",
  );

/** Open ground: no control, no words to select, and nothing laid over the page. */
const onGround = ({ target }: PointerEvent, canvas: HTMLElement) =>
  target instanceof Element &&
  target.closest("body > *") === canvas.closest("body > *") &&
  target.closest(CONTROLS) === null &&
  !holdsWords(target);

/**
 * Lets the picture answer whoever reads the page: it leans to the pointer, and a tap on open
 * ground strikes the threads and rings their bell. A scroll or a selection is no tap.
 */
export function followReader(
  renderer: NerveRenderer,
  canvas: HTMLElement,
): () => void {
  const bell = new Bell();
  let pressed: PointerEvent | null = null;

  const move = (event: PointerEvent) => {
    if (event.pointerType === "touch") return;
    renderer.point(clipX(event), 1 - (event.clientY / window.innerHeight) * 2);
  };
  const press = (event: PointerEvent) => {
    renderer.stir();
    pressed = event.button === 0 && onGround(event, canvas) ? event : null;
  };
  const cancel = () => {
    pressed = null;
  };
  const release = (event: PointerEvent) => {
    const from = pressed;
    pressed = null;
    if (from === null || from.pointerId !== event.pointerId) return;
    const drift = Math.hypot(
      event.clientX - from.clientX,
      event.clientY - from.clientY,
    );
    if (drift > DRIFT || event.timeStamp - from.timeStamp > TAP_MS) return;
    if (event.clientY > canvas.getBoundingClientRect().bottom) return;
    if (renderer.strike(clipX(event))) bell.ring();
  };
  const scroll = () => renderer.stir();

  window.addEventListener("scroll", scroll, { passive: true, capture: true });
  window.addEventListener("pointermove", move, { passive: true });
  window.addEventListener("pointerdown", press, { passive: true });
  window.addEventListener("pointerup", release, { passive: true });
  window.addEventListener("pointercancel", cancel, { passive: true });
  return () => {
    window.removeEventListener("scroll", scroll, { capture: true });
    window.removeEventListener("pointermove", move);
    window.removeEventListener("pointerdown", press);
    window.removeEventListener("pointerup", release);
    window.removeEventListener("pointercancel", cancel);
    bell.dispose();
  };
}
