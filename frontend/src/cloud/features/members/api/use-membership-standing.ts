import { useQuery } from "@tanstack/react-query";

import { ApiError } from "@/lib/api-client";

import { httpMembersGateway } from "../adapters/http-members-gateway";
import { membersKeys } from "./query-keys";

const gateway = httpMembersGateway;

/** Never served from cache alone: a second Owner may have acted since it was last read. */
export function useMembershipStanding(userId: string) {
  return useQuery({
    queryKey: membersKeys.standing(userId),
    queryFn: () => gateway.standing(userId),
    staleTime: 0,
    retry: (failures, error) => failures < 1 && !(error instanceof ApiError),
  });
}
