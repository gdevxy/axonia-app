import { Plus } from "lucide-react";
import { useState } from "react";

import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Button } from "@/components/ui/Button";
import { Skeleton } from "@/components/ui/Skeleton";
import {
  useCurationSuggestions,
  useCurationVocabulary,
} from "@/features/expertise/api/use-curation";
import { useExpertiseMap } from "@/features/expertise/api/use-expertise-map";
import {
  useNamedAreaActions,
  useNamedAreas,
} from "@/features/expertise/api/use-named-areas";
import { useTagDismissal } from "@/features/expertise/api/use-tag-dismissal";
import { useTagLifecycle } from "@/features/expertise/api/use-tag-lifecycle";
import { useTagMerge } from "@/features/expertise/api/use-tag-merge";
import {
  boardOf,
  mergedNames,
  tagsOnBoard,
} from "@/features/expertise/ui/curation/curation-board";
import { CurationBoard } from "@/features/expertise/ui/curation/CurationBoard";
import {
  CurationDialogs,
  type CurationQuestion,
} from "@/features/expertise/ui/curation/CurationDialogs";
import { LookAlikes } from "@/features/expertise/ui/curation/LookAlikes";
import { useTagSelection } from "@/features/expertise/ui/curation/use-tag-selection";
import { failedToLoad } from "@/lib/failed-to-load";

function BoardLoading() {
  return (
    <div role="status" aria-label="Loading" className="grid gap-4">
      {[0, 1, 2].map((row) => (
        <Skeleton key={row} className="h-32" />
      ))}
    </div>
  );
}

/** Null until both the tags and the subjects are there. */
function readBoard(
  vocabulary: ReturnType<typeof useCurationVocabulary>,
  namedAreas: ReturnType<typeof useNamedAreas>,
) {
  const isLoaded =
    vocabulary.data !== undefined && namedAreas.data !== undefined;
  return {
    board: isLoaded ? boardOf(vocabulary.data, namedAreas.data) : null,
    failed: [vocabulary, namedAreas].find(failedToLoad),
  };
}

export function TagCurationView({ slug }: Readonly<{ slug: string }>) {
  const suggestions = useCurationSuggestions(slug);
  const vocabulary = useCurationVocabulary(slug);
  const namedAreas = useNamedAreas(slug);
  const map = useExpertiseMap(slug);
  const subjectActions = useNamedAreaActions(slug);
  const tagMerge = useTagMerge(slug);
  const tagActions = useTagLifecycle(slug);
  const { dismissPair } = useTagDismissal(slug);
  const selection = useTagSelection();
  const [question, setQuestion] = useState<CurationQuestion | null>(null);

  const { board, failed } = readBoard(vocabulary, namedAreas);

  return (
    <section className="flex flex-col gap-8">
      <PageHeader
        title="Curation"
        description="Drag a tag into a subject, or onto another tag to merge the two."
        className="lg:items-center"
        action={
          <Button
            variant="secondary"
            onPress={() => setQuestion({ ask: "new subject", tags: [] })}
          >
            <Plus size={16} aria-hidden />
            New subject
          </Button>
        }
      />
      <LookAlikes
        suggestions={suggestions.data ?? []}
        merged={mergedNames(board)}
        onKeep={(kept, merged) => tagMerge.mergeInto([merged], kept)}
        onKeepBoth={dismissPair}
      />
      {failed !== undefined && (
        <LoadFailed message="Could not load the tags." query={failed} />
      )}
      {failed === undefined && board === null && <BoardLoading />}
      {board !== null &&
        (tagsOnBoard(board).length === 0 && board.subjects.length === 0 ? (
          <EmptyState
            title="No tags yet"
            description="Tags appear here with the first talk, idea or resource that carries one."
          />
        ) : (
          <CurationBoard
            slug={slug}
            board={board}
            map={map.data ?? null}
            selection={selection}
            subjectActions={subjectActions}
            tagMerge={tagMerge}
            onAsk={setQuestion}
          />
        ))}
      <CurationDialogs
        slug={slug}
        question={question}
        existingTags={(vocabulary.data ?? []).map((area) => area.canonicalTag)}
        subjectActions={subjectActions}
        tagActions={tagActions}
        onDone={() => {
          selection.clear();
          setQuestion(null);
        }}
        onCancel={() => setQuestion(null)}
      />
    </section>
  );
}
