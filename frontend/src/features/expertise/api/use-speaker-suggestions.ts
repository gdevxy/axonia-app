import { useQuery } from "@tanstack/react-query";

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { expertiseKeys } from "@/features/expertise/api/query-keys";

const gateway = httpExpertiseGateway;

/** Only an organizer may ask, so nobody else is sent to be refused. */
export function useSpeakerSuggestions(
  slug: string,
  tags: string[],
  enabled: boolean,
) {
  return useQuery({
    queryKey: expertiseKeys.suggestions(slug, tags),
    queryFn: () => gateway.suggestions(slug, tags),
    enabled,
  });
}
