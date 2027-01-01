import { useMutation, useQueryClient } from "@tanstack/react-query";

import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { handOffCeremony } from "@/features/community/api/ceremony-handoff";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import type { CreateHubInput } from "../domain/hub";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

/** Landing inside the empty hub is the re-scope redirect, not a route change. */
export function useCreateHub() {
  const auth = useAuth();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateHubInput) => gateway.create(input),
    onSuccess: (hub) => {
      handOffCeremony("birth", hub.id);
      enterOrganization(auth, hub.id);
      return queryClient.invalidateQueries({ queryKey: hubKeys.all });
    },
  });
}
