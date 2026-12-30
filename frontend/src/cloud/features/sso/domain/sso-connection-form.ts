import { z } from "zod";

import type { IdpProvider } from "@/cloud/features/sso/domain/sso-connection";
import {
  federatesMicrosoftDirectory,
  idpProviderSchema,
} from "@/cloud/features/sso/domain/sso-connection";
import { todayIso } from "@/lib/today-iso";

// Every message below ends in a full stop, because they land together in one red column and three
// of them used not to: two refusals visible at once, punctuated two different ways, read as two
// different kinds of statement. The full stop is the convention this feature already had in the
// majority, shared with `ConnectionNameField` and with the error line `unshownRefusal` builds by
// joining several of these into one paragraph.

/**
 * What a schema refused, keyed by the field path that produces it, which is how every form here
 * looks an error up.
 *
 * One statement of the mapping rather than one per form: the two that validate a connection and the
 * dialog that creates one all need it, and a second copy is how a path spelt `oidc.issuer` in one
 * place and `oidc/issuer` in another would go unnoticed.
 */
export function refusalsOf<T>(
  parsed: z.ZodSafeParseResult<T>,
): Record<string, string> {
  if (parsed.success) {
    return {};
  }
  return Object.fromEntries(
    parsed.error.issues.map((issue) => [issue.path.join("."), issue.message]),
  );
}

/**
 * The OIDC credential a connection is written with, as the console refuses it before sending.
 *
 * `issuer` carries no `min(1)` of its own, and that is a rule that moved rather than a rule that
 * went: whether an issuer is required depends on the provider, which this object does not carry.
 * `hasIssuerUnlessDerived` below states it where the provider is known.
 *
 * The secret's refusal names no field, and that is deliberate. Every other message here names the
 * one it belongs to, but the secret's box is called `Client secret` where a connection is being
 * created and `New client secret` where one is being rotated, and a message naming the first of
 * those sits on the rotate panel one row under a statement about the secret axonia already holds -
 * which is the reading the rename closed on the label and would reopen on the error line. Wording
 * it for neither surface is what keeps that closed. The alternative, keying the message the way
 * `secretLabels` is keyed, would put a fact about which screen is drawing into a domain rule that
 * two forms share precisely because it knows nothing of either.
 */
const oidcConfigSchema = z.object({
  issuer: z.string(),
  clientId: z.string().min(1, "Client ID is required."),
  clientSecret: z.string().min(1, "A secret is required."),
  scopes: z.string().optional(),
  secretExpiry: z.enum(["DATED", "NEVER_EXPIRES"]).optional(),
  secretExpiresAt: z.string().optional(),
});

/**
 * The directory a connection federates, shared as a shape rather than as a schema.
 *
 * Every form below carries these two fields and refuses them by the same rule, and a refined schema
 * is no longer something a second schema can extend. Sharing the shape is what keeps the three from
 * drifting on which provider owns a directory ID.
 */
const directoryShape = {
  provider: idpProviderSchema,
  aadTenantId: z.string(),
};

/**
 * The directory rule, stated once so the schemas below cannot drift apart on it.
 *
 * It is keyed on `provider` rather than on the protocol, because the field it guards is the one
 * an Entra connection carries whatever it speaks.
 */
const hasDirectoryIfEntra = (input: {
  provider: IdpProvider;
  aadTenantId: string;
}) => !federatesMicrosoftDirectory(input.provider) || input.aadTenantId !== "";

const DIRECTORY_REQUIRED = {
  message: "A directory (tenant) ID is required for Entra.",
  path: ["aadTenantId"],
};

/**
 * The issuer rule, stated beside the directory rule for the same reason: one statement, so the
 * form that first writes a credential and the step that rewrites one cannot disagree.
 *
 * A provider federating a Microsoft directory has no issuer field at all, because axonia derives
 * the address from the directory ID and the backend refuses a body that carries one. Every other
 * provider still has to say where its identity provider lives, which is the half of the old
 * unconditional rule that has to survive: without it a generic OIDC connection could be saved with
 * no address to send anybody to.
 */
const hasIssuerUnlessDerived = (input: {
  provider: IdpProvider;
  oidc: { issuer: string };
}) => federatesMicrosoftDirectory(input.provider) || input.oidc.issuer !== "";

const ISSUER_REQUIRED = {
  message: "Issuer URL is required.",
  path: ["oidc", "issuer"],
};

/**
 * The expiry rule, and the only place in axonia that requires the choice at all.
 *
 * The backend deliberately does not: a write that says nothing about the secret it is replacing is
 * accepted and recorded as unknown, because saying nothing is a true answer. That makes this form
 * the one thing standing between an administrator and a credential nothing can ever warn about, so
 * the rule lives here rather than being mirrored from a server rule that does not exist.
 *
 * Stated as a refinement rather than as a required field on the config, so it is refused beside the
 * issuer and the directory on one parse instead of hiding them behind itself.
 */
const statesTheExpiry = (input: {
  oidc: { secretExpiry?: string | undefined };
}) => input.oidc.secretExpiry !== undefined;

const EXPIRY_REQUIRED = {
  message: "State whether the secret expires.",
  path: ["oidc", "secretExpiry"],
};

/**
 * The other half of the pair, which is the one shape a form can still build that the backend
 * refuses under `SSO_SECRET_EXPIRY_INVALID`.
 *
 * Its mirror image - a date carried without the choice - is not a rule here because it is not
 * reachable: `oidcCredential` composes the date onto the `DATED` branch alone, so a date left in
 * the field after the choice is flipped is dropped rather than sent and refused.
 */
