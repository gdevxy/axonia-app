import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { httpSessionsGateway } from "@/cloud/features/sessions/adapters/http-sessions-gateway";
import { signedInSessionKeys } from "@/cloud/features/sessions/api/query-keys";
import type { SignedInSession } from "@/cloud/features/sessions/domain/signed-in-session";
import { ApiError } from "@/lib/api-client";

const gateway = httpSessionsGateway;

/**
 * A 404 is the answer the member asked for, not a failure.
 *
 * The backend 404s a session id it does not hold, which for a row this page listed means the
 * session is already gone: a second tab ended it first, or it lapsed on its own. Reporting that
 * as an error would show "Could not end the session. Try again." over a retry that can only ever
 * 404 again, so it resolves like a success and the row leaves the list.
 */
async function endOne(id: string): Promise<void> {
  try {
    await gateway.endSignedInSession(id);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return;
    throw error;
  }
}

export function useSignedInSessions() {
  return useQuery({
    queryKey: signedInSessionKeys.list(),
    queryFn: () => gateway.signedInSessions(),
  });
}

/**
 * Ends one session and drops its row on the spot rather than only asking for a refetch.
 *
 * The row is gone at the identity provider the moment the call returns, and a list still showing
 * it invites a second attempt against a budget of sixty revokes a minute. The invalidation still
 * runs behind the removal, so the list settles on what the provider actually holds rather than on
 * what this browser assumed.
 */
export function useEndSignedInSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: endOne,
    onSuccess: (_result, id) => {
      queryClient.setQueryData<SignedInSession[]>(
        signedInSessionKeys.list(),
        (rows) => rows?.filter((row) => row.id !== id),
      );
    },
    onSettled: () => {
      void queryClient.invalidateQueries({
        queryKey: signedInSessionKeys.list(),
      });
    },
  });
}

/**
 * Ends every session, the caller's own included: Keycloak's sign-out-everywhere takes no option
 * to spare the session asking for it, and a member reaching for this after losing a laptop expects
 * nothing to survive it.
 *
 * Deliberately touches no cache. Success here is followed by this browser's own sign-out, so there
 * is no list left to correct.
 */
export function useEndAllSignedInSessions() {
  return useMutation({ mutationFn: () => gateway.endAllSignedInSessions() });
}
