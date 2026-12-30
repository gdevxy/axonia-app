export const strandsKeys = {
  all: ["strands"] as const,
  community: (slug: string) => [...strandsKeys.all, "community", slug] as const,
  rhythm: () => [...strandsKeys.all, "rhythm"] as const,
};
