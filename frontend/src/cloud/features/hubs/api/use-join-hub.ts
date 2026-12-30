import { useMutation, useQueryClient } from "@tanstack/react-query";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

export function useJoinHub() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => gateway.join(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: hubKeys.all }),
  });
}
