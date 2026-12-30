import { useMutation } from "@tanstack/react-query";

import { exitOrganization } from "@/auth/exit-organization";
import { useAuth } from "@/auth/session";

import { httpMembersGateway } from "../adapters/http-members-gateway";

const gateway = httpMembersGateway;

/** Nothing is read again: the organization answers this account no more, and the exit reloads. */
export function useLeaveCompany() {
  const auth = useAuth();
  return useMutation({
    mutationFn: () => gateway.leave(),
    onSuccess: () => exitOrganization(auth),
  });
}
