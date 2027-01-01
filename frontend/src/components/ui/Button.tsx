import { Loader2 } from "lucide-react";
import type { ReactNode, Ref } from "react";
import {
  Button as AriaButton,
  type ButtonProps as AriaButtonProps,
} from "react-aria-components";

import { cn } from "@/lib/cn";

type Variant =
  "primary" | "secondary" | "outline" | "ghost" | "danger" | "danger-outline";
type Size = "sm" | "md" | "lg";

export interface ButtonProps extends Omit<AriaButtonProps, "className"> {
  ref?: Ref<HTMLButtonElement>;
  variant?: Variant;
  size?: Size;
  className?: string;
}

const base =
  "inline-flex cursor-pointer items-center justify-center gap-1.5 whitespace-nowrap rounded-full font-semibold outline-none transition-[color,background-color,box-shadow,transform] duration-150 focus-visible:ring-2 focus-visible:ring-focus-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:opacity-50 disabled:pointer-events-none data-[pending]:cursor-default active:scale-[.98]";

const variants: Record<Variant, string> = {
  primary: "bg-primary text-primary-foreground hover:bg-primary-strong",
  secondary:
    "bg-surface-sunken text-foreground border border-border hover:border-border-strong",
  outline:
    "bg-transparent text-foreground border border-border-strong hover:border-foreground",
  ghost: "bg-transparent text-primary-ink hover:bg-surface-sunken",
  danger: "bg-danger text-danger-foreground hover:opacity-90",
  "danger-outline":
    "bg-transparent text-danger-ink border border-border-strong hover:border-danger-ink",
};

const sizes: Record<Size, string> = {
  sm: "relative min-h-9 px-3.5 py-1 text-xs after:absolute after:inset-x-0 after:-inset-y-1 after:content-['']",
  md: "min-h-11 px-5 py-2 text-sm",
  lg: "min-h-13 px-7 py-2.5 text-base",
};

/**
 * The shared styling of a Button, exposed so a control that must render as something other
 * than a react-aria `<button>` - e.g. an anchor navigating to an external URL - stays
 * pixel-identical to Button without duplicating the class list.
 */
export function buttonClass(
  variant: Variant = "primary",
  size: Size = "md",
  className?: string,
): string {
  return cn(base, variants[variant], sizes[size], className);
}

function Pending({
  size,
  children,
}: Readonly<{ size: Size; children: ReactNode }>) {
  return (
    <span className="relative inline-flex items-center justify-center">
      <span className="inline-flex items-center gap-1.5 opacity-0">
        {children}
      </span>
      <Loader2
        data-button-spinner
        size={size === "sm" ? 14 : 16}
        aria-hidden
        className="absolute motion-safe:animate-spin"
      />
    </span>
  );
}

export function Button({
  variant = "primary",
  size = "md",
  className,
  children,
  ...props
}: Readonly<ButtonProps>) {
  return (
    <AriaButton {...props} className={buttonClass(variant, size, className)}>
      {(values) => {
        const content =
          typeof children === "function" ? children(values) : children;
        return values.isPending ? (
          <Pending size={size}>{content}</Pending>
        ) : (
          content
        );
      }}
    </AriaButton>
  );
}
