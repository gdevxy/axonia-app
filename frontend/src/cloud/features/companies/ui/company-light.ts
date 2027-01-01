import { strandColor } from "@/components/nerve/spectrum";
import type { Point } from "@/components/patterns/ceremony/spark-field";
import { lerp } from "@/components/patterns/ceremony/timeline";

const TONES = 24;
export const toneOf = (place: number) =>
  strandColor(Math.round(place * (TONES - 1)), TONES, true);

export const centreOf = (box: DOMRect): Point => ({
  x: box.left + box.width / 2,
  y: box.top + box.height / 2,
});

export const between = (from: Point, to: Point, p: number): Point => ({
  x: lerp(from.x, to.x, p),
  y: lerp(from.y, to.y, p),
});

export const FIBRES = [-1, 0, 1];

export function drawGlow(
  context: CanvasRenderingContext2D,
  at: Point,
  radius: number,
  { tone, alpha }: Readonly<{ tone: string; alpha: number }>,
): void {
  const halo = context.createRadialGradient(at.x, at.y, 0, at.x, at.y, radius);
  halo.addColorStop(0, tone);
  halo.addColorStop(1, "transparent");
  context.globalAlpha = alpha * 0.55;
  context.fillStyle = halo;
  context.beginPath();
  context.arc(at.x, at.y, radius, 0, Math.PI * 2);
  context.fill();
  context.globalAlpha = alpha;
  context.fillStyle = "#ffffff";
  context.beginPath();
  context.arc(at.x, at.y, radius * 0.16, 0, Math.PI * 2);
  context.fill();
}
