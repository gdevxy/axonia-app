/**
 * The address a Microsoft directory signs people in at, rebuilt here so the console can show it.
 *
 * The backend stays authoritative: `OidcIssuerSource.resolvedInto` derives this same string from
 * `EntraIssuer.of` and refuses a write that supplies one, and nothing computed here is ever sent.
 * The duplication is the price of showing an administrator what axonia will use before it is used,
 * so the literal below is pinned by a test on each side - `entra-issuer.test.ts` here and
 * `EntraIssuerTest.derivesTheIssuerFromTheDirectoryId` there - rather than left to drift into
 * showing one address and writing another.
 */
const COMMERCIAL_CLOUD = "https://login.microsoftonline.com";

const DIRECTORY_ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

export function entraIssuer(directoryId: string): string {
  return `${COMMERCIAL_CLOUD}/${directoryId.trim()}/v2.0`;
}

/**
 * The issuer for a directory ID that is actually one, and null for anything else.
 *
 * Half a GUID is not a directory, and showing the address it would make while somebody is still
 * typing states an address no directory answers at. Nothing at all is the honest thing to draw
 * until the value could name a real one.
 */
export function derivedIssuerOf(directoryId: string): string | null {
  const trimmed = directoryId.trim();
  return DIRECTORY_ID.test(trimmed) ? entraIssuer(trimmed) : null;
}
