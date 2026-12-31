import { useEffect, useEffectEvent, useRef } from "react";

const TAG = "[data-tag]";

/**
 * The board from the keyboard: from a picked tag, A leads to what can be done with it and Escape lets it go. What is
 * done takes the picked tags' bar away and may lay the tag elsewhere, so the focus follows the tag.
 */
export function useBoardKeys({
  isPicked,
  onClear,
}: Readonly<{ isPicked: boolean; onClear: () => void }>) {
  const root = useRef<HTMLDivElement>(null);
  const awaited = useRef<string | null>(null);

  const chipOf = (name: string) =>
    [...(root.current?.querySelectorAll<HTMLElement>(TAG) ?? [])].find(
      ({ dataset }) => dataset["tag"] === name,
    );

  useEffect(() => {
    if (awaited.current === null || document.activeElement !== document.body)
      return;
    chipOf(awaited.current)?.focus({ preventScroll: true });
  });

  const letGo = (target: HTMLElement) => {
    if (target.closest("input") !== null) return;
    const tag =
      target.closest<HTMLElement>(TAG) ??
      root.current?.querySelector<HTMLElement>(`${TAG}[aria-pressed=true]`);
    awaited.current = tag?.dataset["tag"] ?? null;
    onClear();
  };

  const goToActions = (target: HTMLElement) => {
    if (target.closest(TAG) === null) return;
    root.current
      ?.querySelector<HTMLElement>("[role=toolbar] button")
      ?.focus({ preventScroll: true });
  };

  const onKeyDown = useEffectEvent((event: KeyboardEvent) => {
    const { target, key, metaKey, ctrlKey } = event;
    if (!isPicked || !(target instanceof HTMLElement)) return;
    if (key === "Escape") letGo(target);
    if (key === "a" && !metaKey && !ctrlKey) goToActions(target);
  });

  useEffect(() => {
    const board = root.current;
    const pressed = () => {
      awaited.current = null;
    };
    board?.addEventListener("keydown", onKeyDown);
    document.addEventListener("pointerdown", pressed);
    return () => {
      board?.removeEventListener("keydown", onKeyDown);
      document.removeEventListener("pointerdown", pressed);
    };
  }, []);

  return {
    root,
    comeBackTo: (name: string | undefined) => {
      awaited.current = name ?? null;
    },
  };
}
