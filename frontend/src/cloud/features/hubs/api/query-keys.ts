export const hubKeys = {
  all: ["hubs"] as const,
  directory: (query: string) => [...hubKeys.all, "directory", query] as const,
  preview: (address: string) => [...hubKeys.all, "preview", address] as const,
  invites: (id: string) => [...hubKeys.all, "invites", id] as const,
  invitePreview: (code: string) =>
    [...hubKeys.all, "invite-preview", code] as const,
};
