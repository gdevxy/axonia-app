import type {
  ConnectionSuccession,
  DeclareSuccessionBody,
  SuccessionLink,
} from "@/cloud/features/sso/domain/connection-succession";
import type {
  EmailDomainClaim,
  VerificationResult,
} from "@/cloud/features/sso/domain/email-domain-claim";
import type { ParsedSamlFields } from "@/cloud/features/sso/domain/parsed-saml-fields";
import type {
  CreateSsoConnectionBody,
  SpMetadata,
  SsoConnection,
  TestTicket,
  UpdateConnectionDetailsBody,
  UpdateSsoConnectionBody,
} from "@/cloud/features/sso/domain/sso-connection";
import type { Page } from "@/lib/page";

/** Driving port: all SSO connection I/O declared here; adapters implement it. */
export interface SsoGateway {
  listConnections(): Promise<SsoConnection[]>;
  getConnection(id: number): Promise<SsoConnection>;
  createConnection(body: CreateSsoConnectionBody): Promise<SsoConnection>;
  updateConnection(
    id: number,
    body: UpdateSsoConnectionBody,
  ): Promise<SsoConnection>;
  /**
   * Writes the connection's name and the domains it declares, and nothing else.
   *
   * The only write a caller with no provider credential can make. {@link updateConnection} replaces
   * the whole connection and demands one, and a stored secret is never sent back, so renaming a
   * connection and declaring a proved domain both go through here.
   */
  updateConnectionDetails(
    id: number,
    body: UpdateConnectionDetailsBody,
  ): Promise<SsoConnection>;
  deleteConnection(id: number): Promise<void>;
  getSpMetadata(): Promise<SpMetadata>;
  verifyConnection(id: number): Promise<SsoConnection>;
  checkGraphConsent(id: number): Promise<SsoConnection>;
  /**
   * Re-asks whether anything usable answers where this connection says its identity provider
   * lives, and returns the connection carrying the refreshed `issuerReachable`.
   */
  checkIssuer(id: number): Promise<SsoConnection>;
  /**
   * Mints one single-use ticket authorising one brokered sign-in test of this connection, through
   * the route `alias` names. The base alias tests the connection itself; a derived alias tests the
   * domain that alias answers for, and nothing else proves that one.
   */
  mintTestTicket(id: number, alias: string): Promise<TestTicket>;
  /**
   * Parses a pasted SAML IdP metadata document without saving it, so what axonia understood can
   * be shown before an administrator commits to it via {@link updateConnection}.
   */
  parseSamlMetadata(xml: string): Promise<ParsedSamlFields>;
  /**
   * Declares that people arriving through this connection are the people who used to arrive through
   * another of the Organization's, until the window given closes. Re-declaring replaces the standing
   * declaration, which is how a window is extended or a rewrite corrected.
   */
  declareSuccession(
    id: number,
    body: DeclareSuccessionBody,
  ): Promise<ConnectionSuccession>;
  /**
   * Ends the window now, whatever its end date said. The members it already matched keep their
   * accounts and stay listed: closing ends the matching, not what it decided.
   */
  closeSuccession(id: number): Promise<void>;
  /**
   * One page of who the succession recognised, newest first and filtered by `q`, whether or not
   * the window is still open.
   */
  listSuccessionLinks(
    id: number,
    params: { q: string; page: number },
  ): Promise<Page<SuccessionLink>>;
  /** Takes one member's arrival back off the account it was joined to. */
  undoSuccessionLink(id: number, userId: string): Promise<void>;
  listEmailDomainClaims(): Promise<EmailDomainClaim[]>;
  claimEmailDomain(domain: string): Promise<EmailDomainClaim>;
  verifyEmailDomain(domain: string): Promise<VerificationResult>;
  /**
   * Proves the domain through the Microsoft directory that issued it. Only ever proves a
   * `*.onmicrosoft.com` name; every other domain comes back unverified, which is the same answer
   * an unpropagated TXT record gives, so the console offers this only where it can succeed.
   */
  verifyEmailDomainViaDirectory(domain: string): Promise<VerificationResult>;
  revokeEmailDomainClaim(domain: string): Promise<void>;
}
