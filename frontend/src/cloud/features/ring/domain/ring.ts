import { z } from "zod";

/** The rings the server knows, in the order the picker offers them. */
export const RINGS = [
  "GOLD",
  "VIOLET",
  "TEAL",
  "EMBER",
  "STEEL",
  "FERN",
] as const;

const ringSchema = z.enum(RINGS);

export type Ring = z.infer<typeof ringSchema>;

export const ownRingSchema = z.object({ ring: ringSchema.nullable() });

/** One person and the ring they wear. Somebody without a ring is absent from the server's answer. */
export const wornRingSchema = z.object({
  subject: z.string(),
  ring: ringSchema,
});

export type WornRing = z.infer<typeof wornRingSchema>;
