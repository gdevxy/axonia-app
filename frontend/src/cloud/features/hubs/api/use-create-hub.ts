import { useMutation, useQueryClient } from "@tanstack/react-query";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import type { CreateHubInput } from "../domain/hub";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

export function useCreateHub() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateHubInput) => gateway.create(input),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: hubKeys.all }),
  });
}
