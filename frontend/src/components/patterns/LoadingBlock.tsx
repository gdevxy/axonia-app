import { Skeleton } from "@/components/ui/Skeleton";

/** The place content is on its way to, announced once to assistive tech. */
export function LoadingBlock({ className }: Readonly<{ className?: string }>) {
  return (
    <div role="status" aria-label="Loading">
      <Skeleton {...(className !== undefined && { className })} />
    </div>
  );
}
