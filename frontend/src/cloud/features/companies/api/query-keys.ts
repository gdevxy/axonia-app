export const companyKeys = {
  all: ["companies"] as const,
  current: () => [...companyKeys.all, "current"] as const,
  inviteLink: () => [...companyKeys.all, "invite-link"] as const,
};
