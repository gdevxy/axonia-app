import type { CSSProperties } from "react";

import { cn } from "@/lib/cn";
import { kindHue } from "@/lib/kind-hue";

interface KindBadgeProps {
  kindId: number;
  label: string;
  accentColor?: string | null;
  className?: string;
}

export function KindBadge({
  kindId,
  label,
  accentColor,
  className,
}: Readonly<KindBadgeProps>) {
  return (
    <span
      title={label}
      style={{ "--k": accentColor ?? kindHue(String(kindId)) } as CSSProperties}
      className={cn(
        "inline-block max-w-full truncate rounded-full px-2.5 py-0.5 align-bottom text-xs font-semibold",
        "bg-[color-mix(in_srgb,var(--k)_15%,var(--surface))] text-[color-mix(in_srgb,var(--k)_55%,var(--foreground))]",
        className,
      )}
    >
      {label}
    </span>
  );
}
