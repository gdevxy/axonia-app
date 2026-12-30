import { useMutation, useQueryClient } from "@tanstack/react-query";

import { adminKeys } from "@/features/admin/api/query-keys";
import { communityKeys } from "@/features/community/api/query-keys";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

export function useDeleteHub(slug: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => gateway.remove(slug),
    onSuccess: () => {
      // The hub vanished from the switcher, the directory, and every community read. Fire-and-forget: the caller's
      // signinRedirect follows right after onSuccess, and any of these refetches would run against the now-dead
      // org with a stale token - awaiting them would only delay the redirect for nothing.
      void queryClient.invalidateQueries({ queryKey: hubKeys.all });
      void queryClient.invalidateQueries({ queryKey: communityKeys.all });
      void queryClient.invalidateQueries({
        queryKey: adminKeys.myOrganizations(),
      });
      void queryClient.invalidateQueries({
        queryKey: adminKeys.currentOrganization(),
      });
    },
  });
}
