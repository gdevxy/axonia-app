import { CommunityTagInput } from "@/features/expertise/ui/CommunityTagInput";

interface Props {
  slug: string;
  value: string[];
  onChange: (tags: string[]) => void;
  onBusyChange: (busy: boolean, leftOut: boolean) => void;
}

/**
 * What a talk was about, for a slot that carries no backlog topic: the only thing that lets a
 * backfilled or ad-hoc talk feed the expertise graph. Never offered beside a topic, since a slot
 * has a topic or its own tags, never both.
 */
export function SlotTagsField({
  slug,
  value,
  onChange,
  onBusyChange,
}: Readonly<Props>) {
  return (
    <CommunityTagInput
      slug={slug}
      label="Tags"
      value={value}
      onChange={onChange}
      onBusyChange={onBusyChange}
      placeholder="Add a tag"
    />
  );
}
