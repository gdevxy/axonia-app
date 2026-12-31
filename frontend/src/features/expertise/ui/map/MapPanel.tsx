import { X } from "lucide-react";
import { type CSSProperties, type ReactNode, useEffect, useRef } from "react";

import { IconButton } from "@/components/ui/IconButton";
import { useMediaQuery } from "@/lib/use-media-query";

/** What was picked on the map, beside it on a wide screen and under it on a narrow one. */
export function MapPanel({
  about,
  style,
  onClose,
  children,
}: Readonly<{
  /** Names what was picked, so a new pick is brought into sight; none for an answer that grows while a term is typed. */
  about?: string;
  style?: CSSProperties;
  onClose?: () => void;
  children: ReactNode;
}>) {
  const panel = useRef<HTMLElement>(null);
  const cameFrom = useRef<Element | null>(null);
  const still = useMediaQuery("(prefers-reduced-motion: reduce)");
  useEffect(() => {
    cameFrom.current = document.activeElement;
  }, []);
  useEffect(() => {
    if (about === undefined) return;
    panel.current?.scrollTo?.({ top: 0 });
    // What was pressed to come here may have stood in this panel, and is gone with what it showed.
    if (document.activeElement === document.body)
      panel.current?.focus({ preventScroll: true });
    panel.current?.scrollIntoView({
      block: "nearest",
      behavior: still ? "auto" : "smooth",
    });
  }, [about, still]);
  function close() {
    onClose?.();
    if (cameFrom.current instanceof HTMLElement)
      cameFrom.current.focus({ preventScroll: true });
  }
  return (
    <aside
      ref={panel}
      tabIndex={-1}
      aria-label="Picked on the map"
      style={style}
      className="woven-card relative flex scroll-mb-28 flex-col gap-5 p-5 outline-none xl:absolute xl:top-0 xl:right-0 xl:max-h-full xl:w-80 xl:scroll-mb-0 xl:overflow-y-auto"
    >
      {onClose !== undefined && (
        <div className="absolute top-3 right-3">
          <IconButton label="Close" onPress={close}>
            <X />
          </IconButton>
        </div>
      )}
      {children}
    </aside>
  );
}
