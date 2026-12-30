import { useQuery } from "@tanstack/react-query";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";

const gateway = httpSsoGateway;

export function useSsoConnections() {
  return useQuery({
    queryKey: ssoKeys.connections(),
    queryFn: () => gateway.listConnections(),
  });
}

export function useSpMetadata() {
  return useQuery({
    queryKey: ssoKeys.spMetadata(),
    queryFn: () => gateway.getSpMetadata(),
  });
}
