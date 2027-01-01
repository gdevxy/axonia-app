import { z } from "zod";

/** What applies to the company the session is in. */
export const companySchema = z.object({
  openedByPerson: z.boolean(),
  inviteLinks: z.boolean(),
  /** Whether people sign in by the company or its directory names them. */
  companyLogin: z.boolean(),
  /** Whether a login connection exists, whatever its status. A directory alone is none. */
  loginConnected: z.boolean(),
});
export type Company = z.infer<typeof companySchema>;

export const openedCompanySchema = z.object({
  id: z.string(),
  name: z.string(),
  communitySlug: z.string(),
});
export type OpenedCompany = z.infer<typeof openedCompanySchema>;

export type OpenCompanyInput = Readonly<{
  name: string;
  communityName: string;
}>;

/** The longest name a company or its first community may have. */
export const NAME_LIMIT = 80;
