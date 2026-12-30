import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { httpPersonalAccessTokenGateway } from "../adapters/http-personal-access-token-gateway";
import type {
  CreateTokenBody,
  UpdateTokenBody,
} from "../domain/personal-access-token";
import { agentKeys } from "./query-keys";

const gateway = httpPersonalAccessTokenGateway;

export function useMyTokens() {
  return useQuery({
    queryKey: agentKeys.tokens(),
    queryFn: () => gateway.listMine(),
  });
}

export function useCreateToken() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateTokenBody) => gateway.create(body),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: agentKeys.tokens() });
    },
  });
}

export function useRevokeToken() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => gateway.revoke(id),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: agentKeys.tokens() });
    },
  });
}

export function useUpdateToken() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: UpdateTokenBody }) =>
      gateway.update(id, body),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: agentKeys.tokens() });
    },
  });
}
