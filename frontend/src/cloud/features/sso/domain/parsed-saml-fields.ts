import { z } from "zod";

/**
 * What `POST /sso/connections/parse-metadata` extracts from a pasted IdP metadata document.
 * Mirrors the backend's `ParsedSamlFields`.
 *
 * Its own module rather than a corner of `sso-connection`, which is at the 300-line cap. The seam
 * is a real one: this is the reading of a document somebody pasted, which is thrown away unless a
 * save follows, while everything left there is the connection as axonia holds it.
 *
 * Never rendered in full: each is a base64 blob hundreds of characters long, and a live Entra
 * document publishes three to fifteen of them. The console says how many were found.
 */
export const parsedSamlFieldsSchema = z.object({
  entityId: z.string(),
  ssoUrl: z.string(),
  signingCertificates: z.array(z.string()),
});

export type ParsedSamlFields = z.infer<typeof parsedSamlFieldsSchema>;
