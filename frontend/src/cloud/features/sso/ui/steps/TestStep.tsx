import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import { routeOutcomeView } from "@/cloud/features/sso/domain/route-outcome";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ExpiredSecretWarning } from "@/cloud/features/sso/ui/steps/ExpiredSecretWarning";
import {
  RouteOutcome,
  RouteSignIn,
} from "@/cloud/features/sso/ui/steps/RouteSignIn";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import { StatusChip } from "@/components/ui/StatusChip";
import { usePermissions } from "@/features/admin/api/use-permissions";

/**
 * What the step says when there is nothing to test, which is a connection routing no domain.
 *
 * It names the step to go back to rather than describing the work, because the work is one card
 * away and the walk can take somebody there.
 */
const NOTHING_ROUTES_YET =
  "No domain routes through this connection yet, so there is no sign-in to prove. Add one on the Domains step.";

const WHY_ONE_PER_ROUTE =
  "A domain answers at an alias of its own, so a pass on one proves nothing about the next.";

function routesAnyDomain(connection: SsoConnection): boolean {
  return connection.routedDomains.length > 0;
}

interface RouteRowProps {
  connection: SsoConnection;
  route: ConnectionRoute;
  canTest: boolean;
}

function RouteRow({ connection, route, canTest }: Readonly<RouteRowProps>) {
  const view = routeOutcomeView(route);
  return (
    <li className="border-border flex flex-col gap-3 border-t py-4">
      <div className="flex flex-wrap items-center gap-3">
        <span className="text-foreground min-w-0 flex-1 font-mono text-sm break-words">
          {route.domain}
        </span>
        <StatusChip tone={view.tone} label={view.label} />
      </div>
      <RouteOutcome route={route} />
      <RouteSignIn connection={connection} route={route} canMint={canTest} />
    </li>
  );
}

interface TestStepProps {
  connection: SsoConnection;
  onBack?: (() => void) | undefined;
  onContinue?: (() => void) | undefined;
}

/**
 * The last step, and the only one that proves anything end to end. Everything before it checks a
 * piece; this walks a real brokered round trip through the customer's identity provider and records
 * what came back, including the tenant stamp the directory proof depends on.
 *
 * One row per route, and no connection-level test link. That link minted a ticket against the
 * connection's own alias, which is the first declared domain's route under another name, so the
 * step and the domain rows were proving the same fact through two controls with two different
 * chips. Now the routes are the step's whole content, and they are the only place a sign-in is
 * proved anywhere in the walk.
 *
 * Finish is its footer action, and it opens on exactly the two facts `testFact` ticks this step
 * on: the connection's own test passed, and a domain routes. Deliberately not "every route
 * passed", which would be stricter than graduation and so could never be seen: `isGraduated` reads
 * those same two columns, so the page has already become the live summary by then. A second,
 * stricter rule here would be a disabled button on an unreachable screen. An unproved second route
 * is reported where it can be acted on, which is its own row.
 */
export function TestStep({
  connection,
  onBack,
  onContinue,
}: Readonly<TestStepProps>) {
  const { can } = usePermissions();
  const routes = connection.routes;

  return (
    <WizardStep
      title="Test sign-in"
      description={routes.length > 1 ? WHY_ONE_PER_ROUTE : undefined}
      onBack={onBack}
      onContinue={onContinue}
      continueLabel="Finish"
      isContinueDisabled={
        connection.lastTestOutcome !== "PASSED" || !routesAnyDomain(connection)
      }
    >
      <ExpiredSecretWarning connection={connection} />
      {routes.length === 0 ? (
        <p className="text-muted-foreground text-sm">{NOTHING_ROUTES_YET}</p>
      ) : (
        <ul className="flex flex-col gap-3">
          {routes.map((route) => (
            <RouteRow
              key={route.keycloakIdpAlias}
              connection={connection}
              route={route}
              canTest={can("sso:write")}
            />
          ))}
        </ul>
      )}
    </WizardStep>
  );
}
