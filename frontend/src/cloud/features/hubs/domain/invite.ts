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

// An invite preview is the public community card plus who did the inviting.
export const invitePreviewSchema = publicHubSummarySchema.extend({
  inviterName: z.string().nullable(),
});
export type InvitePreview = z.infer<typeof invitePreviewSchema>;

export type CreateInviteInput = {
  /** null: the link never expires. */
  expiresInDays: number | null;
  /** null: no use limit. */
  maxUses: number | null;
};

/** The backend returns only the code; the shareable URL is this app's own address space. */
export function inviteUrl(code: string): string {
  return `${window.location.origin}/invite/${code}`;
}
