import type { ReactNode } from "react";
import { Link } from "react-router-dom";

import { useStrandPaint } from "@/components/woven/strand-paint";
import type {
  TopicLink,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import { compareTags } from "@/features/expertise/ui/compare-tags";
import { subjectKnot, tagKnot } from "@/features/expertise/ui/map/ball-graph";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";
import { WhoKnowsSection } from "@/features/expertise/ui/WhoKnowsSection";
import { subjectPath } from "@/features/strands/domain/subjects";
import { plural, pluralWord } from "@/lib/plural";

const MOST_BESIDE = 12;

export interface KnotDetailsProps {
  slug: string;
  chosen: string;
  topics: readonly TopicNode[];
  links: readonly TopicLink[];
  groups: readonly DrawnGroup[];
  onChoose: (knot: string) => void;
  onSeeWhoKnows: (tag: string) => void;
}

const WAY_ON =
  "bg-primary text-primary-foreground hover:bg-primary-hover focus-visible:ring-focus-ring flex min-h-11 cursor-pointer items-center justify-center rounded-full px-5 text-center text-base font-semibold outline-none focus-visible:ring-2 focus-visible:ring-offset-2";

function Chips({
  title,
  children,
}: Readonly<{ title: string; children: ReactNode }>) {
  return (
    <section className="flex flex-col gap-2">
      <h3 className="text-muted-foreground text-sm">{title}</h3>
      <ul className="flex flex-wrap gap-1.5">{children}</ul>
    </section>
  );
}

function TagButton({
  tag,
  label,
  groups,
  onChoose,
}: Readonly<{
  tag: string;
  label?: string;
  groups: readonly DrawnGroup[];
  onChoose: (knot: string) => void;
}>) {
  const paintOf = useStrandPaint();
  const strand = groups.find(({ tags }) => tags.includes(tag))?.strand ?? null;
  return (
    <li style={paintOf(strand).style}>
      <button
        type="button"
        aria-label={label}
        onClick={() => onChoose(tagKnot(tag))}
        className="border-strand/50 hover:border-strand focus-visible:ring-focus-ring min-h-8 cursor-pointer rounded-full border px-3 text-sm break-all outline-none focus-visible:ring-2"
      >
        {tag}
      </button>
    </li>
  );
}

function practice({
  practitionerCount,
  openToQuestionsCount,
}: TopicNode): string {
  const practise = practitionerCount === 1 ? "practises" : "practise";
  const take = openToQuestionsCount === 1 ? "takes" : "take";
  const known =
    practitionerCount === 0
      ? "Nobody practises it yet"
      : `${plural(practitionerCount, "person")} ${practise} it`;
  return openToQuestionsCount === 0
    ? known
    : `${known}, ${openToQuestionsCount} ${take} questions`;
}

function TagDetails({
  slug,
  topic,
  links,
  groups,
  onChoose,
  onSeeWhoKnows,
}: Readonly<
  Omit<KnotDetailsProps, "chosen" | "topics"> & { topic: TopicNode }
>) {
  const tag = topic.canonicalTag;
  const paintOf = useStrandPaint();
  const subject = groups.find(
    ({ kind, tags }) => kind === "named" && tags.includes(tag),
  );
  const beside = links
    .filter(({ a, b }) => a === tag || b === tag)
    .map(({ a, b, weight }) => ({ tag: a === tag ? b : a, weight }))
    .sort((x, y) => y.weight - x.weight || compareTags(x.tag, y.tag))
    .slice(0, MOST_BESIDE);
  return (
    <>
      <div className="flex flex-col items-start gap-1.5">
        <h2 className="font-display pr-10 text-2xl font-semibold break-words">
          {tag}
        </h2>
        <p className="text-muted-foreground text-base">{practice(topic)}</p>
        {subject !== undefined && (
          <button
            type="button"
            onClick={() => onChoose(subjectKnot(subject.name))}
            style={paintOf(subject.strand).style}
            className="text-strand-ink focus-visible:ring-focus-ring cursor-pointer rounded-lg text-left text-base font-medium outline-none hover:underline focus-visible:ring-2"
          >
            In {subject.name}
          </button>
        )}
      </div>
      <WhoKnowsSection slug={slug} tag={tag} />
      {beside.length > 0 && (
        <Chips title="Known by the same people">
          {beside.map((entry) => (
            <TagButton
              key={entry.tag}
              tag={entry.tag}
              label={`${entry.tag}, ${entry.weight} shared ${pluralWord(entry.weight, "person")}`}
              groups={groups}
              onChoose={onChoose}
            />
          ))}
        </Chips>
      )}
      <button
        type="button"
        onClick={() => onSeeWhoKnows(tag)}
        className={WAY_ON}
      >
        See who knows {tag}
      </button>
    </>
  );
}

function SubjectDetails({
  slug,
  group,
  groups,
  onChoose,
}: Readonly<
  Pick<KnotDetailsProps, "slug" | "groups" | "onChoose"> & { group: DrawnGroup }
>) {
  return (
    <>
      <h2 className="font-display pr-10 text-2xl font-semibold break-words">
        {group.name}
      </h2>
      <Chips title={plural(group.tags.length, "tag")}>
        {group.tags.map((tag) => (
          <TagButton key={tag} tag={tag} groups={groups} onChoose={onChoose} />
        ))}
      </Chips>
      <Link to={subjectPath(slug, `area:${group.id}`)} className={WAY_ON}>
        Open {group.name}
      </Link>
    </>
  );
}

/** What a chosen knot is: who knows a tag and what lies beside it, or what a subject holds. */
export function KnotDetails({
  chosen,
  topics,
  ...rest
}: Readonly<KnotDetailsProps>) {
  const group = rest.groups.find(
    ({ kind, name }) => kind === "named" && subjectKnot(name) === chosen,
  );
  if (group !== undefined) return <SubjectDetails {...rest} group={group} />;
  const topic = topics.find(
    ({ canonicalTag }) => tagKnot(canonicalTag) === chosen,
  );
  return topic === undefined ? null : <TagDetails {...rest} topic={topic} />;
}
