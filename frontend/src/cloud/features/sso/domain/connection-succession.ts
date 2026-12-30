import { z } from "zod";

import { pageSchema } from "@/lib/page";

/**
 * The window a customer opened on one connection, declaring that the people arriving through it are
 * the people who used to arrive through another of theirs. Mirrors the backend's
 * `dev.axonia.identity.ConnectionSuccession`.
 *
 * `open` is read and never re-derived here. The backend answers false for three states, only one of
 * which a date can see: a window ended early, a window that has lapsed, and a window whose
 * predecessor is gone or which names its own connection. The last two reach Keycloak as no
 * succession at all, so a console judging openness from `closesAt` would call a window open while
 * the door it describes was shut.
 *
 * A closed window loses its predecessor and its rewrites, because closing nulls the connection's own
 * `succeeds_connection_id`: the declaration does not outlive the decision to end it. What it keeps is
 * what happened - `closedAt`, `matchedCount`, and `closesAt`, which stops being the window's end and
 * becomes the end it was given. That last one is not bookkeeping: a provider serving a domain whose
 * proof has lapsed goes on matching until exactly that instant, and it is the only date in the system
 * that says when.
 *
 * `matchesPurged` turns true once retention has deleted the matched rows and kept only their count.
 * `matchedCount` reads that kept total from then on rather than counting rows, so the headline number
 * never changes meaning either side of the sweep.
 */
export const connectionSuccessionSchema = z.object({
  predecessorConnectionId: z.number().nullable(),
  predecessorDisplayName: z.string().nullable(),
  closesAt: z.string().nullable(),
  closedAt: z.string().nullable(),
  open: z.boolean(),
  /** Each of this connection's routable domains that changed, mapped to the one its addresses came from. */
  rewrites: z.record(z.string(), z.string()),
  matchedCount: z.number(),
  matchesPurged: z.boolean(),
});

export type ConnectionSuccession = z.infer<typeof connectionSuccessionSchema>;

/**
 * One member a succession recognised. Mirrors the backend's `dev.axonia.identity.SuccessionLinkView`.
 *
 * `matchedAddress` is the address the member **held**, which under a declared rewrite is not
 * the address they arrived with. It is the half worth keeping: the arriving one is already on the
 * connection, and the one they held is what the rule actually matched.
 *
 * `displayName` and `currentAddress` are null where the subject no longer resolves: the member is
 * joined to the row rather than required by it, so the link still lists, naming what it can.
 */
const successionLinkSchema = z.object({
  userId: z.string(),
  displayName: z.string().nullable(),
  matchedAddress: z.string(),
  currentAddress: z.string().nullable(),
  matchedBy: z.enum(["EXACT_ADDRESS", "REWRITTEN_ADDRESS"]),
  linkedAt: z.string(),
});

export type SuccessionLink = z.infer<typeof successionLinkSchema>;

export const successionLinkPageSchema = pageSchema(successionLinkSchema);

/**
 * What `PUT /sso/connections/{id}/succession` carries.
 *
 * `predecessorConnectionId` is an id and never an alias. The Keycloak authenticator trusts the alias
 * it is given and cannot check whose connection it names, so the alias it eventually gets has to be
 * resolved by the backend from a row the Organization owns.
 */
export interface DeclareSuccessionBody {
  predecessorConnectionId: number;
  /** An ISO-8601 instant: when the window lapses on its own. */
  closesAt: string;
  /** A domain absent from the map kept its addresses. */
  rewrites: Record<string, string>;
}
