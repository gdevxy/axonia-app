import { useQuery } from "@tanstack/react-query";

import { httpStrandsGateway } from "@/features/strands/adapters/http-strands-gateway";
import { strandsKeys } from "@/features/strands/api/query-keys";

const gateway = httpStrandsGateway;

export function useStrands(slug: string) {
  return useQuery({
    queryKey: strandsKeys.community(slug),
    queryFn: () => gateway.strands(slug),
    enabled: slug !== "",
  });
}

export function useOrganizationRhythm() {
  return useQuery({
    queryKey: strandsKeys.rhythm(),
    queryFn: () => gateway.rhythm(),
  });
}
