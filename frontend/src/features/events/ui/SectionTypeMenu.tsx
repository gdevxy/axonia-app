import {
  Button as AriaButton,
  Menu as AriaMenu,
  MenuTrigger,
  Popover,
} from "react-aria-components";

import { buttonClass } from "@/components/ui/Button";
import { MenuItem, menuPopoverClass } from "@/components/ui/Menu";
import type { SectionType } from "@/features/events/domain/section-type";
import { SectionTypeIcon } from "@/features/events/ui/section-type-visual";

/** A button that asks which kind of section is meant before it acts. */
export function SectionTypeMenu({
  label,
  variant,
  sectionTypes,
  isDisabled,
  onPick,
}: Readonly<{
  label: string;
  variant: "primary" | "secondary" | "ghost";
  sectionTypes: SectionType[];
  isDisabled: boolean;
  onPick: (sectionType: SectionType) => void;
}>) {
  return (
    <MenuTrigger>
      <AriaButton className={buttonClass(variant)} isDisabled={isDisabled}>
        {label}
      </AriaButton>
      <Popover className={menuPopoverClass}>
        <AriaMenu
          aria-label="Section type"
          onAction={(key) => {
            const picked = sectionTypes.find(({ id }) => id === Number(key));
            if (picked) onPick(picked);
          }}
          className="relative max-h-[inherit] overflow-y-auto outline-none"
        >
          {sectionTypes.map((type) => (
            <MenuItem key={type.id} id={type.id}>
              <SectionTypeIcon
                typeId={type.id}
                label={type.label}
                icon={type.icon}
                accentColor={type.accentColor}
                size={16}
              />
              {type.label}
            </MenuItem>
          ))}
        </AriaMenu>
      </Popover>
    </MenuTrigger>
  );
}
