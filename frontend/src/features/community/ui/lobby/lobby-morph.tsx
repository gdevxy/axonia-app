import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useLayoutEffect,
  useMemo,
  useState,
} from "react";
import { flushSync } from "react-dom";

import { communityMorphId } from "@/components/patterns/morph/MorphPart";

/** Where a community shows on the lobby: its open threshold, or a card in a list. */
export type MorphSurface =
  { kind: "threshold" } | { kind: "card"; list: string; index: number };

export interface MorphClaims {
  /** Every list of cards, in render order, with its communities in their order. */
  lists: ReadonlyArray<readonly [string, readonly string[]]>;
}

/** The surface a community is being left from: it wears the names for the morph out. */
interface Leaving {
  slug: string;
  surface: string;
}

function ownerOf(
  claims: MorphClaims,
  threshold: string | null,
  leaving: Leaving | null,
  slug: string,
): string | null {
  if (leaving?.slug === slug) return leaving.surface;
  if (threshold === slug) return "threshold";
  for (const [list, slugs] of claims.lists) {
    const index = slugs.indexOf(slug);
    if (index !== -1) return `${list}:${index}`;
  }
  return null;
}

function keyOf(surface: MorphSurface): string {
  return surface.kind === "card"
    ? `${surface.list}:${surface.index}`
    : surface.kind;
}

const THRESHOLD: MorphSurface = { kind: "threshold" };

interface LobbyMorphValue {
  owns: (slug: string, surface: MorphSurface) => boolean;
  leave: (slug: string, surface: MorphSurface) => void;
  setThreshold: (slug: string | null) => void;
}

const LobbyMorph = createContext<LobbyMorphValue>({
  owns: () => true,
  leave: () => undefined,
  setThreshold: () => undefined,
});

/**
 * One community, one set of morph names: a view transition aborts on a name worn twice, and the
 * same community can sit on several shelves and in its threshold at once. The surface being left
 * from wears them, else the open threshold, else the first card in render order.
 */
export function LobbyMorphClaims({
  claims,
  children,
}: Readonly<{
  claims: MorphClaims;
  children: ReactNode;
}>) {
  const [leaving, setLeaving] = useState<Leaving | null>(null);
  const [threshold, setThreshold] = useState<string | null>(null);
  const leave = useCallback((slug: string, surface: MorphSurface) => {
    flushSync(() => setLeaving({ slug, surface: keyOf(surface) }));
  }, []);
  const value = useMemo(
    () => ({
      owns: (slug: string, surface: MorphSurface) =>
        ownerOf(claims, threshold, leaving, slug) === keyOf(surface),
      leave,
      setThreshold,
    }),
    [claims, threshold, leaving, leave],
  );
  return <LobbyMorph value={value}>{children}</LobbyMorph>;
}

/**
 * The threshold wears its community's names for as long as it is on screen, its way out included,
 * so they never go back to the card while the threshold still holds them.
 */
export function useThresholdMorphId(slug: string): string | undefined {
  const { setThreshold } = useContext(LobbyMorph);
  useLayoutEffect(() => {
    setThreshold(slug);
    return () => setThreshold(null);
  }, [setThreshold, slug]);
  return useLobbyMorphId(slug, THRESHOLD);
}

/** The morph id this surface wears for the community, or none when another surface wears it. */
export function useLobbyMorphId(
  slug: string,
  surface: MorphSurface | null,
): string | undefined {
  const { owns } = useContext(LobbyMorph);
  if (surface === null || !owns(slug, surface)) return undefined;
  return communityMorphId(slug);
}

/**
 * Hands the community's morph names to this surface before it navigates, so the morph leaves
 * from the card clicked rather than from another copy of it; the names land before the old view
 * is captured.
 */
export function useLeaveFrom(
  slug: string,
  surface: MorphSurface | null,
): () => void {
  const { leave } = useContext(LobbyMorph);
  return useCallback(() => {
    if (surface !== null) leave(slug, surface);
  }, [leave, slug, surface]);
}
