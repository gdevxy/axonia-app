import { z } from "zod";

import { publicHubSummarySchema } from "./hub";

export const inviteSchema = z.object({
  id: z.number(),
  code: z.string(),
  createdBy: z.string(),
  creatorName: z.string().nullable(),
  expiresAt: z.string().nullable(),
  maxUses: z.number().nullable(),
  useCount: z.number(),
  createdAt: z.string(),
});
export type Invite = z.infer<typeof inviteSchema>;

const organizationKindSchema = z.enum(["HUB", "ENTERPRISE"]);

// Who did the inviting, and into what: a community with its public card, or a company, which has
// none, with the community its link names.
export const invitePreviewSchema = publicHubSummarySchema.extend({
  memberCount: z.number().nullable(),
  inviterName: z.string().nullable(),
  kind: organizationKindSchema.default("HUB"),
  communityName: z.string().nullable().default(null),
});
export type InvitePreview = z.infer<typeof invitePreviewSchema>;

/** Where an accepted invite led. `communitySlug` is the community of a company it joined too. */
export const joinedByInviteSchema = z.object({
  id: z.string(),
  kind: organizationKindSchema.default("HUB"),
  communitySlug: z.string().nullable().default(null),
});
export type JoinedByInvite = z.infer<typeof joinedByInviteSchema>;

/** A link's code, and the community of the company it names. */
export type InviteAddress = Readonly<{
  code: string;
  community: string | undefined;
}>;

export type CreateInviteInput = {
  /** null: the link never expires. */
  expiresInDays: number | null;
  /** null: no use limit. */
  maxUses: number | null;
};

/** The backend returns only the code; the shareable URL is this app's own address space. */
export function inviteUrl(code: string, community?: string): string {
  return `${window.location.origin}${invitePath({ code, community })}`;
}

export function invitePath({ code, community }: InviteAddress): string {
  const path = `/invite/${code}`;
  return community === undefined
    ? path
    : `${path}?community=${encodeURIComponent(community)}`;
}
