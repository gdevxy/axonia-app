import { useState } from "react";

import { useStrandPaint } from "@/components/woven/strand-paint";
import { ThreadField } from "@/components/woven/ThreadField";
import { trunkThread } from "@/components/woven/trunk";
import type { useNamedAreaActions } from "@/features/expertise/api/use-named-areas";
import type { useTagMerge } from "@/features/expertise/api/use-tag-merge";
import type { TopicMap } from "@/features/expertise/domain/expertise";
import {
  type Board,
  type BoardTag,
  canMergeInto,
  isFound,
  movedWords,
  pickedWords,
  subjectOf,
  tagsOnBoard,
} from "@/features/expertise/ui/curation/curation-board";
import type { CurationQuestion } from "@/features/expertise/ui/curation/CurationDialogs";
import type { Drop } from "@/features/expertise/ui/curation/drop";
import { LooseTags } from "@/features/expertise/ui/curation/LooseTags";
import { NoSubjectsYet } from "@/features/expertise/ui/curation/NoSubjectsYet";
import {
  SelectedTags,
  type SelectionActions,
} from "@/features/expertise/ui/curation/SelectedTags";
import {
  SubjectCard,
  subjectKnot,
} from "@/features/expertise/ui/curation/SubjectCard";
import { TagInHand } from "@/features/expertise/ui/curation/TagChip";
import { TagDrag } from "@/features/expertise/ui/curation/TagDrag";
import type { TagHandling } from "@/features/expertise/ui/curation/TagPile";
import { useBoardKeys } from "@/features/expertise/ui/curation/use-board-keys";
import type { TagSelection } from "@/features/expertise/ui/curation/use-tag-selection";
import { useStrands } from "@/features/strands/api/use-strands";

/** The place of a subject among the community's strands, which gives it its colour. */
function useStrandOfSubject(slug: string) {
  const strands = useStrands(slug).data?.strands ?? [];
  return (id: number) => {
    const index = strands.findIndex(({ key }) => key === `area:${id}`);
    return index === -1 ? null : { index, count: strands.length };
  };
}

/** Puts tags where they were let go or sent, and leaves the ones already there alone. */
function useMoves(
  board: Board,
  {
    placeInNamedArea,
    removeFromNamedArea,
  }: ReturnType<typeof useNamedAreaActions>,
) {
  return (names: readonly string[], subject: number | null) => {
    for (const name of names) {
      if (subjectOf(board, name) === subject) continue;
      if (subject === null) removeFromNamedArea(name);
      else placeInNamedArea(subject, name);
    }
  };
}

/** Every tag of the community on one board: in its subject, or beside them all. */
export function CurationBoard({
  slug,
  board,
  map,
  selection: { selected, toggle, clear },
  subjectActions,
  tagMerge: { mergeInto, splitOff },
  onAsk,
}: Readonly<{
  slug: string;
  board: Board;
  /** Null while it is unknown. */
  map: TopicMap | null;
  selection: TagSelection;
  subjectActions: ReturnType<typeof useNamedAreaActions>;
  tagMerge: ReturnType<typeof useTagMerge>;
  onAsk: (question: CurationQuestion) => void;
}>) {
  const [term, setTerm] = useState("");
  const [lifted, setLifted] = useState<string | null>(null);
  const [absorbing, setAbsorbing] = useState<string | null>(null);
  const strandOf = useStrandOfSubject(slug);
  const paint = useStrandPaint();
  const move = useMoves(board, subjectActions);
  const [moved, setMoved] = useState("");

  const all = tagsOnBoard(board);
  const picked = all.filter(({ name }) => selected.has(name));
  const pickedNames = picked.map(({ name }) => name);
  const travelling = (name: string) =>
    selected.has(name) ? pickedNames : [name];
  const onTheWay = lifted === null ? [] : travelling(lifted);
  const onTheWayTags = all.filter(({ name }) => onTheWay.includes(name));
  const inHand = all.find(({ name }) => name === lifted);
  const onMap = map && new Set(map.topics.map((topic) => topic.canonicalTag));

  const handling: TagHandling = {
    stateOf: (tag: BoardTag) => ({
      isSelected: selected.has(tag.name),
      isTravelling: onTheWay.includes(tag.name),
      isQuiet: !isFound(tag, term),
      isOffMap:
        onMap !== null &&
        !onMap.has(tag.name) &&
        subjectOf(board, tag.name) !== null,
      takesMerge: canMergeInto(tag.name, onTheWayTags),
      isAbsorbing: absorbing === tag.name,
    }),
    onToggle: toggle,
    onAbsorbed: () => setAbsorbing(null),
  };

  const { root, comeBackTo } = useBoardKeys({
    isPicked: picked.length > 0 && lifted === null,
    onClear: clear,
  });

  function put(names: readonly string[], subject: number | null) {
    move(names, subject);
    setMoved(movedWords(board, names, subject));
  }

  function drop(name: string, to: Drop) {
    const names = travelling(name);
    if (to.kind === "put") put(names, to.subject);
    else {
      mergeInto(
        names.filter((each) => each !== to.into),
        to.into,
      );
      setAbsorbing(to.into);
    }
    clear();
  }

  const actions: SelectionActions = {
    onPut: (subject) => {
      put(pickedNames, subject);
      comeBackTo(pickedNames[0]);
      clear();
    },
    onNewSubject: () => {
      comeBackTo(pickedNames[0]);
      onAsk({ ask: "new subject", tags: pickedNames });
    },
    onMerge: (into) => {
      comeBackTo(into);
      drop(into, { kind: "merge", into });
    },
    onSplit: (alias, from) => {
      comeBackTo(from);
      splitOff(alias, from);
      clear();
    },
    onRename: (tag) => onAsk({ ask: "rename tag", tag }),
    onDelete: (tag) => onAsk({ ask: "delete tag", tag }),
    onClear: () => {
      comeBackTo(pickedNames[0]);
      clear();
    },
  };

  const subjects = board.subjects.map((subject) => ({
    subject,
    ...paint(strandOf(subject.area.id)),
  }));

  return (
    <TagDrag
      inHand={inHand && <TagInHand tag={inHand} others={onTheWay.length - 1} />}
      onLift={setLifted}
      onDrop={drop}
    >
      <ThreadField
        threads={subjects.map(({ subject, ...strand }, place) =>
          trunkThread(subjectKnot(subject.area.id), place, strand),
        )}
      >
        <div ref={root} className="group/board">
          <p role="status" className="sr-only">
            {pickedWords(pickedNames) ?? moved}
          </p>
          <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem] lg:gap-8">
            <div className="grid min-w-0 gap-4">
              {subjects.length === 0 && (
                <NoSubjectsYet
                  map={map}
                  onStart={(tags) => onAsk({ ask: "new subject", tags })}
                />
              )}
              {subjects.map(({ subject, style }) => (
                <SubjectCard
                  key={subject.area.id}
                  subject={subject}
                  style={style}
                  handling={handling}
                  onRename={() =>
                    onAsk({ ask: "rename subject", area: subject.area })
                  }
                  onDelete={() =>
                    onAsk({ ask: "delete subject", area: subject.area })
                  }
                />
              ))}
            </div>
            <LooseTags
              tags={board.loose}
              term={term}
              onTerm={setTerm}
              handling={handling}
            />
          </div>
          <SelectedTags
            tags={picked}
            subjects={board.subjects.map(({ area }) => area)}
            isHeld={pickedNames.some((name) => subjectOf(board, name) !== null)}
            actions={actions}
          />
        </div>
      </ThreadField>
    </TagDrag>
  );
}
