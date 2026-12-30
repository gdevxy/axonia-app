import type { ReactNode } from "react";
import { useState } from "react";

import { useVerifySsoConnection } from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { providerLabel } from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import { ConnectionName } from "@/cloud/features/sso/ui/ConnectionName";
import { IdpMark } from "@/cloud/features/sso/ui/IdpMark";
import {
  StepVerdict,
  VerdictRefresh,
} from "@/cloud/features/sso/ui/steps/StepVerdict";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";
import type { StatusTone } from "@/components/ui/StatusChip";
import { usePermissions } from "@/features/admin/api/use-permissions";

type Health = SsoConnection["health"];

interface HealthView {
  tone: StatusTone;
  label: string;
  detail?: string;
}

/**
 * Broker consistency, named as what it compares.
 *
 * This is the check that used to carry the word "Verified" on the old page, where it read as an
 * assurance about authentication and was nothing of the kind: a connection whose identity provider
 * does not exist passes it forever. It keeps its place here, under Provider, because comparing the
 * broker against the spec is genuinely useful when the spec is what just changed.
 *
 * The green state used to carry "Says nothing about whether anybody can sign in." That sentence
 * was written while this chip was the only status on the page and had to be caged so it could not
 * be read as the missing one. It is not the only status any more - the page header carries the
 * readiness chips and the Test sign-in step carries the verdict a real sign-in produced - so the
 * misreading it defended against is no longer available, and all it does now is argue with a claim
 * nothing on screen makes. The label says what was compared instead, which is the same guarantee
 * stated rather than disclaimed.
 */
const HEALTH_VIEW: Record<Health, HealthView> = {
  HEALTHY: { tone: "success", label: "Broker in sync" },
  UNHEALTHY: {
    tone: "danger",
    label: "Broker out of sync",
    detail: "Saving the connection again rewrites it.",
  },
  UNKNOWN: { tone: "neutral", label: "Not checked yet" },
};

interface FactProps {
  term: string;
  value: string;
  /** Drawn ahead of the value. Decoration: the value already says what it marks. */
  mark?: ReactNode;
}

function Fact({ term, value, mark }: Readonly<FactProps>) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-muted-foreground text-sm">{term}</dt>
      <dd className="text-foreground flex items-center gap-1.5 text-sm">
        {mark}
        {value}
      </dd>
    </div>
  );
}

interface ProviderStepProps {
  connection: SsoConnection;
  onContinue?: (() => void) | undefined;
}

/**
 * The first step, and the only one whose fact is settled by the connection existing at all: a
 * catalogue entry was chosen when it was created. So the step states what was chosen and gives
 * the broker consistency check the home the readiness rewrite left it without.
 *
 * No back action, deliberately. There is nowhere to retreat to from step one.
 */
export function ProviderStep({
  connection,
  onContinue,
}: Readonly<ProviderStepProps>) {
  const { can } = usePermissions();
  const verify = useVerifySsoConnection();
  const [error, setError] = useState<string | null>(null);

  const view = HEALTH_VIEW[connection.health];

  function recheck() {
    setError(null);
    verify.mutate(connection.id, {
      onError: (e) =>
        setError(messageOf(e, "The broker check could not be run.")),
    });
  }

  return (
    <WizardStep title="Provider" onContinue={onContinue}>
      <ConnectionName connection={connection} />
      <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Fact
          term="Provider"
          value={providerLabel(connection.provider, connection.protocol)}
          mark={
            <IdpMark
              provider={connection.provider}
              className="size-4 shrink-0"
            />
          }
        />
        <Fact term="Protocol" value={connection.protocol} />
        {connection.aadTenantId !== null && (
          <Fact term="Directory (tenant) ID" value={connection.aadTenantId} />
        )}
      </dl>
      <StepVerdict
        tone={view.tone}
        label={view.label}
        detail={view.detail}
        stampedAt={connection.healthCheckedAt}
        diagnostic={connection.healthDetail}
        // Gated on sso:write, unlike the sign-in test's, because this one is a write: `verify`
        // re-runs the comparison and rewrites health, healthCheckedAt and healthDetail, and the
        // backend calls `gate.requireWrite()` before it does.
        action={
          can("sso:write") ? (
            <VerdictRefresh isBusy={verify.isPending} onPress={recheck} />
          ) : undefined
        }
      />
      <ErrorLine message={error} />
    </WizardStep>
  );
}
