import { Loader2 } from "lucide-react";
import type { ReactNode } from "react";
import {
  Button as AriaButton,
  type ButtonProps as AriaButtonProps,
} from "react-aria-components";

import { cn } from "@/lib/cn";

type IconButtonTone = "default" | "danger";

const tones: Record<IconButtonTone, string> = {
  default: "hover:bg-surface-sunken hover:text-foreground",
  danger:
    "hover:text-danger-ink hover:bg-[color-mix(in_srgb,var(--danger)_12%,var(--surface))]",
};

/**
 * The shared styling of a round icon control (edit, delete, close, ...). Exposed so a control that
 * needs its own react-aria markup - e.g. a hover-swapped icon - stays pixel-identical to IconButton
 * without duplicating the class list.
 */
export function iconButtonClass(tone: IconButtonTone = "default"): string {
  return cn(
    "text-muted-foreground relative inline-flex size-9 flex-none cursor-pointer items-center justify-center rounded-full transition-colors duration-150 outline-none",
    "focus-visible:ring-focus-ring focus-visible:ring-offset-background focus-visible:ring-2 focus-visible:ring-offset-2",
    "disabled:pointer-events-none disabled:opacity-50",
    // The finger gets 44 pixels, the layout keeps 36.
    "after:absolute after:-inset-1 after:content-['']",
    "[&_svg]:size-4",
    tones[tone],
  );
}

export function IconButtonPending({
  isPending,
  children,
}: Readonly<{ isPending: boolean; children: ReactNode }>) {
  return isPending ? (
    <Loader2
      data-button-spinner
      aria-hidden
      className="motion-safe:animate-spin"
    />
  ) : (
    children
  );
}

export interface IconButtonProps extends Omit<
  AriaButtonProps,
  "className" | "children"
> {
  tone?: IconButtonTone;
  label: string;
  children: ReactNode;
}

export function IconButton({
  tone = "default",
  label,
  children,
  ...props
}: Readonly<IconButtonProps>) {
  return (
    <AriaButton {...props} aria-label={label} className={iconButtonClass(tone)}>
      {({ isPending }) => (
        <IconButtonPending isPending={isPending}>{children}</IconButtonPending>
      )}
    </AriaButton>
  );
}
