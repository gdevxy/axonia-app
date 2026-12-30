import { RefreshCw } from "lucide-react";

import { useCheckGraphConsent } from "@/cloud/features/sso/api/use-sso-mutations";
import { graphConsentView } from "@/cloud/features/sso/domain/graph-consent";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { buttonClass } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import { StatusChip } from "@/components/ui/StatusChip";
import { cn } from "@/lib/cn";
import { useNow } from "@/lib/use-wake-at";

/** A divider inside the card of a connection row, which is where this started. */
const ROW_STRIP_CLASS = "border-border border-t px-4 py-3";

interface GraphConsentStripProps {
  connection: SsoConnection;
  canWrite: boolean;
  /** The container's own look, for a caller that frames it rather than appending it to a card. */
  className?: string;
}

export function GraphConsentStrip({
  connection,
  canWrite,
  className = ROW_STRIP_CLASS,
}: Readonly<GraphConsentStripProps>) {
  const checkMutation = useCheckGraphConsent();
  const view = graphConsentView(connection, useNow());
  if (view === null) return null;

  const showsAction =
    canWrite && view.showsGrantAction && connection.graphConsentUrl !== null;

  return (
    // Wrapping, so a phone drops the actions to their own line instead of squeezing the sentence
    // between the chip and two buttons.
    <div className={cn("flex flex-wrap items-center gap-3", className)}>
      <StatusChip tone={view.tone} label={view.label} />
      {view.message !== null && (
        <p className="text-muted-foreground min-w-0 flex-1 basis-48 text-sm">
          {view.message}
        </p>
      )}
      {view.message === null && <div className="flex-1" />}
      {canWrite && (
        <IconButton
          label={`Check Graph consent for ${connection.displayName}`}
          onPress={() => checkMutation.mutate(connection.id)}
        >
          <RefreshCw />
        </IconButton>
      )}
      {showsAction && (
        <a
          href={connection.graphConsentUrl ?? undefined}
          target="_blank"
          rel="noopener noreferrer"
          aria-label={`Grant consent for ${connection.displayName}`}
          className={buttonClass("primary", "sm")}
        >
          Grant consent
        </a>
      )}
    </div>
  );
}
