import { useEffect, useMemo, useRef, useState } from "react";

import { useStrandPaint } from "@/components/woven/strand-paint";
import type { BallGraph, Knot } from "@/features/expertise/ui/map/ball-graph";
import { layOut } from "@/features/expertise/ui/map/ball-layout";
import {
  type Attention,
  litKnots,
} from "@/features/expertise/ui/map/ball-light";
import { BallMotion } from "@/features/expertise/ui/map/ball-motion";
import { BallPainter } from "@/features/expertise/ui/map/ball-painter";
import { KnotStage } from "@/features/expertise/ui/map/knot-stage";
import { MapKnot } from "@/features/expertise/ui/map/MapKnot";
import { useHand } from "@/features/expertise/ui/map/use-hand";
import { useGraphSize } from "@/features/expertise/ui/use-graph-size";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";
import { hasWebGl2 } from "@/lib/webgl-support";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** Counts the times the browser gave the drawing's context back, for it comes back empty. */
function useContextReturns(canvas: HTMLCanvasElement | null): number {
  const [returns, setReturns] = useState(0);
  useEffect(() => {
    if (canvas === null) return undefined;
    const lost = (event: Event) => event.preventDefault();
    const back = () => setReturns((count) => count + 1);
    canvas.addEventListener("webglcontextlost", lost);
    canvas.addEventListener("webglcontextrestored", back);
    return () => {
      canvas.removeEventListener("webglcontextlost", lost);
      canvas.removeEventListener("webglcontextrestored", back);
    };
  }, [canvas]);
  return returns;
}

function nextKnot(key: string, from: number, count: number): number | null {
  if (key === "ArrowRight" || key === "ArrowDown") return (from + 1) % count;
  if (key === "ArrowLeft" || key === "ArrowUp")
    return (from - 1 + count) % count;
  if (key === "Home") return 0;
  return key === "End" ? count - 1 : null;
}

/**
 * Subjects and tags tied by the people they share, on a ball that turns under the hand or laid out flat. The knots are
 * plain buttons, so all of it can be reached and read where the threads cannot be drawn.
 */
export function BallOfThreads({
  graph,
  round,
  zoom,
  onZoomBy,
  attention,
  chosen,
  onChoose,
  covered,
}: Readonly<{
  graph: BallGraph;
  round: boolean;
  zoom: number;
  onZoomBy: (factor: number) => void;
  attention: Attention;
  chosen: number | null;
  onChoose: (place: number | null) => void;
  /** How much of the picture's right side a panel covers. */
  covered: number;
}>) {
  const box = useRef<HTMLDivElement>(null);
  const list = useRef<HTMLUListElement>(null);
  const glow = useRef<HTMLSpanElement>(null);
  const [canvas, setCanvas] = useState<HTMLCanvasElement | null>(null);
  const motion = useRef<BallMotion | null>(null);
  const stage = useRef<KnotStage | null>(null);
  const [pointed, setPointed] = useState<number | null>(null);
  const [reached, setReached] = useState({ place: chosen ?? 0, chosen });
  const size = useGraphSize(box);
  const still = useMediaQuery("(prefers-reduced-motion: reduce)");
  const dark = useIsDarkTheme();
  const paintOf = useStrandPaint();
  const returns = useContextReturns(canvas);
  const { moved, handlers } = useHand({
    onDrag: (dx, dy) => motion.current?.drag(dx, dy),
    onPinch: onZoomBy,
    onHold: (held) => motion.current?.hold(held),
    onTap: ({ target, currentTarget }) => {
      if (target === currentTarget) onChoose(null);
    },
  });
  const places = useMemo(() => layOut(graph), [graph]);
  const seen: Attention = useMemo(
    () => (pointed === null ? attention : { on: "knot", place: pointed }),
    [pointed, attention],
  );
  const stop = Math.min(
    reached.chosen === chosen ? reached.place : (chosen ?? reached.place),
    graph.knots.length - 1,
  );
  const drawn = hasWebGl2();
  const colours = graph.knots.map(({ strand }) => paintOf(strand).rgb);
  const coloursRef = useRef(colours);

  useEffect(() => {
    coloursRef.current = colours;
  });

  useEffect(() => {
    if (list.current === null || glow.current === null) return undefined;
    const painter = drawn && canvas !== null ? new BallPainter(canvas) : null;
    const knots = new KnotStage(list.current, glow.current);
    const moving = new BallMotion(knots, painter);
    stage.current = knots;
    motion.current = moving;
    return () => {
      moving.stop();
      painter?.dispose();
      motion.current = null;
      stage.current = null;
    };
  }, [canvas, drawn, returns]);

  useEffect(() => {
    stage.current?.gather();
    motion.current?.show(graph, places, coloursRef.current);
  }, [graph, places, dark, canvas, returns]);

  useEffect(() => {
    if (size === null) return;
    stage.current?.light(litKnots(graph, seen));
    motion.current?.want({
      round,
      zoom,
      box: { ...size, covered },
      attention: seen,
      still,
      dark,
    });
  }, [graph, seen, round, zoom, size, covered, still, dark, canvas, returns]);

  useEffect(() => {
    if (chosen !== null) motion.current?.face(chosen);
  }, [chosen]);

  return (
    <div
      ref={box}
      data-testid="map-picture"
      className={cn(
        "relative size-full cursor-grab overflow-hidden select-none active:cursor-grabbing",
        zoom > 1 ? "touch-none" : "touch-pan-y",
      )}
      {...handlers}
    >
      <span
        ref={glow}
        aria-hidden
        className="pointer-events-none absolute top-0 left-0 size-[200px] origin-top-left rounded-full bg-[radial-gradient(closest-side,color-mix(in_oklab,var(--secondary)_26%,transparent),color-mix(in_oklab,var(--secondary)_9%,transparent)_60%,transparent)]"
      />
      {drawn && (
        <canvas
          ref={setCanvas}
          aria-hidden
          className="pointer-events-none absolute inset-0 size-full"
        />
      )}
      <ul ref={list} aria-label="Subjects and tags on the map">
        {graph.knots.map((knot: Knot, place) => (
          <MapKnot
            key={knot.id}
            knot={knot}
            style={paintOf(knot.strand).style}
            chosen={place === chosen}
            stop={place === stop}
            onChoose={(byHand) => {
              if (!byHand || !moved()) onChoose(place);
            }}
            onKey={(key) => {
              const next = nextKnot(key, place, graph.knots.length);
              if (next === null) return false;
              list.current
                ?.querySelectorAll<HTMLElement>("[data-knot]")
                [next]?.focus();
              return true;
            }}
            onPoint={(on) => setPointed(on ? place : null)}
            onReach={() => {
              setReached({ place, chosen });
              motion.current?.face(place);
            }}
          />
        ))}
      </ul>
    </div>
  );
}
