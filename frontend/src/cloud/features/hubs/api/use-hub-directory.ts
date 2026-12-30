import { useQuery } from "@tanstack/react-query";

import { FOLLOWS_COMMUNITY_UPDATES } from "@/features/community/api/query-keys";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

export function useHubDirectory(query: string) {
  return useQuery({
    queryKey: hubKeys.directory(query),
    queryFn: () => gateway.directory(query),
    meta: FOLLOWS_COMMUNITY_UPDATES,
  });
}
