import type { Section } from "@/features/events/domain/section";
import { SectionTypeIcon } from "@/features/events/ui/section-type-visual";
import { cn } from "@/lib/cn";

/** Where a section sits on the thread: its type's icon, lit in its type's colour. */
export function SectionNode({
  section,
  accent,
  compact = false,
}: Readonly<{
  section: Pick<
    Section,
    "sectionType" | "sectionTypeIcon" | "sectionTypeId" | "title"
  >;
  accent: string;
  /** Smaller, for a programme told in short. */
  compact?: boolean;
}>) {
  return (
    <span
      aria-hidden
      className={cn(
        "bg-background relative mx-auto grid size-12 place-items-center rounded-full shadow-[0_0_1.75rem_color-mix(in_srgb,var(--accent)_45%,transparent)] max-sm:size-10",
        compact && "size-10",
      )}
    >
      <SectionTypeIcon
        typeId={section.sectionTypeId ?? 0}
        label={section.sectionType ?? section.title ?? "Section"}
        icon={section.sectionTypeIcon}
        accentColor={accent}
        size={compact ? 18 : 20}
        className="size-full rounded-full border border-[color-mix(in_srgb,var(--k)_55%,transparent)] p-0"
      />
    </span>
  );
}
