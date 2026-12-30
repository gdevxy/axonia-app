import { z } from "zod";

const hubVisibilitySchema = z.enum(["PUBLIC", "PRIVATE"]);
export type HubVisibility = z.infer<typeof hubVisibilitySchema>;

export const hubSchema = z.object({
  id: z.string(),
  address: z.string().nullable(),
  name: z.string(),
  visibility: hubVisibilitySchema,
  tagline: z.string().nullable(),
  memberCount: z.number(),
});
export type Hub = z.infer<typeof hubSchema>;

export const publicHubSummarySchema = z.object({
  id: z.string(),
  address: z.string().nullable(),
  name: z.string(),
  tagline: z.string().nullable(),
  memberCount: z.number(),
  badgeUrl: z.string().nullable().optional(),
  accentColor: z.string().nullable().optional(),
});
export type PublicHubSummary = z.infer<typeof publicHubSummarySchema>;

export type CreateHubInput = {
  name: string;
  tagline?: string;
  visibility: HubVisibility;
};
