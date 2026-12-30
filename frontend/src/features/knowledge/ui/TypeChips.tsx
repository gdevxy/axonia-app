import { FilterToggleChip } from "@/components/patterns/FilterToggleChip";
import { useArtifactTypes } from "@/features/knowledge/api/use-artifact-types";
import { TypeIcon } from "@/features/knowledge/ui/type-visual";

export const ALL_TYPES = 0;

interface Props {
  selected: number;
  onSelect: (typeId: number) => void;
}

/** The artifact types as pills; picking the open one again, or All, clears the filter. */
export function TypeChips({ selected, onSelect }: Readonly<Props>) {
  const types = useArtifactTypes();
  return (
    <div
      role="group"
      aria-label="Type"
      className="relative -my-1 flex [scrollbar-width:none] items-center gap-2 py-1 *:shrink-0 max-sm:-mx-4 max-sm:overflow-x-auto max-sm:px-4 sm:flex-wrap"
    >
      <FilterToggleChip
        active={selected === ALL_TYPES}
        onToggle={() => onSelect(ALL_TYPES)}
      >
        All
      </FilterToggleChip>
      {(types.data ?? []).map((type) => (
        <FilterToggleChip
          key={type.id}
          active={selected === type.id}
          onToggle={() => onSelect(selected === type.id ? ALL_TYPES : type.id)}
          icon={
            <TypeIcon
              typeId={type.id}
              label={type.label}
              icon={type.icon}
              accentColor={type.accentColor}
              size={15}
              className="bg-transparent p-0"
            />
          }
        >
          {type.label}
        </FilterToggleChip>
      ))}
    </div>
  );
}
