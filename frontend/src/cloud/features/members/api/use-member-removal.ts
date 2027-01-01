import {
  type QueryClient,
  type QueryKey,
  useMutation,
  useQueryClient,
} from "@tanstack/react-query";

import { companyKeys } from "@/cloud/features/companies/api/query-keys";
import { hubKeys } from "@/cloud/features/hubs/api/query-keys";
import { adminKeys } from "@/features/admin/api/query-keys";
import { communityKeys } from "@/features/community/api/query-keys";
import { identityKeys } from "@/features/identity/api/query-keys";
import { mentoringKeys } from "@/features/mentoring/api/query-keys";

import { httpMembersGateway } from "../adapters/http-members-gateway";
import type { RemovalInput } from "../domain/membership-standing";
import { membersKeys } from "./query-keys";

const gateway = httpMembersGateway;

// Who belongs decides the user list, every roster, the names beside them, the invite links a
// removal resets, and the mentoring it ends.
const FOLLOWS_MEMBERSHIP: ReadonlyArray<QueryKey> = [
  adminKeys.all,
  identityKeys.anyUsers,
  communityKeys.all,
  hubKeys.all,
  companyKeys.all,
  mentoringKeys.all,
];

/** Waits for the person's own standing only, so a dialog closes on the state it led to. */
function membershipChanged(queryClient: QueryClient, userId: string) {
  for (const queryKey of FOLLOWS_MEMBERSHIP) {
    void queryClient.invalidateQueries({ queryKey });
  }
  return queryClient.invalidateQueries({
    queryKey: membersKeys.standing(userId),
  });
}

export function useRemoveMember() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (removal: RemovalInput) => gateway.remove(removal),
    onSuccess: (_answer, { userId }) => membershipChanged(queryClient, userId),
  });
}

export function useLetBackIn() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (userId: string) => gateway.letBackIn(userId),
    onSuccess: (_answer, userId) => membershipChanged(queryClient, userId),
  });
}
