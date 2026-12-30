import {
  type ReactNode,
  useCallback,
  useEffect,
  useEffectEvent,
  useRef,
} from "react";

import type { Thread } from "@/components/woven/thread";
import { ThreadCanvas } from "@/components/woven/thread-canvas";
import { SendLightContext } from "@/components/woven/use-send-light";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** Draws on every frame while the field is in sight, or, where motion is unwelcome, only when something moved. */
function keepDrawn(
  field: HTMLElement,
  still: boolean,
  draw: (now: number) => void,
): () => void {
  let frame = 0;
  let inSight = false;
  const next = () => {
    cancelAnimationFrame(frame);
    if (!inSight) return;
    frame = requestAnimationFrame((now) => {
      draw(now);
      if (!still) next();
    });
  };
  const sight = new IntersectionObserver(([entry]) => {
    inSight = entry?.isIntersecting ?? false;
    next();
  });
  const size = new ResizeObserver(next);
  const content = new MutationObserver(next);
  sight.observe(field);
  size.observe(field);
  if (still) {
    content.observe(field, { childList: true, subtree: true });
    document.addEventListener("scroll", next, { capture: true, passive: true });
  }
  return () => {
    cancelAnimationFrame(frame);
    inSight = false;
    sight.disconnect();
    size.disconnect();
    content.disconnect();
    document.removeEventListener("scroll", next, { capture: true });
  };
}

/**
 * A stretch of the page with threads between its parts. What a thread ties to carries
 * `data-knot="<name>"`; a thread whose knot is not there, or not shown, is not drawn.
 */
export function ThreadField({
  threads,
  over = false,
  className,
  children,
}: Readonly<{
  threads: readonly Thread[];
  /** Draws over the content's own ground; a part that must stay above takes `z-10`. */
  over?: boolean;
  className?: string;
  children: ReactNode;
}>) {
  const fieldRef = useRef<HTMLDivElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const paintedRef = useRef<ThreadCanvas | null>(null);
  const dark = useIsDarkTheme();
  const still = useMediaQuery("(prefers-reduced-motion: reduce)");

  const draw = useEffectEvent((now: number) => {
    paintedRef.current?.show(threads);
    paintedRef.current?.draw({ dark, still }, now);
  });

  useEffect(() => {
    const field = fieldRef.current;
    const canvas = canvasRef.current;
    const context = canvas?.getContext("2d") ?? null;
    if (field === null || canvas === null || context === null) return;
    paintedRef.current = new ThreadCanvas(field, canvas, context);
    const stop = keepDrawn(field, still, (now) => draw(now));
    return () => {
      stop();
      paintedRef.current = null;
    };
  }, [still]);

  // A still field has no next frame to pick a change up.
  useEffect(() => {
    if (still) draw(performance.now());
  }, [still, dark, threads]);

  const send = useCallback((thread: string, back = false) => {
    paintedRef.current?.send(thread, back);
  }, []);

  return (
    <SendLightContext value={send}>
      <div ref={fieldRef} className={cn("relative isolate", className)}>
        <canvas
          ref={canvasRef}
          aria-hidden
          width={0}
          height={0}
          className={cn(
            "pointer-events-none absolute top-0 left-0 max-w-none",
            over ? "z-[5]" : "-z-10",
          )}
        />
        {children}
      </div>
    </SendLightContext>
  );
}
