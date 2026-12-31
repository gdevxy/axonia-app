import { useStrandPaint } from "@/components/woven/strand-paint";
import type { TopicMap } from "@/features/expertise/domain/expertise";
import { tagKnot } from "@/features/expertise/ui/map/ball-graph";
import { KnotDetails } from "@/features/expertise/ui/map/KnotDetails";
import { MapPanel } from "@/features/expertise/ui/map/MapPanel";
import { ReadingDetails } from "@/features/expertise/ui/map/ReadingDetails";
import { SHOWN } from "@/features/expertise/ui/map/shown-options";
import type { MapPick } from "@/features/expertise/ui/map/use-map-pick";
import { TermAnswer } from "@/features/expertise/ui/TermAnswer";

/** What a term, a chosen knot or a reading has to say, in that order. */
export function Picked({
  slug,
  map,
  pick,
  matched,
  onSeeWhoKnows,
}: Readonly<{
  slug: string;
  map: TopicMap;
  pick: MapPick;
  /** The tags a typed term names. */
  matched: readonly string[];
  onSeeWhoKnows: (tag: string) => void;
}>) {
  const { graph, groups, chosen, chosenPlace, choose } = pick;
  const { reading, shown, show } = pick;
  const paintOf = useStrandPaint();
  if (matched.length > 0)
    return (
      <MapPanel>
        <TermAnswer
          slug={slug}
          matchedAreas={matched}
          onSeeWhoKnows={onSeeWhoKnows}
          onChooseMatchedArea={(tag) => choose(tagKnot(tag))}
        />
      </MapPanel>
    );
  if (chosen !== null)
    return (
      <MapPanel
        about={chosen}
        style={paintOf(graph.knots[chosenPlace]?.strand ?? null).style}
        onClose={() => choose(null)}
      >
        <KnotDetails
          slug={slug}
          chosen={chosen}
          topics={map.topics}
          links={map.links}
          groups={groups}
          onChoose={choose}
          onSeeWhoKnows={onSeeWhoKnows}
        />
      </MapPanel>
    );
  if (reading === null) return null;
  return (
    <MapPanel about={shown} onClose={() => show("everything")}>
      <ReadingDetails
        title={SHOWN.find(({ id }) => id === shown)!.label}
        reading={reading}
        onChoose={(tag) => choose(tagKnot(tag))}
      />
    </MapPanel>
  );
}
