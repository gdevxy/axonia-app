import { useState } from "react";

import { Select } from "@/components/ui/Select";
import { useMapContributions } from "@/features/expertise/api/use-map-contributions";
import type { TopicMap } from "@/features/expertise/domain/expertise";
import { MapLead, type Picture } from "@/features/expertise/ui/map/MapLead";
import { MapLegend } from "@/features/expertise/ui/map/MapLegend";
import { MapPicture } from "@/features/expertise/ui/map/MapPicture";
import { Picked } from "@/features/expertise/ui/map/Picked";
import { SHOWN } from "@/features/expertise/ui/map/shown-options";
import { useMapPick } from "@/features/expertise/ui/map/use-map-pick";
import { useMapSearch } from "@/features/expertise/ui/map/use-map-search";
import { useMapZoom } from "@/features/expertise/ui/map/use-map-zoom";
import { matchSummary } from "@/features/expertise/ui/map-search";

export function ExpertiseMap({
  slug,
  map,
  onSeeWhoKnows,
}: Readonly<{
  slug: string;
  map: TopicMap;
  onSeeWhoKnows: (tag: string) => void;
}>) {
  const { topics } = map;
  const [picture, setPicture] = useState<Picture>("ball");
  const [box, setBox] = useState<HTMLDivElement | null>(null);
  const view = useMapZoom(box);
  const { data: contributions } = useMapContributions(slug, true);
  const search = useMapSearch(topics, contributions);
  const pick = useMapPick(map, search);
  const { groups, reading, shown, show, chosen, choose } = pick;

  function choosePicture(next: Picture) {
    setPicture(next);
    view.setZoom(1);
  }

  const opens =
    search.matched.length > 0 || chosen !== null || reading !== null;

  return (
    <section className="grid grid-cols-1 gap-x-6 gap-y-4 xl:h-[max(34rem,calc(100dvh-13rem))] xl:grid-cols-[17rem_minmax(0,1fr)] xl:grid-rows-[auto_minmax(0,1fr)]">
      <MapLead
        picture={picture}
        onPicture={choosePicture}
        term={search.term}
        onTerm={search.setTerm}
        found={search.found === null ? null : matchSummary(search.found)}
      />
      <div className="relative flex min-w-0 flex-col gap-4 xl:col-start-2 xl:row-span-2 xl:row-start-1">
        <MapPicture
          picture={picture}
          topics={topics}
          contributions={contributions}
          search={search}
          pick={pick}
          view={view}
          boxRef={setBox}
          beside={opens}
        />
        {opens && (
          <Picked
            slug={slug}
            map={map}
            pick={pick}
            matched={search.matched}
            onSeeWhoKnows={onSeeWhoKnows}
          />
        )}
      </div>
      <div className="relative flex min-h-0 flex-col gap-4 xl:-ml-3 xl:overflow-y-auto xl:pl-3">
        <Select
          label="Show"
          hideLabel
          value={shown}
          options={SHOWN}
          onChange={show}
          className="sm:max-w-64"
        />
        <MapLegend
          groups={groups}
          chosen={chosen}
          onChoose={choose}
          asks={
            picture !== "time" &&
            topics.some(({ openToQuestionsCount }) => openToQuestionsCount > 0)
          }
        />
      </div>
    </section>
  );
}
