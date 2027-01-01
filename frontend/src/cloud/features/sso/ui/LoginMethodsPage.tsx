import { useState } from "react";
import { useNavigate } from "react-router-dom";

import { InviteLinksSwitch } from "@/cloud/features/companies/ui/InviteLinksSwitch";
import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import type { ProviderCatalogueEntry } from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ConnectionCataloguePicker } from "@/cloud/features/sso/ui/ConnectionCataloguePicker";
import { ConnectionRow } from "@/cloud/features/sso/ui/ConnectionRow";
import { NewConnectionDialog } from "@/cloud/features/sso/ui/NewConnectionDialog";
import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PageHeader } from "@/components/patterns/PageHeader";
import { Button } from "@/components/ui/Button";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { RequirePermission } from "@/features/admin/ui/RequirePermission";
import { failedToLoad } from "@/lib/failed-to-load";

function ConnectionsList({
  connections,
}: Readonly<{ connections: SsoConnection[] }>) {
  if (connections.length === 0) {
    return (
      <EmptyState
        title="No SSO connections"
        description="Add an SSO connection to let members sign in with their identity provider."
      />
    );
  }
  return (
    <div className="flex flex-col gap-3">
      {connections.map((c) => (
        <ConnectionRow key={c.id} connection={c} />
      ))}
    </div>
  );
}

/**
 * Adding a connection, in the two questions it actually has.
 *
 * Which provider is on the other end comes first and alone, because everything the second dialog
 * asks depends on the answer. The picker is unmounted while it is closed and the entry is dropped
 * on the way out, so reopening never serves the previous attempt's choice.
 */
function useAddConnection() {
  const navigate = useNavigate();
  const [isPicking, setIsPicking] = useState(false);
  const [entry, setEntry] = useState<ProviderCatalogueEntry | null>(null);

  return {
    isPicking,
    entry,
    open: () => setIsPicking(true),
    closePicker: () => setIsPicking(false),
    choose: (chosen: ProviderCatalogueEntry) => {
      setIsPicking(false);
      setEntry(chosen);
    },
    cancel: () => setEntry(null),
    goTo: (connection: SsoConnection) => {
      setEntry(null);
      void navigate(String(connection.id));
    },
  };
}

function LoginMethodsPageContent() {
  const connectionsQuery = useSsoConnections();
  const { data: connections, isPending } = connectionsQuery;
  const failed = failedToLoad(connectionsQuery);
  const { can } = usePermissions();
  const canWrite = can("sso:write");
  const add = useAddConnection();

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Company login"
        action={
          canWrite && connections !== undefined ? (
            <Button onPress={add.open}>Add connection</Button>
          ) : undefined
        }
      />
      {/* A list not read yet, or whose read failed, is not an empty one. Falling through to the
          empty state, or offering to add, would invite a second connection for an Organization
          that already has one, whose domains then collide. */}
      {failed && (
        <LoadFailed
          inline
          message="Could not load the company login."
          query={connectionsQuery}
        />
      )}
      {!failed && isPending && (
        <p className="text-muted-foreground text-sm">Loading…</p>
      )}
      {connections !== undefined && (
        <ConnectionsList connections={connections} />
      )}
      <InviteLinksSwitch />
      {add.isPicking && (
        <ConnectionCataloguePicker
          isOpen
          onOpenChange={(open) => {
            if (!open) add.closePicker();
          }}
          onSelect={add.choose}
        />
      )}
      {add.entry !== null && (
        <NewConnectionDialog
          entry={add.entry}
          onOpenChange={(open) => {
            if (!open) add.cancel();
          }}
          onCreated={add.goTo}
        />
      )}
    </div>
  );
}

export function LoginMethodsPage() {
  return (
    <RequirePermission permission="sso:read" title="Company login">
      <LoginMethodsPageContent />
    </RequirePermission>
  );
}
