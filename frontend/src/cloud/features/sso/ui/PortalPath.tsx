import { ChevronRight } from "lucide-react";

/**
 * The click-through to a place in somebody else's admin console, drawn as the path it is.
 *
 * An ordered list rather than a sentence: the segments have an order, and prose that says
 * "Enterprise applications, then Single sign-on, then Basic SAML Configuration" only re-encodes
 * an order the reader then has to decode again. The chevrons are decoration and are hidden, so
 * assistive tech reads the list items in order instead of a run of punctuation.
 *
 * Shared because both halves of the Connect step and the OIDC branch each name a different place
 * in the same portal, and three near-identical fragments is how one of them ends up styled
 * differently from the other two.
 */
export function PortalPath({
  segments,
}: Readonly<{ segments: readonly string[] }>) {
  return (
    <ol
      aria-label="Where to find this in the provider console"
      className="text-muted-foreground flex flex-wrap items-center gap-x-1.5 gap-y-1 text-xs"
    >
      {segments.map((segment, index) => (
        <li key={segment} className="flex items-center gap-x-1.5">
          {index > 0 && (
            <ChevronRight size={12} aria-hidden className="opacity-50" />
          )}
          {segment}
        </li>
      ))}
    </ol>
  );
}
