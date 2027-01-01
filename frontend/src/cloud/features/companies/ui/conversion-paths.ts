import { ORGANIZATION_SETTINGS } from "@/components/patterns/settings-nav";

export const convertPath = (communityId: string) =>
  `/communities/${communityId}/company-space`;

/** Where the way to that page stands. */
export const convertEntryPath = (communityId: string) =>
  `/communities/${communityId}/${ORGANIZATION_SETTINGS}/general`;
