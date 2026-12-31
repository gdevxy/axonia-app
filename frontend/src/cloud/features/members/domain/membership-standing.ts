import { z } from "zod";

/** Where one person stands in the caller's organization, as its Owner sees it. */
export const membershipStandingSchema = z.object({
  state: z.enum(["PRESENT", "REMOVED", "LEFT", "SWITCHED_OFF"]),
  directoryManaged: z.boolean(),
  lastOwner: z.boolean(),
  resettableInvites: z.boolean(),
});

export type MembershipStanding = z.infer<typeof membershipStandingSchema>;

export type RemovalInput = Readonly<{ userId: string; resetInvites: boolean }>;
