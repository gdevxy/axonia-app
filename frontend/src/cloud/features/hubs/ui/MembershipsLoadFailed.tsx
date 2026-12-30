import { LoadFailed } from "@/components/patterns/LoadFailed";
import type { RetryableRead } from "@/lib/failed-to-load";

/** Stands in for the lobby, or the page a link named, while an account with no organization in
 *  its session cannot tell which organizations it belongs to. */
export function MembershipsLoadFailed({
  query,
}: Readonly<{ query: RetryableRead }>) {
  return (
    <LoadFailed
      message="Could not load this account’s organizations."
      query={query}
    />
  );
}
