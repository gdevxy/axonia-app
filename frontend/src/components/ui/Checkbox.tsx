import { Check } from "lucide-react";
import {
  CheckboxButton,
  CheckboxField,
  type CheckboxFieldProps,
} from "react-aria-components";

type CheckboxProps = Omit<CheckboxFieldProps, "className" | "children"> & {
  label: string;
};

export function Checkbox({ label, ...props }: Readonly<CheckboxProps>) {
  return (
    <CheckboxField {...props}>
      <CheckboxButton className="group text-foreground relative flex cursor-pointer items-center gap-2.5 text-sm after:absolute after:inset-x-0 after:-inset-y-3 data-[disabled]:cursor-default data-[disabled]:opacity-55">
        <span
          aria-hidden="true"
          className="border-control-edge bg-surface-sunken group-data-[selected]:border-primary group-data-[selected]:bg-primary group-data-[focus-visible]:ring-focus-ring group-data-[focus-visible]:ring-offset-background flex size-5 shrink-0 items-center justify-center rounded-sm border transition-colors group-data-[focus-visible]:ring-2 group-data-[focus-visible]:ring-offset-2"
        >
          <Check
            strokeWidth={3}
            className="text-primary-foreground size-3 opacity-0 group-data-[selected]:opacity-100"
          />
        </span>
        {label}
      </CheckboxButton>
    </CheckboxField>
  );
}
