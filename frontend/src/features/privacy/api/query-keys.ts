export const privacyKeys = {
  all: ["privacy"] as const,
  dataRights: () => [...privacyKeys.all, "data-rights"] as const,
  erasurePreflight: () => [...privacyKeys.all, "erasure-preflight"] as const,
};
