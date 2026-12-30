import { Search } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import {
  Autocomplete,
  Button as AriaButton,
  Dialog,
  Modal,
  ModalOverlay,
} from "react-aria-components";
import { useNavigate } from "react-router-dom";

import { SearchField } from "@/components/ui/SearchField";
import { SHORTEST_TEXT } from "@/features/find/domain/find";
import { FindResults } from "@/features/find/ui/FindResults";
import { useDebouncedValue } from "@/lib/use-debounced-value";

const DEBOUNCE_MS = 200;

function asksToFind(event: KeyboardEvent): boolean {
  return (event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k";
}

function useFindShortcut(open: () => void): void {
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.defaultPrevented || !asksToFind(event)) return;
      if (document.querySelector("[role=dialog], [role=alertdialog]")) return;
      event.preventDefault();
      open();
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [open]);
}

function FindPanel({
  slug,
  onOpen,
}: Readonly<{ slug: string; onOpen: (to: string) => void }>) {
  const [typed, setTyped] = useState("");
  const inputRef = useRef<HTMLInputElement>(null);
  const settled = useDebouncedValue(typed.trim(), DEBOUNCE_MS);
  useEffect(() => inputRef.current?.focus(), []);
  return (
    <Autocomplete inputValue={typed} onInputChange={setTyped}>
      <SearchField
        label="Find in this community"
        value={typed}
        onChange={setTyped}
        placeholder="Subject, talk, resource or person"
        inputRef={inputRef}
      />
      {settled.length >= SHORTEST_TEXT && typed.trim() !== "" ? (
        <FindResults slug={slug} text={settled} onOpen={onOpen} />
      ) : (
        <p className="text-muted-foreground px-3 text-base">
          Searches subjects, talks, the library and people.
        </p>
      )}
    </Autocomplete>
  );
}

/** The search over everything a community holds, from the bar of every page or with a key. */
export function FindAction({ slug }: Readonly<{ slug: string }>) {
  const [isOpen, setIsOpen] = useState(false);
  const navigate = useNavigate();
  useFindShortcut(() => setIsOpen(true));

  function open(to: string) {
    setIsOpen(false);
    void navigate(to);
  }

  return (
    <>
      <AriaButton
        aria-label="Find"
        aria-keyshortcuts="Meta+K Control+K"
        onPress={() => setIsOpen(true)}
        className="text-muted-foreground hover:text-foreground xl:border-border-strong hover:bg-surface-sunken focus-visible:ring-focus-ring inline-flex size-11 cursor-pointer items-center justify-center gap-2 rounded-full text-sm font-medium transition-colors outline-none focus-visible:ring-2 xl:w-auto xl:border xl:px-4.5"
      >
        <Search aria-hidden size={18} />
        <span className="hidden xl:inline">Find</span>
      </AriaButton>
      <ModalOverlay
        isOpen={isOpen}
        onOpenChange={setIsOpen}
        isDismissable
        className="fixed inset-0 z-50 flex items-end justify-center bg-black/55 data-[entering]:opacity-0 data-[exiting]:opacity-0 motion-safe:transition-opacity sm:items-start sm:p-6 sm:pt-[12dvh]"
      >
        <Modal className="w-full data-[entering]:translate-y-8 data-[exiting]:translate-y-8 motion-safe:transition-transform sm:max-w-2xl sm:data-[entering]:-translate-y-3 sm:data-[exiting]:-translate-y-3">
          <Dialog
            aria-label="Find"
            className="bg-surface flex h-[85dvh] flex-col gap-4 overflow-hidden rounded-t-[1.75rem] p-4 pb-[max(1rem,env(safe-area-inset-bottom))] shadow-lg outline-none sm:h-auto sm:max-h-[70dvh] sm:rounded-[1.75rem] sm:p-5"
          >
            <FindPanel slug={slug} onOpen={open} />
          </Dialog>
        </Modal>
      </ModalOverlay>
    </>
  );
}
