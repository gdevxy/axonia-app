import { useState } from "react";

import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import { useDeclareSuccession } from "@/cloud/features/sso/api/use-succession";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { hasUnroutedDomain } from "@/cloud/features/sso/domain/declared-domains";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { endOfDayUtc } from "@/cloud/features/sso/domain/succession-window";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button } from "@/components/ui/Button";
import { DatePicker } from "@/components/ui/DatePicker";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { Select } from "@/components/ui/Select";
import { failedToLoad, stillLoading } from "@/lib/failed-to-load";
import { todayIso } from "@/lib/today-iso";
import { useAnsweredAfterFailing } from "@/lib/use-answered-after-failing";

const NO_PREDECESSOR = "No other connection is available to succeed.";

const REWRITES_INTRO =
  "For each domain sign-in arrives on, name the domain those addresses came from.";

/** Both sides list only routed domains, because `SuccessionService.validRewrites` refuses the rest. */
const A_LAPSED_DOMAIN_CANNOT_BE_REWRITTEN =
  "A domain that has stopped routing is not listed, and cannot be rewritten until it is proved again.";

/** The option standing for a domain nobody rewrote. Absent from the body rather than sent empty. */
const UNCHANGED = "";

const DECLARE_FAILED = "The succession could not be declared.";

interface RewriteRowsProps {
  domains: readonly string[];
  predecessorDomains: readonly string[];
  /** Whether either connection declares a domain it is not routing. */
  someDomainHasLapsed: boolean;
  rewrites: Record<string, string>;
  onChange: (domain: string, succeeded: string) => void;
}

function RewriteRows({
  domains,
  predecessorDomains,
  someDomainHasLapsed,
  rewrites,
  onChange,
}: Readonly<RewriteRowsProps>) {
  const options = [
    { id: UNCHANGED, label: "Unchanged" },
    ...predecessorDomains.map((domain) => ({ id: domain, label: domain })),
  ];
  return (
    <div className="flex flex-col gap-3">
      <p className="text-muted-foreground text-sm">{REWRITES_INTRO}</p>
      {someDomainHasLapsed && (
        <p className="text-muted-foreground text-sm">
          {A_LAPSED_DOMAIN_CANNOT_BE_REWRITTEN}
        </p>
      )}
      {domains.map((domain) => (
        <Select
          key={domain}
          label={`Addresses on ${domain} came from`}
          value={rewrites[domain] ?? UNCHANGED}
          options={options}
          onChange={(succeeded) => onChange(domain, succeeded)}
        />
      ))}
    </div>
  );
}

/** This connection is not among the candidates: a connection may not succeed itself. */
export function SuccessionForm({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const connections = useSsoConnections();
  const connectionsFailed = failedToLoad(connections);
  const connectionsRecovered = useAnsweredAfterFailing(connectionsFailed);
  const declare = useDeclareSuccession();
  const [predecessorId, setPredecessorId] = useState<number | null>(null);
  const [closesOn, setClosesOn] = useState("");
  const [rewrites, setRewrites] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const candidates = (connections.data ?? []).filter(
    (candidate) => candidate.id !== connection.id,
  );
  const predecessor =
    candidates.find((candidate) => candidate.id === predecessorId) ?? null;

  function submit() {
    if (predecessorId === null) {
      return;
    }
    setError(null);
    declare.mutate(
      {
        id: connection.id,
        body: {
          predecessorConnectionId: predecessorId,
          closesAt: endOfDayUtc(closesOn),
          rewrites: Object.fromEntries(
            Object.entries(rewrites).filter(([, to]) => to !== UNCHANGED),
          ),
        },
      },
      { onError: (e) => setError(messageOf(e, DECLARE_FAILED)) },
    );
  }

  if (connectionsFailed) {
    return (
      <LoadFailed
        inline
        message="Could not load the connections."
        query={connections}
      />
    );
  }

  // One line rather than the form: the read decides between the form and the line saying no
  // predecessor exists, so a form drawn early could be swapped away under a date already picked.
  if (stillLoading(connections)) {
    return (
      <p className="text-muted-foreground text-sm">Loading the connections…</p>
    );
  }

  if (candidates.length === 0) {
    return <p className="text-muted-foreground text-sm">{NO_PREDECESSOR}</p>;
  }

  return (
    // Capped: a date and a connection name are short, and the action row rides inside the cap.
    <div className="flex flex-col gap-4 sm:max-w-xl">
      <Select
        label="Predecessor connection"
        value={predecessorId}
        options={candidates.map((candidate) => ({
          id: candidate.id,
          label: candidate.displayName,
        }))}
        onChange={(id) => {
          setPredecessorId(id);
          setRewrites({});
        }}
        placeholder="Pick a connection"
        takesFocus={connectionsRecovered}
      />
      <DatePicker
        label="Window closes on"
        value={closesOn}
        onChange={setClosesOn}
        isRequired
        minValue={todayIso()}
      />
      {predecessor !== null && (
        <RewriteRows
          domains={connection.routedDomains}
          predecessorDomains={predecessor.routedDomains}
          someDomainHasLapsed={
            hasUnroutedDomain(
              connection.emailDomains,
              connection.routedDomains,
            ) ||
            hasUnroutedDomain(
              predecessor.emailDomains,
              predecessor.routedDomains,
            )
          }
          rewrites={rewrites}
          onChange={(domain, succeeded) =>
            setRewrites((current) => ({ ...current, [domain]: succeeded }))
          }
        />
      )}
      <ErrorLine message={error} />
      <DialogFooter>
        <Button
          onPress={submit}
          isDisabled={
            predecessorId === null || closesOn === "" || declare.isPending
          }
        >
          Declare
        </Button>
      </DialogFooter>
    </div>
  );
}
