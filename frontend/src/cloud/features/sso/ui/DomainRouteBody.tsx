import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import { idpCallbackUrl } from "@/cloud/features/sso/domain/idp-callback-url";
import type {
  SsoConnection,
  SsoProtocol,
} from "@/cloud/features/sso/domain/sso-connection";
import {
  RouteOutcome,
  RouteSignIn,
} from "@/cloud/features/sso/ui/steps/RouteSignIn";
import { CopyField } from "@/components/ui/CopyField";

interface ReplyUrlWords {
  label: string;
  copyLabel: (domain: string) => string;
}

/**
 * The provider's own word for the address, per protocol, and nothing about where to paste it: the
 * Connect step's portal path already says so, and the label names what it is.
 */
const REPLY_URL: Record<SsoProtocol, ReplyUrlWords> = {
  SAML: {
    label: "Reply URL for this domain",
    copyLabel: (domain) => `Copy the reply URL for ${domain}`,
  },
  OIDC: {
    label: "Redirect URI for this domain",
    copyLabel: (domain) => `Copy the redirect URI for ${domain}`,
  },
};

/**
 * The endpoint this route answers at, for a derived alias only.
 *
 * The first domain adopts the connection's own alias, whose address the Connect step hands over; a
 * second copy here would read as a second thing to paste. Null while the entity ID has not been
 * read yet, because a wrong address is worse than none.
 */
function replyUrlOf(
  connection: SsoConnection,
  route: ConnectionRoute,
  entityId: string | null,
): string | null {
  if (
    entityId === null ||
    route.keycloakIdpAlias === connection.keycloakIdpAlias
  ) {
    return null;
  }
  return idpCallbackUrl(entityId, route.keycloakIdpAlias);
}

interface DomainRouteBodyProps {
  /** The connection being read, which is the one routing this domain. */
  connection: SsoConnection;
  route: ConnectionRoute;
  /** axonia's own entity ID, the root every broker endpoint hangs off, and null while unread. */
  entityId: string | null;
  /**
   * Whether the sign-in test is minted from this row. False throughout the walk, which proves
   * sign-ins on its own step; true on a live connection, where this row is the only place a newly
   * added domain can be proved.
   */
  canTest: boolean;
}

/**
 * The body of a domain this connection routes: the address its alias answers at, the proof of the
 * last sign-in through that alias, and, where this is the surface that owns it, the control that
 * runs the next one.
 *
 * `DomainRow` stays presentational and gets this handed in as its body.
 */
export function DomainRouteBody({
  connection,
  route,
  entityId,
  canTest,
}: Readonly<DomainRouteBodyProps>) {
  const replyUrl = replyUrlOf(connection, route, entityId);
  const words = REPLY_URL[connection.protocol];

  return (
    <div className="flex flex-col gap-3">
      {replyUrl !== null && (
        <CopyField
          label={words.label}
          value={replyUrl}
          copyLabel={words.copyLabel(route.domain)}
        />
      )}
      <RouteOutcome route={route} />
      {canTest && <RouteSignIn connection={connection} route={route} canMint />}
    </div>
  );
}
