import { z } from "zod";

/**
 * What a brokered sign-in test said, and null until one has been run. Declared once and read by
 * both the route and the connection that owns it: the two columns are the same column, stamped on
 * different rows, and the connection's own row is also its base route's.
 */
export const connectionTestOutcomeSchema = z
  .enum(["PASSED", "FAILED"])
  .nullable();

/**
 * One domain this connection routes, with the proof of the sign-in through its own alias. Mirrors
 * the backend's `dev.axonia.identity.ConnectionRoute`.
 *
 * A route whose alias is the connection's own `keycloakIdpAlias` is the base route: its three test
 * fields restate the connection's own `lastTest*` columns, so a row reads one shape whichever alias
 * it holds. A derived alias answers at an endpoint of its own and is stamped on its own row by a
 * test run through that alias; a passed test through the base alias says nothing about it.
 */
export const connectionRouteSchema = z.object({
  domain: z.string(),
  keycloakIdpAlias: z.string(),
  lastTestOutcome: connectionTestOutcomeSchema,
  lastTestDetail: z.string().nullable(),
  lastTestAt: z.string().nullable(),
});

export type ConnectionRoute = z.infer<typeof connectionRouteSchema>;
