import type { Ref } from "react";

import type {
  MapContributions,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import { BallOfThreads } from "@/features/expertise/ui/map/BallOfThreads";
import { BESIDE } from "@/features/expertise/ui/map/beside";
import type { Picture } from "@/features/expertise/ui/map/MapLead";
import { MapZoom } from "@/features/expertise/ui/map/MapZoom";
import { OverTime } from "@/features/expertise/ui/map/OverTime";
import type { MapPick } from "@/features/expertise/ui/map/use-map-pick";
import type { TermSearch } from "@/features/expertise/ui/map/use-map-search";
import type { useMapZoom } from "@/features/expertise/ui/map/use-map-zoom";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

/** The panel's width and the air before it. */
const PANEL_ROOM = 344;

/** The picture itself, making room for the panel where that stands beside it. */
export function MapPicture({
  picture,
  topics,
  contributions,
  search,
  pick,
  view,
  boxRef,
  beside,
  selectedId,
  onSelect,
}: Readonly<{
  picture: Picture;
  topics: TopicNode[];
  contributions: MapContributions | undefined;
  search: TermSearch;
  pick: MapPick;
  view: ReturnType<typeof useMapZoom>;
  boxRef: Ref<HTMLDivElement>;
  /** A panel is open. */
  beside: boolean;
  /** The contribution opened on the picture over time. */
  selectedId: number | null;
  onSelect: (signalId: number | null) => void;
}>) {
  const wide = useMediaQuery(BESIDE);
  const { graph, chosenPlace, choose } = pick;
  const { zoom, setZoom, zoomBy } = view;
  const overTime = picture === "time";
  // Bands are cut to their room, so it is made while a term is typed: made with the answer, it would end the echo.
  const makesRoom = overTime && (beside || search.term.trim() !== "");
  return (
    <div
      ref={boxRef}
      className={cn(
        "relative h-[24rem] min-w-0 sm:h-[62svh] sm:min-h-96 xl:h-full",
        makesRoom && "xl:mr-86",
      )}
    >
      {overTime ? (
        <OverTime
          topics={topics}
          groups={pick.groups}
          contributions={contributions}
          highlight={pick.pointedOut}
          search={search}
          zoom={zoom}
          onZoomBy={zoomBy}
          selectedId={selectedId}
          onSelect={onSelect}
        />
      ) : (
        <BallOfThreads
          graph={graph}
          round={picture === "ball"}
          zoom={zoom}
          onZoomBy={zoomBy}
          attention={pick.attention}
          chosen={chosenPlace === -1 ? null : chosenPlace}
          onChoose={(place) =>
            choose(place === null ? null : graph.knots[place]!.id)
          }
          covered={wide && beside ? PANEL_ROOM : 0}
        />
      )}
      <MapZoom
        zoom={zoom}
        onZoom={setZoom}
        className={overTime ? "top-0 left-0" : "bottom-2 left-2"}
      />
    </div>
  );
}
