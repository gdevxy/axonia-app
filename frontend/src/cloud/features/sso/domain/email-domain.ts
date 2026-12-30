const DOMAIN_LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
const DOMAIN_PATTERN = new RegExp(
  `^${DOMAIN_LABEL}(?:\\.${DOMAIN_LABEL})+$`,
  "i",
);
const MAX_DOMAIN_LENGTH = 253;

export const EMAIL_DOMAIN_HINT = "Enter a domain like “example.com”.";

export function validateEmailDomain(raw: string): string | null {
  const domain = raw.trim();
  if (domain.length > MAX_DOMAIN_LENGTH || !DOMAIN_PATTERN.test(domain)) {
    return EMAIL_DOMAIN_HINT;
  }
  return null;
}
