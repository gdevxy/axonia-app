import type { QueryObserverResult } from "@tanstack/react-query";
import { useState } from "react";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { NotFoundScreen } from "@/components/patterns/NotFoundPage";
import { ApiError } from "@/lib/api-client";

type FailedRead = Pick<
  QueryObserverResult<unknown>,
  "error" | "isFetching" | "refetch"
>;

function isMissing(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404;
}

/** In place of a community that has no answer: gone for good on a 404, worth asking again on
 *  anything else. A new attempt clears the error, so the last one seen decides until it ends. */
export function CommunityUnavailable({
  query,
}: Readonly<{ query: FailedRead }>) {
  const { error } = query;
  const [seen, setSeen] = useState(error);
  if (error !== null && error !== seen) setSeen(error);

  if (isMissing(error ?? seen)) {
    return (
      <NotFoundScreen
        title="Community not found"
        description="No community in this organization has this address."
        homeTo="/communities"
        homeLabel="Communities"
      />
    );
  }
  return (
    <LoadFailed
      message="Could not load this community."
      query={query}
      onward={{ to: "/communities", label: "Communities" }}
    />
  );
}
