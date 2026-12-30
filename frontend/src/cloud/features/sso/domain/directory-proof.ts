import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import {
  federatesMicrosoftDirectory,
  restsOnMicrosoftsKeys,
} from "@/cloud/features/sso/domain/sso-connection";

/**
 * The zone Microsoft operates itself, carried with its leading dot so the test is a label
 * boundary rather than a string ending. A bare `endsWith("onmicrosoft.com")` would accept
 * `notonmicrosoft.com`, a name anybody can register, and the length test rules out the apex
 * `onmicrosoft.com`, which belongs to no tenant.
 */
const MICROSOFT_ISSUED_SUFFIX = ".onmicrosoft.com";

/**
 * Whether Microsoft issued the name and still operates its zone. Mirrors
 * `DirectoryDomainProof.isMicrosoftIssuedName` on the backend, which is the side that decides;
 * this copy exists so the console never offers an action the backend will refuse.
 */
export function isMicrosoftIssuedDomain(domain: string): boolean {
  const name = domain.trim().toLowerCase();
  return (
    name.length > MICROSOFT_ISSUED_SUFFIX.length &&
    name.endsWith(MICROSOFT_ISSUED_SUFFIX)
  );
}

/**
 * Whether the directory proof can be offered for this domain at all.
 *
 * Both halves are required, and the suffix half is the one that must not be relaxed. The route
 * answers a bare `{"verified": false}` for a domain it refuses, which is the same answer a TXT
 * record that has not propagated gives, so offering the action on a domain the backend will
 * refuse would render a refusal as a failed DNS check.
 *
 * Deliberately looser than the backend in one dimension, and it cannot be otherwise. Only
 * Microsoft knows which directory a domain belongs to, so `DirectoryDomainProof.voucherFor` can
 * require the proved connection to name *that* directory, while this predicate can only ask that
 * some Entra connection on Microsoft's keys proved *a* directory. So the action can be offered and still be
 * refused. That is why the refusal copy names the domain's absence from a proved directory rather
 * than claiming no directory is proved at all: the second reading is the tempting "fix" here, and
 * it would be wrong.
 */
export function canVouchForDomain(
  domain: string,
  connections: readonly SsoConnection[],
): boolean {
  return isMicrosoftIssuedDomain(domain) && connections.some(provesADirectory);
}

/**
 * A connection that has proved the Microsoft directory it names, on keys that are Microsoft's: see
 * `restsOnMicrosoftsKeys`, which mirrors the backend rule the stamp is granted and read under.
 */
function provesADirectory(connection: SsoConnection): boolean {
  return (
    restsOnMicrosoftsKeys(connection) && connection.tenantProvedAt !== null
  );
}

/**
 * What would have to happen for this connection's sign-in keys to become Microsoft's, in one sentence, chosen from the
 * three states such a connection can be in. The strip states the cause and then this; the domain row states the limit
 * and then this, so the remedy an administrator reads is the same wherever they meet it.
 *
 * The cause is never a missing claim. Since the SAML importer landed, Entra's directory id is read from every
 * assertion; what proves nothing is a value validated against a certificate the same administrator pasted. What lifts
 * that depends on whether the row carries the application ID the descriptor address is derived from, because the
 * console offers no way to add one to a connection created without it.
 */
export function whyTheKeysAreNotMicrosofts(connection: SsoConnection): string {
  if (connection.samlTrustRoot === null) {
    return "Saving the connection again records it.";
  }
  if (connection.providerClientId === null) {
    return "Taking the keys from Microsoft needs the application ID, which only a connection created with it carries.";
  }
  return "Once Microsoft's metadata address answers, saving the connection again takes the keys from Microsoft.";
}

/**
 * The limit a domain row prints for a connection the proof is foreclosed on: the one thing that is true of every such
 * connection, and then what would lift it.
 *
 * A function rather than a constant, because the second half is not one sentence. It stays in step with
 * {@link forecloseDirectoryProof}, which decides when it prints; the domain row is the only place it is met.
 */
export function pastedRootLimit(connection: SsoConnection): string {
  return `A SAML connection whose sign-in keys are not confirmed to be Microsoft's cannot verify an onmicrosoft.com domain. ${whyTheKeysAreNotMicrosofts(connection)}`;
}

/**
 * Whether this connection forecloses the directory proof as it stands, as opposed to merely not having made it yet.
 * A connection on Microsoft's keys that has not proved a tenant is one sign-in away; one on a pasted certificate, or
 * one whose root was never recorded, is not, until it is saved back onto the derived address.
 *
 * The protocol is not asked: {@link restsOnMicrosoftsKeys} answers true for every Entra OIDC connection, so the only
 * Entra connections left here are SAML ones off the descriptor root.
 */
export function forecloseDirectoryProof(connection: SsoConnection): boolean {
  return (
    federatesMicrosoftDirectory(connection.provider) &&
    !restsOnMicrosoftsKeys(connection)
  );
}
