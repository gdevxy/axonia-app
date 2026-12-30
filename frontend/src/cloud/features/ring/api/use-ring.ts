import {
  type QueryClient,
  type QueryKey,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";

import { currentUserId } from "@/auth/current-user";
import { notifyError } from "@/components/ui/notice-queue";

import { httpRingGateway } from "../adapters/http-ring-gateway";
import type { Ring } from "../domain/ring";
import { ringKeys } from "./query-keys";

const WEARING = ["ring", "wear"] as const;

export function useOwnRing() {
  return useQuery({
    queryKey: ringKeys.own(),
    queryFn: () => httpRingGateway.ownRing(),
  });
}

/** Where the caller's own ring is held: the page that changes it, and every avatar of theirs. */
function ownKeys(): ReadonlyArray<QueryKey> {
  const subject = currentUserId();
  return subject === undefined
    ? [ringKeys.own()]
    : [ringKeys.own(), ringKeys.worn(subject)];
}

/** True for the mutation that settles last, so an earlier one never undoes a later choice. */
function isLastChoice(queryClient: QueryClient): boolean {
  return queryClient.isMutating({ mutationKey: WEARING }) === 1;
}

/**
 * Puts a ring on, or takes it off with `null`. The avatars change on the click; the shared scope
 * sends quick choices one after another, so the last one clicked is the one the server keeps.
 */
export function useWearRing() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationKey: WEARING,
    scope: { id: "ring" },
    mutationFn: (ring: Ring | null) => httpRingGateway.wearRing(ring),
    onMutate: async (ring) => {
      const keys = ownKeys();
      await Promise.all(
        keys.map((queryKey) =>
          queryClient.cancelQueries({ queryKey, exact: true }),
        ),
      );
      const previous = keys.map(
        (key) => [key, queryClient.getQueryData<Ring | null>(key)] as const,
      );
      for (const key of keys) queryClient.setQueryData(key, ring);
      return { previous };
    },
    onError: (_error, _ring, context) => {
      notifyError("Could not save the ring. Try again.");
      if (!isLastChoice(queryClient)) return;
      for (const [key, ring] of context?.previous ?? []) {
        queryClient.setQueryData(key, ring);
      }
    },
    onSettled: () => {
      if (!isLastChoice(queryClient)) return;
      for (const queryKey of ownKeys()) {
        void queryClient.invalidateQueries({ queryKey, exact: true });
      }
    },
  });
}
