import {
  type QueryClient,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { useEffect, useRef } from "react";

import { ApiError } from "@/lib/api-client";

import { httpCompaniesGateway } from "../adapters/http-companies-gateway";
import type { InviteLink } from "../domain/invite-link";
import { companyKeys } from "./query-keys";

const gateway = httpCompaniesGateway;

/** Read anew by every surface: it may have been reset or switched off since the last one closed. */
export function useInviteLink() {
  return useQuery({
    queryKey: companyKeys.inviteLink(),
    queryFn: () => gateway.inviteLink(),
    staleTime: 0,
    gcTime: 0,
    retry: (failures, error) => failures < 1 && !(error instanceof ApiError),
  });
}

/** Shows a link just made. A read still under way knows nothing of it, so it is dropped; with no
 *  surface left to show the link, none is kept. */
async function show(queryClient: QueryClient, link: InviteLink) {
  const queryKey = companyKeys.inviteLink();
  await queryClient.cancelQueries({ queryKey });
  queryClient.setQueryData<InviteLink | null>(queryKey, (held) =>
    held === undefined ? undefined : link,
  );
}

export function useMakeInviteLink() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => gateway.makeInviteLink(),
    onSuccess: (link) => show(queryClient, link),
  });
}

/** The old link leaves the screen before the new one is asked for. */
export function useResetInviteLink() {
  const queryClient = useQueryClient();
  const queryKey = companyKeys.inviteLink();
  return useMutation({
    mutationFn: () => gateway.resetInviteLink(),
    onMutate: async () => {
      await queryClient.cancelQueries({ queryKey });
      queryClient.setQueryData<InviteLink | null>(queryKey, null);
    },
    onSuccess: (link) => show(queryClient, link),
    onError: () => queryClient.invalidateQueries({ queryKey }),
  });
}

/** The company's link for a surface that shows it at once: read, and made once when there is none. */
export function useReadyInviteLink(): {
  link: InviteLink | undefined;
  error: Error | null;
} {
  const held = useInviteLink();
  const { mutate, error } = useMakeInviteLink();
  const requested = useRef(false);
  const missing = held.data === null;

  useEffect(() => {
    if (!missing || requested.current) return;
    requested.current = true;
    mutate();
  }, [missing, mutate]);

  return {
    link: held.isError ? undefined : (held.data ?? undefined),
    error: held.error ?? error,
  };
}
