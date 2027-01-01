import { useMutation, useQueryClient } from "@tanstack/react-query";

import { enterOrganization } from "@/auth/enter-organization";
import { exitOrganization } from "@/auth/exit-organization";
import { useAuth } from "@/auth/session";

import { httpCompaniesGateway } from "../adapters/http-companies-gateway";
import type { OpenCompanyInput } from "../domain/company";
import { companyKeys } from "./query-keys";

const gateway = httpCompaniesGateway;

/** Nothing is read again: entering the company reloads the app. */
export function useOpenCompany() {
  const auth = useAuth();
  return useMutation({
    mutationFn: (input: OpenCompanyInput) => gateway.open(input),
    onSuccess: ({ id }) => enterOrganization(auth, id),
  });
}

export function useSwitchInviteLinks() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (enabled: boolean) => gateway.switchInviteLinks(enabled),
    onSettled: () =>
      queryClient.invalidateQueries({ queryKey: companyKeys.all }),
  });
}

/** Nothing is read again: the company answers no more, and the exit reloads. */
export function useDeleteCompany(id: string) {
  const auth = useAuth();
  return useMutation({
    mutationFn: (name: string) => gateway.remove(id, name),
    onSuccess: () => exitOrganization(auth),
  });
}
