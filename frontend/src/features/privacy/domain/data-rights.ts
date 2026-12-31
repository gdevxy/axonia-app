import { z } from "zod";

export const dataRightsSchema = z.object({
  ownsAccount: z.boolean(),
  canExport: z.boolean(),
});
export type DataRights = z.infer<typeof dataRightsSchema>;
