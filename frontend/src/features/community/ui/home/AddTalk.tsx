import { useState } from "react";
import {
  Button as AriaButton,
  Menu as AriaMenu,
  MenuTrigger,
  Popover,
} from "react-aria-components";

import { buttonClass } from "@/components/ui/Button";
import { MenuItem, menuPopoverClass } from "@/components/ui/Menu";
import { type Section, sectionLabel } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import { SectionTypeIcon } from "@/features/events/ui/section-type-visual";
import { SlotDialog } from "@/features/events/ui/SlotDialog";

/** Adds a talk to the session on show; a session in several parts asks which one first. */
export function AddTalk({
  slug,
  session,
  canQueueTopics,
}: Readonly<{ slug: string; session: Session; canQueueTopics: boolean }>) {
  const [sectionId, setSectionId] = useState<number | null>(null);
  const [first, ...others] = session.sections;
  if (first === undefined) return null;
  const chosen: Section =
    session.sections.find(({ id }) => id === sectionId) ?? first;
  const trigger = (
    <AriaButton
      className={buttonClass("secondary")}
      {...(others.length === 0
        ? { onPress: () => setSectionId(first.id) }
        : {})}
    >
      Add a talk
    </AriaButton>
  );
  return (
    <>
      {others.length === 0 ? (
        trigger
      ) : (
        <MenuTrigger>
          {trigger}
          <Popover className={menuPopoverClass}>
            <AriaMenu
              aria-label="Part of the session"
              onAction={(key) => setSectionId(Number(key))}
              className="outline-none"
            >
              {session.sections.map((section) => (
                <MenuItem key={section.id} id={section.id}>
                  <SectionTypeIcon
                    typeId={section.sectionTypeId ?? section.id}
                    label={sectionLabel(section)}
                    icon={section.sectionTypeIcon}
                    accentColor={section.sectionTypeAccentColor}
                    size={16}
                  />
                  {sectionLabel(section)}
                </MenuItem>
              ))}
            </AriaMenu>
          </Popover>
        </MenuTrigger>
      )}
      <SlotDialog
        mode="add"
        slug={slug}
        session={session}
        section={chosen}
        canQueueTopics={canQueueTopics}
        isOpen={sectionId !== null}
        onOpenChange={(open) => {
          if (!open) setSectionId(null);
        }}
      />
    </>
  );
}
