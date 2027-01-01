import type { OpenedCompany } from "./company";
import type { CompanyNotice, Conversion, ConvertInput } from "./conversion";

export interface ConversionGateway {
  read(communityId: string): Promise<Conversion>;
  /** Rejects with a `MembersChangedError` when the members are not those in `seen`. */
  convert(communityId: string, input: ConvertInput): Promise<OpenedCompany>;
  /** The company it became, or null while it is still a community. Rejects with an
   *  `OtherOrganizationError` when the caller is in another organization by now. */
  companyNow(communityId: string): Promise<OpenedCompany | null>;
  /** What a member who came along has not closed yet. */
  notice(): Promise<CompanyNotice | null>;
  closeNotice(): Promise<void>;
}
