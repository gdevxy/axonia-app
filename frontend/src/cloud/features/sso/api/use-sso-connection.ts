import { useIsFetching, useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";

const gateway = httpSsoGateway;

/**
 * No `placeholderData` on purpose: `keepPreviousData` is not stopped by
 * `enabled`, and this page's whole job is telling an administrator which
 * domains route, so it must never paint the previous connection's while the
 * next one loads.
 */
export function useSsoConnection(id: number) {
  return useQuery({
    queryKey: ssoKeys.connection(id),
    queryFn: () => gateway.getConnection(id),
  });
}

/**
 * Refetch one connection on demand, for the one step whose answer arrives from another browser.
 *
 * The sign-in test's verdict is written by the edge, on behalf of whoever opened the test link,
 * which is a private window or a colleague in the customer's directory. Nothing reaches the
 * administrator's tab when it lands: the shared client sets `refetchOnWindowFocus: false` and a
 * 30 second `staleTime`, so returning to the tab paints the same "Not tested yet" the page was
 * rendered with. This is the control that asks.
 *
 * `useIsFetching` rather than the mutation-style pending flag a caller might expect: the fetch this
 * starts belongs to `useSsoConnection`, mounted higher up the page, so its progress is only
 * readable from the client's own view of that key.
 */
export function useRefreshSsoConnection(id: number) {
  const client = useQueryClient();
  const isRefreshing = useIsFetching({ queryKey: ssoKeys.connection(id) }) > 0;
  const refresh = useCallback(() => {
    void client.invalidateQueries({ queryKey: ssoKeys.connection(id) });
  }, [client, id]);
  return { refresh, isRefreshing };
}
