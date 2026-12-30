import type { CSSProperties } from "react";
import { useParams } from "react-router-dom";

import { useStrandPaint } from "@/components/woven/strand-paint";
import { useStrandsOfSession } from "@/features/strands/api/use-strands-of-session";

const ACCENT = { "--strand": "var(--primary)" } as CSSProperties;

/** The colour a session's row takes: its first subject's, or the accent for the next one while it has none. */
export function useSessionPaint(
  sessionId: number | null,
  nextUp = false,
): CSSProperties {
  const { slug = "" } = useParams();
  const paint = useStrandPaint();
  const [first] = useStrandsOfSession(slug)(sessionId);
  if (first === undefined && nextUp) return ACCENT;
  return paint(first ?? null).style;
}
