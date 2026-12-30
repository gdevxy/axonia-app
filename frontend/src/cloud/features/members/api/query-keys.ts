export const membersKeys = {
  all: ["members"] as const,
  standing: (userId: string) =>
    [...membersKeys.all, "standing", userId] as const,
};
