import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import { useTestLink } from "@/cloud/features/sso/api/use-test-link";
import { failureSentence } from "@/cloud/features/sso/domain/connection-readiness";
import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import {
  formatStamp,
  VerdictRefresh,
} from "@/cloud/features/sso/ui/steps/StepVerdict";
import { TestLinkPanel } from "@/cloud/features/sso/ui/steps/TestLinkPanel";
import { Button } from "@/components/ui/Button";

/**
 * What the last sign-in through this alias found, in words, or nothing.
 *
 * A route nobody has tested gets no sentence: its chip already says so, and a line repeating it
 * would be the subtitle-restating-the-title the copy rules forbid.
 */
export function RouteOutcome({ route }: Readonly<{ route: ConnectionRoute }>) {
  const stamp =
    route.lastTestAt === null ? null : formatStamp(route.lastTestAt);
  if (route.lastTestOutcome === "FAILED") {
    return (
      <div className="flex flex-col gap-1">
        <p className="text-danger-ink text-sm">
          {failureSentence(route.lastTestDetail)}
        </p>
        {stamp !== null && (
          <span className="text-muted-foreground text-xs">
            {`Last tested ${stamp}`}
          </span>
        )}
      </div>
    );
  }
  if (route.lastTestOutcome === "PASSED" && stamp !== null) {
    return (
      <p className="text-muted-foreground text-sm">{`Sign-in proved ${stamp}`}</p>
    );
  }
  return null;
}

interface RouteSignInProps {
  /** The connection the route belongs to, which is what a ticket is minted against. */
  connection: SsoConnection;
  route: ConnectionRoute;
  /**
   * Whether minting a link is offered, which is a write. Refresh is not, and is drawn either way:
   * reading a stale verdict asks nothing of the realm, and the administrator waiting on an answer
   * is often not the one who minted the link.
   */
  canMint: boolean;
}

/**
 * The control that proves one route, and the ticket it mints.
 *
 * Owns its own mint through `useTestLink`, per route: the ticket names one alias and lives no
 * longer than the panel showing it, so lifting it to whatever draws the list would put a per-row
 * fact on a component that draws every row.
 *
 * Refresh sits beside the test because the verdict is written by whoever opened the link, in a
 * browser this page cannot hear from, and nothing here polls or refetches on focus. Without it the
 * only way to learn how a test went is reloading the page. It reads the whole connection, so it
 * brings every route on screen up to date at once.
 *
 * Its own module because two surfaces run it and only one of them may at a time: the walk proves
 * sign-ins on its Test sign-in step, the live summary on its domain rows. Sharing the component is
 * what lets `testsHere` decide which, instead of two near-identical blocks drifting apart.
 */
export function RouteSignIn({
  connection,
  route,
  canMint,
}: Readonly<RouteSignInProps>) {
  const { ticket, error, isPending, createLink } = useTestLink(
    connection.id,
    route.keycloakIdpAlias,
  );
  const { refresh, isRefreshing } = useRefreshSsoConnection(connection.id);

  return (
    <>
      <ErrorLine message={error} />
      {ticket !== null && (
        <TestLinkPanel
          connection={connection}
          ticket={ticket}
          alias={route.keycloakIdpAlias}
        />
      )}
      <div className="flex items-center gap-2">
        {canMint && (
          <Button
            variant="secondary"
            size="sm"
            onPress={createLink}
            isDisabled={isPending}
          >
            {route.lastTestOutcome === "PASSED" ? "Test again" : "Test sign-in"}
          </Button>
        )}
        <VerdictRefresh isBusy={isRefreshing} onPress={refresh} />
      </div>
    </>
  );
}
