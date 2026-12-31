import { useParams, useSearchParams } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Skeleton } from "@/components/ui/Skeleton";
import { useLearningPage } from "@/features/learning/api/use-learning";
import type { LearningPage as Learning } from "@/features/learning/domain/learning";
import { AddIntentField } from "@/features/learning/ui/AddIntentField";
import { UnwantedArea } from "@/features/learning/ui/UnwantedArea";
import { WantedList } from "@/features/learning/ui/WantedList";
import { normalizeTag } from "@/lib/normalize-tag";

/** The area in its stored form, so a hand-typed `?area=Kubernetes` reads as the row it names, and a blank one opens nothing. */
function openedArea(raw: string | null): string | null {
  const tag = raw === null ? "" : normalizeTag(raw);
  return tag === "" ? null : tag;
}

const takesMore = (page: Learning) =>
  page.member && !page.archived && page.mine.length < page.limit;

function Header({
  slug,
  page,
}: Readonly<{ slug: string; page: Learning | undefined }>) {
  if (page?.member !== true) return <PageHeader title="Want to learn" />;
  return (
    <PageHeader
      title="Want to learn"
      description={`${page.mine.length} of ${page.limit} on my list`}
      className="lg:items-center"
      action={
        takesMore(page) && (
          <div className="w-full sm:max-w-md">
            <AddIntentField
              slug={slug}
              held={page.mine.map((area) => area.tag)}
              wanted={page.wanted}
            />
          </div>
        )
      }
    />
  );
}

function Unwanted({
  slug,
  page,
  tag,
}: Readonly<{ slug: string; page: Learning; tag: string }>) {
  const isWanted = page.wanted.some((area) => area.tag === tag);
  if (isWanted || !takesMore(page)) return null;
  return <UnwantedArea slug={slug} tag={tag} />;
}

/** What the community wants to learn, against who can be asked, with the reader's own list in it. */
export function LearningPage() {
  const { slug = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const page = useLearningPage(slug);
  const opened = openedArea(params.get("area"));

  function open(tag: string | null) {
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        if (tag === null) next.delete("area");
        else next.set("area", tag);
        return next;
      },
      { replace: true },
    );
  }

  return (
    <section className="flex flex-col gap-9">
      <Header slug={slug} page={page.data} />
      {page.isLoading && (
        <div role="status" aria-label="Loading">
          <Skeleton className="h-48" />
        </div>
      )}
      {page.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          Could not load learning.
        </p>
      )}
      {page.data !== undefined && opened !== null && (
        <Unwanted slug={slug} page={page.data} tag={opened} />
      )}
      {page.data?.wanted.length === 0 && (
        <EmptyState
          title="Nothing wanted yet"
          description="A subject shows up here with the first person who wants to learn it."
        />
      )}
      {page.data !== undefined && page.data.wanted.length > 0 && (
        <WantedList
          slug={slug}
          page={page.data}
          opened={opened}
          onOpen={open}
        />
      )}
    </section>
  );
}
