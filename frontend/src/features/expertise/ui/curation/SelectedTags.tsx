import { ChevronDown, Merge, Pencil, Split, Trash2, X } from "lucide-react";
import type { ReactNode } from "react";

import { Button, buttonClass } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import { MenuButton, MenuItem, MenuSeparator } from "@/components/ui/Menu";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import {
  type BoardTag,
  mergeNames,
} from "@/features/expertise/ui/curation/curation-board";

const NEW = "new";
const NONE = "none";

export interface SelectionActions {
  /** Into a subject, or into none. */
  readonly onPut: (subject: number | null) => void;
  readonly onNewSubject: () => void;
  readonly onMerge: (into: string) => void;
  readonly onSplit: (alias: string, from: string) => void;
  readonly onRename: (name: string) => void;
  readonly onDelete: (name: string) => void;
  readonly onClear: () => void;
}

const MENU = buttonClass("secondary");

function MenuWords({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <>
      {children}
      <ChevronDown size={16} aria-hidden />
    </>
  );
}

function PutIn({
  subjects,
  isHeld,
  onPut,
  onNewSubject,
}: Readonly<
  Pick<SelectionActions, "onPut" | "onNewSubject"> & {
    subjects: readonly NamedArea[];
    /** Some of the tags are in a subject, so taking them out means something. */
    isHeld: boolean;
  }
>) {
  return (
    <MenuButton
      label="Put in a subject"
      trigger={<MenuWords>Put in</MenuWords>}
      className={MENU}
      onAction={(key) => {
        if (key === NEW) onNewSubject();
        else onPut(key === NONE ? null : Number(key));
      }}
    >
      {subjects.map(({ id, name }) => (
        <MenuItem key={id} id={id}>
          {name}
        </MenuItem>
      ))}
      {subjects.length > 0 && <MenuSeparator />}
      {isHeld && <MenuItem id={NONE}>No subject</MenuItem>}
      <MenuItem id={NEW}>New subject</MenuItem>
    </MenuButton>
  );
}

/** Which name survives is the choice to make, so the menu is made of the names. */
function MergeInto({
  tags,
  onMerge,
}: Readonly<
  { tags: readonly BoardTag[] } & Pick<SelectionActions, "onMerge">
>) {
  const names = mergeNames(tags);
  if (names.length === 0)
    return (
      <span className="text-muted-foreground px-2 text-sm">
        Split the merged ones first
      </span>
    );
  return (
    <MenuButton
      label="Merge into one tag"
      trigger={
        <MenuWords>
          <Merge size={16} aria-hidden />
          Merge into
        </MenuWords>
      }
      className={MENU}
      onAction={(key) => onMerge(String(key))}
    >
      {names.map((name) => (
        <MenuItem key={name} id={name}>
          {name}
        </MenuItem>
      ))}
    </MenuButton>
  );
}

/** Other names stand behind a merged tag, so it is split before it can be renamed or deleted. */
function OneTag({
  tag: { name, aliases },
  actions: { onSplit, onRename, onDelete },
}: Readonly<{ tag: BoardTag; actions: SelectionActions }>) {
  if (aliases.length > 0) {
    return (
      <MenuButton
        label={`Split a name off ${name}`}
        trigger={
          <MenuWords>
            <Split size={16} aria-hidden />
            Split off
          </MenuWords>
        }
        className={MENU}
        onAction={(key) => onSplit(String(key), name)}
      >
        {aliases.map((alias) => (
          <MenuItem key={alias} id={alias}>
            {alias}
          </MenuItem>
        ))}
      </MenuButton>
    );
  }
  return (
    <>
      <Button variant="secondary" onPress={() => onRename(name)}>
        <Pencil size={16} aria-hidden />
        Rename
      </Button>
      <Button variant="danger-outline" onPress={() => onDelete(name)}>
        <Trash2 size={16} aria-hidden />
        Delete
      </Button>
    </>
  );
}

/** What can be done with the tags that are picked, at the window's lower edge for as long as any is. */
export function SelectedTags({
  tags,
  subjects,
  isHeld,
  actions,
}: Readonly<{
  tags: readonly BoardTag[];
  subjects: readonly NamedArea[];
  isHeld: boolean;
  actions: SelectionActions;
}>) {
  const [first] = tags;
  if (first === undefined) return null;
  const isOne = tags.length === 1;
  return (
    <div
      role="toolbar"
      aria-label="Picked tags"
      className="border-border-strong bg-surface sticky bottom-[calc(5.5rem+env(safe-area-inset-bottom))] z-20 mx-auto mt-8 flex w-fit max-w-full flex-wrap items-center gap-2 rounded-3xl border py-2 pr-2 pl-5 shadow-lg motion-safe:animate-[resource-in_0.2s_ease] lg:bottom-6"
    >
      <span className="text-foreground mr-2 max-w-60 truncate font-semibold">
        {isOne ? first.name : `${tags.length} tags`}
      </span>
      <kbd className="border-border text-muted-foreground hidden rounded border px-1.5 text-sm group-has-[[data-tag]:focus-visible]/board:inline">
        A
      </kbd>
      <PutIn
        subjects={subjects}
        isHeld={isHeld}
        onPut={actions.onPut}
        onNewSubject={actions.onNewSubject}
      />
      {isOne ? (
        <OneTag tag={first} actions={actions} />
      ) : (
        <MergeInto tags={tags} onMerge={actions.onMerge} />
      )}
      <IconButton label="Clear" onPress={actions.onClear}>
        <X aria-hidden />
      </IconButton>
    </div>
  );
}
