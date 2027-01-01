import type { Company, OpenCompanyInput, OpenedCompany } from "./company";
import type { InviteLink } from "./invite-link";

export interface CompaniesGateway {
  open(input: OpenCompanyInput): Promise<OpenedCompany>;
  current(): Promise<Company>;
  rename(name: string): Promise<void>;
  switchInviteLinks(enabled: boolean): Promise<void>;
  inviteLink(): Promise<InviteLink | null>;
  /** The current link, made when there is none. */
  makeInviteLink(): Promise<InviteLink>;
  /** A new link; the one before it no longer works. */
  resetInviteLink(): Promise<InviteLink>;
  /** Deletes the company and everything in it, confirmed by its name. */
  remove(id: string, name: string): Promise<void>;
}
