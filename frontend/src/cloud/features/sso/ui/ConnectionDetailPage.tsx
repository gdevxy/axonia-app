import { ArrowLeft, Check } from "lucide-react";
import { Link, useParams } from "react-router-dom";

import { useSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import { readinessView } from "@/cloud/features/sso/domain/connection-readiness";
import type { ConnectionStepView } from "@/cloud/features/sso/domain/connection-steps";
import {
  resumeStepId,
  stepStates,
} from "@/cloud/features/sso/domain/connection-steps";
import {
  labelNamesProtocol,
  providerLabel,
} from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ConnectionSummary } from "@/cloud/features/sso/ui/ConnectionSummary";
import { ConnectionWalk } from "@/cloud/features/sso/ui/ConnectionWalk";
import { DeleteConnectionAction } from "@/cloud/features/sso/ui/DeleteConnectionAction";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { StatusChip } from "@/components/ui/StatusChip";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { RequirePermission } from "@/features/admin/ui/RequirePermission";
import { failedToLoad } from "@/lib/failed-to-load";

const BACK_LABEL = "Company login";

/**
 * The whole thesis of this page, in one predicate.
 *
 * Two inputs, and deliberately no third. `readiness` is the backend's own verdict over the facts
 * it checked; `stepStates` is what the same facts say step by step. A summary needs both to
 * agree, so nothing here consults which tab was opened or how complete a form looks - a walk that
 * graduated on form completeness would be back to ticking boxes an administrator filled in rather
 * than facts axonia proved.
 *
 * The `resumeStepId` half is also what pulls the walk back: a live connection whose issuer check
 * later fails has a step to resume again, and this returns false the moment it does.
 */
function isGraduated(
  connection: SsoConnection,
  steps: readonly ConnectionStepView[],
): boolean {
  return (
    connection.readiness !== "NOT_REACHABLE" &&
    resumeStepId(steps) === undefined
  );
}

/**
 * The provider and, when its name does not already say so, the protocol.
 *
 * The header is the one place on this page that names the connection without also being a step,
 * and an administrator arriving from the list needs the same two facts the list now carries. The
 * Provider step states both separately and is left alone.
 */
function connectionKindLine(connection: SsoConnection): string {
  const label = providerLabel(connection.provider, connection.protocol);
  return labelNamesProtocol(connection.provider)
    ? label
    : `${label}, ${connection.protocol}`;
}

function ConnectionBody({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const view = readinessView(connection);
  const steps = stepStates(connection);
  const { can } = usePermissions();

  return (
    <>
      <PageHeader
        title={connection.displayName}
        description={connectionKindLine(connection)}
        action={
          <div className="flex flex-col items-start gap-2 sm:items-end">
            <div className="flex flex-wrap items-center gap-3 sm:justify-end">
              {/* Before the readiness chip, not after: the pair is read left to right, and the
                  state it appears in is the one whose own label names only what is missing. */}
              {view.companion !== null && (
                <StatusChip
                  tone={view.companion.tone}
                  label={view.companion.label}
                  icon={<Check size={12} aria-hidden />}
                />
              )}
              <StatusChip tone={view.tone} label={view.label} />
              {can("sso:write") && (
                <DeleteConnectionAction connection={connection} />
              )}
            </div>
            {/* The index says why a connection is not reachable under the same chip; the page with
                the most room to say it was the one saying least. */}
            {view.detail !== null && (
              <p className="text-danger-ink text-sm sm:text-right">
                {view.detail}
              </p>
            )}
          </div>
        }
      />
      {isGraduated(connection, steps) ? (
        <ConnectionSummary connection={connection} />
      ) : (
        <ConnectionWalk connection={connection} steps={steps} />
      )}
    </>
  );
}

function ConnectionDetailPageContent() {
  const { connectionId } = useParams();
  const connectionQuery = useSsoConnection(Number(connectionId));
  const { data: connection, isPending } = connectionQuery;
  const failed = failedToLoad(connectionQuery);

  return (
    <div className="flex flex-col gap-6">
      <Link
        to=".."
        relative="path"
        className="text-muted-foreground hover:text-foreground flex items-center gap-2 self-start text-sm font-semibold"
      >
        <ArrowLeft size={16} aria-hidden />
        {BACK_LABEL}
      </Link>
      {failed && (
        <LoadFailed
          inline
          message="Could not load this connection."
          query={connectionQuery}
        />
      )}
      {!failed && isPending && (
        <p className="text-muted-foreground text-sm">Loading…</p>
      )}
      {/* The key is load-bearing, not a list-diffing habit: every step below owns form state that
          is seeded once, on mount, from the connection it was mounted for - CredentialsStep seeds
          the directory (tenant) ID that way, and MetadataHandback holds a paste and its preview.
          Without it, walking from one connection to another reuses that state under the second
          connection's id, so "Save and check" writes the first connection's directory onto the
          second row. That is a wrong write rather than a display glitch, which is why the remount
          is not negotiable and why a test navigates between two connections to hold it. */}
      {connection !== undefined && (
        <ConnectionBody key={connection.id} connection={connection} />
      )}
    </div>
  );
}

export function ConnectionDetailPage() {
  return (
    <RequirePermission permission="sso:read" title="Company login">
      <ConnectionDetailPageContent />
    </RequirePermission>
  );
}
