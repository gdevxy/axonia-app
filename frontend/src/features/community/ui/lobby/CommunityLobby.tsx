import type { InfiniteData } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { Link } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageGoesOn } from "@/components/patterns/PageGoesOn";
import { PageHeader } from "@/components/patterns/PageHeader";
import { buttonClass } from "@/components/ui/Button";
import { SearchField } from "@/components/ui/SearchField";
import {
  useLobby,
  useLobbySearch,
  useShelfSlugs,
} from "@/features/community/api/use-lobby";
import type { Lobby, LobbyItem } from "@/features/community/domain/lobby";
import { LOBBY_COLUMN } from "@/features/community/ui/lobby/lobby-column";
import { CREATE_HERO } from "@/features/community/ui/lobby/lobby-copy";
import { LobbyDeparture } from "@/features/community/ui/lobby/lobby-departure";
import {
  LobbyMorphClaims,
  type MorphClaims,
} from "@/features/community/ui/lobby/lobby-morph";
import { LobbyCreateHero } from "@/features/community/ui/lobby/LobbyCreateHero";
import {
  LobbyFront,
  SHELVES_ID,
} from "@/features/community/ui/lobby/LobbyFront";
import {
  CardSkeletons,
  LobbySearchGrid,
  LobbyShelfGrid,
  SEARCH_LIST,
} from "@/features/community/ui/lobby/LobbyGrid";
import { LobbyShelfRow } from "@/features/community/ui/lobby/LobbyShelfRow";
import { LobbyThreshold } from "@/features/community/ui/lobby/LobbyThreshold";
import {
  type LobbyFaces,
  useLobbyFaces,
} from "@/features/community/ui/lobby/use-lobby-faces";
import { useOrganizationNerve } from "@/features/community/ui/lobby/use-organization-nerve";
import { cn } from "@/lib/cn";
import { failedToLoad } from "@/lib/failed-to-load";
import type { Page } from "@/lib/page";

const GRID_SHELVES = new Set(["OTHERS", "EXPLORE"]);

function LobbyShelves({
  lobby,
  faces,
  onOpenThreshold,
}: Readonly<{
  lobby: Lobby | undefined;
  faces: LobbyFaces;
  onOpenThreshold: (item: LobbyItem) => void;
}>) {
  if (lobby === undefined) return <CardSkeletons count={4} />;
  return (
    <div className="flex flex-col gap-16">
      {lobby.shelves.map((shelf) =>
        GRID_SHELVES.has(shelf.key) ? (
          <LobbyShelfGrid
            key={shelf.key}
            shelf={shelf}
            faces={faces}
            onOpenThreshold={onOpenThreshold}
          />
        ) : (
          <LobbyShelfRow
            key={shelf.key}
            shelf={shelf}
            faces={faces}
            onOpenThreshold={onOpenThreshold}
          />
        ),
      )}
    </div>
  );
}

function isEmpty(lobby: Lobby | undefined): boolean {
  return lobby !== undefined && lobby.shelves.length === 0;
}

function everyItem(lobby: Lobby | undefined) {
  if (lobby === undefined) return [];
  return lobby.shelves.flatMap((shelf) => shelf.items);
}

function slugsOf(items: readonly LobbyItem[]): string[] {
  return items.map((item) => item.slug);
}

function matchSlugs(search: InfiniteData<Page<LobbyItem>> | undefined) {
  return slugsOf(search?.pages.flatMap((page) => page.content) ?? []);
}

/** Which surface wears each community's morph names right now; see `LobbyMorphClaims`. */
function useMorphClaims(lobby: Lobby | undefined, q: string): MorphClaims {
  const shelves = useShelfSlugs(lobby);
  const search = useLobbySearch(q).data;
  const searching = q.trim() !== "";
  return useMemo<MorphClaims>(
    () => ({
      lists: searching
        ? [[SEARCH_LIST, matchSlugs(search)]]
        : [...shelves.entries()],
    }),
    [searching, search, shelves],
  );
}

function Tools({
  q,
  onSearch,
  searchable,
  canCreate,
}: Readonly<{
  q: string;
  onSearch: (q: string) => void;
  searchable: boolean;
  canCreate: boolean;
}>) {
  if (!searchable) return null;
  return (
    <div className="flex flex-wrap items-center gap-3 lg:col-start-2 lg:row-start-1 lg:pt-2">
      <SearchField
        label="Search communities"
        placeholder="Search communities"
        value={q}
        onChange={onSearch}
        className="min-w-52 flex-1 sm:w-64 sm:flex-none"
      />
      {canCreate && (
        <Link to="/communities/new" className={buttonClass()}>
          {CREATE_HERO.label}
        </Link>
      )}
    </div>
  );
}

/**
 * The organization's front page: every community that met as a strand of one nerve, then the
 * shelves. Typing a search trades both for one grid of matches, and the field stays where it is.
 */
export function CommunityLobby({
  canCreate,
}: Readonly<{ canCreate: boolean }>) {
  const [q, setQ] = useState("");
  const [threshold, setThreshold] = useState<LobbyItem | null>(null);
  const lobby = useLobby();
  const items = everyItem(lobby.data);
  const faces = useLobbyFaces(items);
  const searching = q.trim() !== "";
  const claims = useMorphClaims(lobby.data, q);
  const nerve = useOrganizationNerve(!searching);
  const empty = isEmpty(lobby.data);

  if (failedToLoad(lobby)) {
    return (
      <div className="flex flex-col gap-8">
        <PageHeader title="Communities" />
        <LoadFailed
          inline
          message="Could not load communities."
          query={lobby}
        />
      </div>
    );
  }
  if (empty) return <LobbyCreateHero canCreate={canCreate} />;

  return (
    <LobbyDeparture>
      <LobbyMorphClaims claims={claims}>
        <PageGoesOn
          label="More communities"
          offered={!searching}
          first={
            <LobbyFront
              nerve={nerve}
              items={items}
              folded={searching}
              tools={
                <Tools
                  q={q}
                  onSearch={setQ}
                  searchable={lobby.data !== undefined}
                  canCreate={canCreate}
                />
              }
            />
          }
        >
          <div id={SHELVES_ID} className={cn(LOBBY_COLUMN, "scroll-mt-8 pt-7")}>
            {searching ? (
              <LobbySearchGrid q={q} onOpenThreshold={setThreshold} />
            ) : (
              <LobbyShelves
                lobby={lobby.data}
                faces={faces}
                onOpenThreshold={setThreshold}
              />
            )}
          </div>
        </PageGoesOn>
        <LobbyThreshold item={threshold} onClose={() => setThreshold(null)} />
      </LobbyMorphClaims>
    </LobbyDeparture>
  );
}