const hasDateIfDated = (input: {
  oidc: {
    secretExpiry?: string | undefined;
    secretExpiresAt?: string | undefined;
  };
}) =>
  input.oidc.secretExpiry !== "DATED" ||
  input.oidc.secretExpiresAt !== undefined;

const EXPIRY_DATE_REQUIRED = {
  message: "An expiry date is required.",
  path: ["oidc", "secretExpiresAt"],
};

/**
 * The floor the calendar already draws, stated again where a typed date has to pass through it.
 *
 * `minValue` on the picker disables the days before today in the popover alone. The date segments
 * still take a typed year, so without this rule a mistyped `2025` parsed, validated and was sent,
 * and the row it wrote is one the expiry warning fires on the moment it is saved. The two bounds
 * share `todayIso()` deliberately: a rule refusing a day the calendar still offers, or offering a
 * day the rule refuses, is worse than either bound alone.
 *
 * Compared on the date half, because this runs against the credential as it is sent, where the day
 * has already become the instant at its start in UTC.
 *
 * Like the choice rule above, it lives here rather than mirroring a server rule: the backend takes
 * any instant, and a past expiry is a true statement about a credential that has already lapsed.
 * It is the console that has no business writing one.
 */
const expiryIsNotPast = (input: {
  oidc: { secretExpiresAt?: string | undefined };
}) =>
  input.oidc.secretExpiresAt === undefined ||
  input.oidc.secretExpiresAt.slice(0, 10) >= todayIso();

const EXPIRY_DATE_PAST = {
  message: "An expiry date cannot be in the past.",
  path: ["oidc", "secretExpiresAt"],
};

/**
 * The application rule, keyed on the provider exactly as the directory rule above is.
 *
 * Conditional rather than a plain required field, and for the reason `unshownRefusal` exists: only
 * a provider whose metadata address axonia builds has an application registration to name, so a
 * form belonging to a provider that publishes its own address would be refused for a field it never
 * draws, and its save button would visibly do nothing.
 */
const hasApplicationIfEntra = (input: {
  provider: IdpProvider;
  samlApplicationId: string;
}) =>
  !federatesMicrosoftDirectory(input.provider) ||
  input.samlApplicationId !== "";

const APPLICATION_REQUIRED = {
  message: "An application (client) ID is required for Entra over SAML.",
  path: ["samlApplicationId"],
};

/**
 * What a connection with no credential of its own is still refused for.
 *
 * A SAML connection has no issuer, client id or secret: the identity provider's metadata stands
 * in for all three and arrives at the Connect step. What it can still have is a directory, so
 * this is the whole of what a generic SAML form validates. A form for a provider whose metadata
 * address axonia builds validates against `entraSamlSchema` below as well, for the second
 * identifier that address is built from.
 */
export const entraTenantSchema = z
  .object(directoryShape)
  .refine(hasDirectoryIfEntra, DIRECTORY_REQUIRED);

/**
 * What an Entra connection speaking SAML is refused for, and the whole of its form.
 *
 * No paste, because axonia builds the metadata address from these two identifiers rather than
 * accepting one. Keycloak, not axonia, fetches that address, from inside the private network, so a
 * derived URL is the difference between a request axonia controls and one a customer chose.
 *
 * Both refinements run on one parse, so a form naming neither identifier names both refusals at
 * once rather than one save apart.
 *
 * The directory refinement is deliberately not the only source of that refusal: the dialog runs
 * this beside `credentialRefusals`, which emits the identical `aadTenantId` key and message, so the
 * two agree rather than one covering for the other. It is kept here so the schema states the whole
 * of what this form is refused for on its own, and so the unit tests can exercise it directly.
 * Change one source and check the other.
 */
export const entraSamlSchema = z
  .object({ ...directoryShape, samlApplicationId: z.string() })
  .refine(hasDirectoryIfEntra, DIRECTORY_REQUIRED)
  .refine(hasApplicationIfEntra, APPLICATION_REQUIRED);

/**
 * A connection's credential, and nothing else: shared by the dialog that first writes one and
 * the Credentials step that rewrites it, so the two cannot disagree about what a usable one is.
 *
 * It deliberately says nothing about email domains. The console used to refuse a write carrying
 * none, which the backend never did, and the Domains step now owns them: they are proved after a
 * connection exists, not typed before it. Validating a field a form does not show turned that
 * step's only action into a control that visibly did nothing.
 *
 * The directory refinement stays, because that field is on both forms.
 *
 * The first two refinements never both apply: one asks a Microsoft-directory provider for its
 * directory ID, the other asks every provider that is not one for its issuer. The three expiry
 * rules apply to every provider alike. Chaining all five hides nothing, because they run on one
 * parse rather than each waiting on the last.
 */
export const credentialsStepSchema = z
  .object({ ...directoryShape, oidc: oidcConfigSchema })
  .refine(hasDirectoryIfEntra, DIRECTORY_REQUIRED)
  .refine(hasIssuerUnlessDerived, ISSUER_REQUIRED)
  .refine(statesTheExpiry, EXPIRY_REQUIRED)
  .refine(hasDateIfDated, EXPIRY_DATE_REQUIRED)
  .refine(expiryIsNotPast, EXPIRY_DATE_PAST);
