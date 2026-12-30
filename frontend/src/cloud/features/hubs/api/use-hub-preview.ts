import { useQuery } from "@tanstack/react-query";

import { FOLLOWS_COMMUNITY_UPDATES } from "@/features/community/api/query-keys";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import { hubKeys } from "./query-keys";

const gateway = httpHubsGateway;

export function useHubPreview(address: string) {
  return useQuery({
    queryKey: hubKeys.preview(address),
    queryFn: () => gateway.preview(address),
    meta: FOLLOWS_COMMUNITY_UPDATES,
  });
}
