export const companyKeys = {
  all: ["companies"] as const,
  current: () => [...companyKeys.all, "current"] as const,
  inviteLink: () => [...companyKeys.all, "invite-link"] as const,
  notice: () => [...companyKeys.all, "notice"] as const,
  conversions: () => [...companyKeys.all, "conversion"] as const,
  conversion: (communityId: string) =>
    [...companyKeys.conversions(), communityId] as const,
};
