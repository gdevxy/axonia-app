/**
 * The scopes a brokered OIDC connection asks the customer's identity provider for.
 *
 * The field behind this was a bare text box that started empty and was never explained, and the
 * cost of that showed up in a real directory: a connection reached Keycloak carrying
 * `defaultScope: "yes"`, because somebody had to type something and nothing said what. Three
 * scopes carry the whole product, so they are named here rather than left to be guessed.
 */

/**
 * The one scope that is not a choice.
 *
 * Keycloak prepends it to whatever a connection asks for. Measured against a live realm rather
 * than read off the documentation: an identity provider configured with `defaultScope: "yes"`
 * sent `scope=openid+yes` upstream. So the chip that shows it states a fact about the request,
 * and turning it off would be a control over nothing.
 */
export const IMPLIED_SCOPE = "openid";

export interface ChoosableScope {
  name: string;
  /** What a connection loses without it, in the few words the line under the field has room for. */
  costOfDropping: string;
}

/**
 * The two scopes worth offering back once they are removed: each one feeds an attribute mapper
 * axonia provisions on every connection, so dropping either has a consequence.
 *
 * `groups` is deliberately not here even though `groups-importer` reads a groups claim. It is not
 * scope-gated anywhere axonia federates: Entra emits it from the app registration's token
 * configuration, and every other provider decides it its own way. Offering it would be a control
 * wired to nothing.
 */
export const CHOOSABLE_SCOPES: readonly ChoosableScope[] = [
  { name: "email", costOfDropping: "no member address" },
  { name: "profile", costOfDropping: "no display name" },
];

const NAMED_SCOPES: readonly string[] = [
  IMPLIED_SCOPE,
  ...CHOOSABLE_SCOPES.map((scope) => scope.name),
];

/** What a new connection asks for, and what an existing one is offered again when it is re-saved. */
export const DEFAULT_SCOPES = NAMED_SCOPES.join(" ");

/**
 * The named scopes first and in a fixed order, then everything else as written, each once.
 *
 * Without it a scope removed and added back would move to the end of the list, so the chips would
 * rearrange themselves under a control that changed nothing about what is sent.
 */
function ordered(tokens: readonly string[]): string[] {
  const unique = [...new Set(tokens)];
  const named = NAMED_SCOPES.filter((scope) => unique.includes(scope));
  return [...named, ...unique.filter((token) => !NAMED_SCOPES.includes(token))];
}

/** The scopes a stored value names beyond the implied one, however it was spaced. */
export function choosableScopes(value: string): string[] {
  const tokens = value.split(/\s+/).filter((token) => token !== "");
  return ordered(tokens).filter((token) => token !== IMPLIED_SCOPE);
}

/** The string the connection is provisioned with: the implied scope, then everything chosen. */
export function toScopeString(tokens: readonly string[]): string {
  return ordered([IMPLIED_SCOPE, ...tokens]).join(" ");
}
