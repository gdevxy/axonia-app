import { Fingerprint } from "lucide-react";

import type { IdpProvider } from "@/cloud/features/sso/domain/sso-connection";
import { federatesMicrosoftDirectory } from "@/cloud/features/sso/domain/sso-connection";
import { GoogleMark, MicrosoftMark } from "@/components/ui/BrandMarks";

interface IdpMarkProps {
  provider: IdpProvider;
  className?: string | undefined;
}

/**
 * A login method's mark, keyed on the stored provider rather than on a display name.
 *
 * Deliberately not `features/identity`'s `ProviderMark`, which reads a label string because that
 * is all a member's own account page has: a sentence Keycloak composed. Here the typed provider is
 * in hand, so matching prose would be throwing a fact away and then guessing it back.
 *
 * Every branch draws something. A catalogue of three tiles where one carries a logo and two carry
 * nothing reads as two broken images, and the fallback is a glyph rather than a blank so a generic
 * connection sits on the same baseline as a branded one. `OKTA` takes the fallback: axonia holds no
 * Okta artwork, and a mark invented for a vendor is worse than an honest generic one.
 *
 * The fallback is deliberately not `KeyRound`, which is the settings rail's own mark for the Login
 * methods section: on the index those two sit a few centimetres apart, and one glyph meaning both
 * "this section" and "this vendor" teaches nothing.
 */
export function IdpMark({ provider, className }: Readonly<IdpMarkProps>) {
  if (federatesMicrosoftDirectory(provider)) {
    return <MicrosoftMark className={className} />;
  }
  if (provider === "GOOGLE") {
    return <GoogleMark className={className} />;
  }
  return <Fingerprint className={className} aria-hidden />;
}
