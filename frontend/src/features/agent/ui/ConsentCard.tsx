import { type ReactNode, useState } from "react";

import { PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";
import { DialogFooter } from "@/components/ui/DialogFooter";

import { initialScopes } from "../domain/authorization-request";
import type { AgentScopeCode } from "../domain/personal-access-token";
import { ConsentOrganization } from "./ConsentOrganization";
import { ScopeFields } from "./TokenFields";

function Fact({
  label,
  children,
}: Readonly<{ label: string; children: ReactNode }>) {
  return (
    <div className="flex min-h-15 min-w-0 items-center justify-between gap-3 py-1 text-sm">
      <dt className="text-muted-foreground flex-none">{label}</dt>
      <dd className="text-foreground min-w-0 truncate text-right">
        {children}
      </dd>
    </div>
  );
}

interface ConsentCardProps {
  clientName: string;
  clientHost: string;
  requestedScopes: string[];
  actsAs: string;
  returnsTo: string | null;
  isPending: boolean;
  error: string | null;
  onAllow: (scopes: AgentScopeCode[]) => void;
  onDeny: () => void;
}

export function ConsentCard({
  clientName,
  clientHost,
  requestedScopes,
  actsAs,
  returnsTo,
  isPending,
  error,
  onAllow,
  onDeny,
}: Readonly<ConsentCardProps>) {
  const [scopes, setScopes] = useState<AgentScopeCode[]>(() =>
    initialScopes(requestedScopes),
  );
  return (
    <div className="flex w-full flex-col gap-6">
      <div className="flex flex-col gap-3">
        <PreviewTitle>Connect {clientName}</PreviewTitle>
        <p className="text-muted-foreground font-mono text-sm wrap-anywhere">
          {clientHost}
        </p>
      </div>
      <dl className="border-border divide-border flex flex-col divide-y border-y">
        <Fact label="Acts as">{actsAs}</Fact>
        <Fact label="Organization">
          <ConsentOrganization />
        </Fact>
        {returnsTo !== null && <Fact label="Returns to">{returnsTo}</Fact>}
      </dl>
      <div className="flex flex-col gap-4">
        <ScopeFields scopes={scopes} onScopesChange={setScopes} />
      </div>
      {error !== null && (
        <p role="alert" className="text-danger-ink text-sm">
          {error}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onDeny} isDisabled={isPending}>
          Deny
        </Button>
        <Button
          onPress={() => onAllow(scopes)}
          isDisabled={scopes.length === 0}
          isPending={isPending}
        >
          Allow
        </Button>
      </DialogFooter>
    </div>
  );
}
