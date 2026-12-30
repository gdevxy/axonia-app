import { useState } from "react";

import { useCloseSuccession } from "@/cloud/features/sso/api/use-succession";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import type { ConnectionSuccession } from "@/cloud/features/sso/domain/connection-succession";
import { hasUnroutedDomain } from "@/cloud/features/sso/domain/declared-domains";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import {
  residualIsStillRunning,
  windowDay,
} from "@/cloud/features/sso/domain/succession-window";
import { SuccessionForm } from "@/cloud/features/sso/ui/SuccessionForm";
import { SuccessionMatchList } from "@/cloud/features/sso/ui/SuccessionMatchList";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import { ConfirmActionDialog } from "@/components/patterns/ConfirmActionDialog";
import { Button } from "@/components/ui/Button";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { useNow } from "@/lib/use-wake-at";

const WHAT_IT_IS =
  "Recognises arrivals here as members who used to arrive through another connection.";

const NEEDS_NO_SUCCESSION =
  "Only needed where the email domains changed too. Otherwise members confirm the account once at the new provider.";

const PREDECESSOR_GONE =
  "Predecessor connection deleted. Nothing is being matched.";

const CLOSE_CONSEQUENCE =
  "Address matching stops now. Members already matched keep their accounts.";

const DECLARE_AGAIN = "Declare a succession";

const CLOSE_FAILED = "The succession could not be closed.";

/** Stamped from the service clock, so it reads in the reader's zone, unlike `windowDay`. */
function stampDay(iso: string): string {
  const at = new Date(iso);
  if (Number.isNaN(at.getTime())) {
    return iso;
  }
  return new Intl.DateTimeFormat("en-GB", { dateStyle: "long" }).format(at);
}

function openSentence(succession: ConnectionSuccession): string {
  return succession.closesAt === null
    ? "Open."
    : `Open until ${windowDay(succession.closesAt)}.`;
}

/**
 * Nothing sweeps a lapsed window, so "Closed" would state something nobody did. The gone case takes
 * no date: its `closesAt` can still be in the future.
 */
function endedSentence(succession: ConnectionSuccession): string {
  if (succession.closedAt !== null) {
    return `Closed on ${stampDay(succession.closedAt)}.`;
  }
  if (predecessorIsGone(succession)) {
    return "Stopped.";
  }
  return succession.closesAt === null
    ? "Closed."
    : `Lapsed on ${windowDay(succession.closesAt)}.`;
}

/**
 * `SuccessionService.close` re-provisions only the domains this connection currently routes, so a
 * domain whose proof has lapsed keeps its succession keys until the window's original end.
 */
function leavesALapsedDomain(until: string): string {
  return `A domain that has stopped routing goes on matching until ${until}. Proving it again clears it sooner.`;
}

function untilOf(succession: ConnectionSuccession | null): string {
  const closesAt = succession?.closesAt ?? null;
  const end = "the window's original end";
  return closesAt === null ? end : `${windowDay(closesAt)}, ${end}`;
}

function closeConsequence(connection: SsoConnection): string {
  if (!hasUnroutedDomain(connection.emailDomains, connection.routedDomains)) {
    return CLOSE_CONSEQUENCE;
  }
  return `${CLOSE_CONSEQUENCE} ${leavesALapsedDomain(untilOf(connection.succession))}`;
}

/** Closing nulls the id as well as the name, so the pair tells a deleted predecessor from a closed one. */
function predecessorIsGone(succession: ConnectionSuccession): boolean {
  return (
    succession.predecessorConnectionId !== null &&
    succession.predecessorDisplayName === null
  );
}

function CloseAction({ connection }: Readonly<{ connection: SsoConnection }>) {
  const close = useCloseSuccession();
  const [isConfirming, setIsConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);

  return (
    <>
      <Button
        variant="secondary"
        size="sm"
        onPress={() => {
          setError(null);
          setIsConfirming(true);
        }}
      >
        Close now
      </Button>
      <ConfirmActionDialog
        isOpen={isConfirming}
        title="Close this succession?"
        body={closeConsequence(connection)}
        error={error}
        confirmLabel="Close"
        isPending={close.isPending}
        onCancel={() => setIsConfirming(false)}
        onConfirm={() =>
          close.mutate(connection.id, {
            onSuccess: () => setIsConfirming(false),
            onError: (e) => setError(messageOf(e, CLOSE_FAILED)),
          })
        }
      />
    </>
  );
}

interface DeclaredBodyProps {
  connection: SsoConnection;
  succession: ConnectionSuccession;
  canWrite: boolean;
}

function DeclaredBody({
  connection,
  succession,
  canWrite,
}: Readonly<DeclaredBodyProps>) {
  const now = useNow();
  return (
    <div className="flex flex-col gap-3">
      {succession.predecessorDisplayName !== null && (
        <p className="text-muted-foreground text-sm">
          Succeeds {succession.predecessorDisplayName}.
        </p>
      )}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-foreground text-sm font-medium">
          {succession.open
            ? openSentence(succession)
            : endedSentence(succession)}
        </p>
        {/* A lapsed window still names its predecessor, which is what keeps that connection
            undeletable, so the action follows the declaration rather than `open`. */}
        {succession.predecessorConnectionId !== null && canWrite && (
          <CloseAction connection={connection} />
        )}
      </div>
      {predecessorIsGone(succession) && (
        <p className="text-muted-foreground text-sm">{PREDECESSOR_GONE}</p>
      )}
      {residualIsStillRunning(
        succession,
        connection.emailDomains,
        connection.routedDomains,
        now,
      ) && (
        <p className="text-muted-foreground text-sm">
          {leavesALapsedDomain(untilOf(succession))}
        </p>
      )}
      {/* A customer migrates twice: a stopped window is re-declared rather than replaced. */}
      {!succession.open && canWrite && (
        <div className="border-border flex flex-col gap-3 border-t pt-4">
          <h3 className="text-foreground text-sm font-semibold">
            {DECLARE_AGAIN}
          </h3>
          <SuccessionForm connection={connection} />
        </div>
      )}
      <div className="border-border border-t pt-4">
        <SuccessionMatchList
          connectionId={connection.id}
          canWrite={canWrite}
          matchesPurged={succession.matchesPurged}
          matchedCount={succession.matchedCount}
        />
      </div>
    </div>
  );
}

function UndeclaredBody({
  connection,
  canWrite,
}: Readonly<{ connection: SsoConnection; canWrite: boolean }>) {
  return (
    <div className="flex flex-col gap-3">
      <p className="text-muted-foreground text-sm">{WHAT_IT_IS}</p>
      <p className="text-muted-foreground text-sm">{NEEDS_NO_SUCCESSION}</p>
      {canWrite && <SuccessionForm connection={connection} />}
    </div>
  );
}

/**
 * Openness is read off the connection and never re-derived from the end date: the backend answers
 * false for a window whose predecessor is gone and for one naming its own connection, both of which
 * reach Keycloak as no succession at all.
 */
export function ContinuitySection({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const { can } = usePermissions();
  const canWrite = can("sso:write");

  return (
    <WizardStep title="Continuity">
      {connection.succession === null ? (
        <UndeclaredBody connection={connection} canWrite={canWrite} />
      ) : (
        <DeclaredBody
          connection={connection}
          succession={connection.succession}
          canWrite={canWrite}
        />
      )}
    </WizardStep>
  );
}
