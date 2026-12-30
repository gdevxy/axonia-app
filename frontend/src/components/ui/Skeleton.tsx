import { cn } from "@/lib/cn";

interface SkeletonProps {
  className?: string;
}

export function Skeleton({ className }: Readonly<SkeletonProps>) {
  return (
    <div
      aria-hidden="true"
      className={cn(
        "bg-surface-sunken rounded-lg motion-safe:animate-pulse",
        className,
      )}
    />
  );
}
