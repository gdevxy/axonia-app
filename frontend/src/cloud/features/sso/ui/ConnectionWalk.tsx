import { useState } from "react";
import { useNavigate } from "react-router-dom";

import {
  failureSentence,
  readinessView,
} from "@/cloud/features/sso/domain/connection-readiness";
import type {
  ConnectionStepView,
  StepId,
} from "@/cloud/features/sso/domain/connection-steps";
import {
  firstFailedStepId,
  resumeStepId,
} from "@/cloud/features/sso/domain/connection-steps";
import { issuerVerdictView } from "@/cloud/features/sso/domain/issuer-verdict";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ConnectionStepRail } from "@/cloud/features/sso/ui/ConnectionStepRail";
import { ConnectStep } from "@/cloud/features/sso/ui/steps/ConnectStep";
import { CredentialsStep } from "@/cloud/features/sso/ui/steps/CredentialsStep";
import { DomainsStep } from "@/cloud/features/sso/ui/steps/DomainsStep";
import { ProviderStep } from "@/cloud/features/sso/ui/steps/ProviderStep";
import { TestStep } from "@/cloud/features/sso/ui/steps/TestStep";
import { Button } from "@/components/ui/Button";

/**
 * What a walk with no position says instead of opening on a step it was not sent to.
 *
 * The rail already declines to mark anything here, and inventing a position for the body would
 * put a step on screen with nothing above it agreeing that is where the walk stands.
 */
const NO_STEP_OUTSTANDING =
  "Every step is done. Choose one above to review it.";

const CREDENTIALS_FAILED = "The credentials check did not pass.";

function stepLabel(steps: readonly ConnectionStepView[], id: StepId): string {
  return steps.find((candidate) => candidate.id === id)?.label ?? id;
}

/**
 * The failing step's own sentence, from the domain module that owns it.
 *
 * Only two steps can fail: the issuer check and the sign-in test. Each already has one place
 * that turns its stored fact into words, and this reads from that place rather than writing a
 * third sentence. What it must never render is `lastTestDetail`, which is a bounded reason code
 * the backend deliberately keeps free of the identity provider's own prose.
 */
function failureSentenceFor(id: StepId, connection: SsoConnection): string {
  if (id === "credentials") {
    // Only ever reached for a step that failed, and both failing verdicts carry a sentence. The
    // fallback exists because the type allows one that does not, not because one can arrive here.
    return issuerVerdictView(connection).detail ?? CREDENTIALS_FAILED;
  }
  return (
    readinessView(connection).detail ??
    failureSentence(connection.lastTestDetail)
  );
}

interface FailureNoticeProps {
  connection: SsoConnection;
  steps: readonly ConnectionStepView[];
  step: StepId;
  onResume: () => void;
}

/**
 * What a regression says on arrival: the real reason, and the way back into it.
 *
 * It sits above the rail rather than inside the step because a connection that was live and
 * stopped being live is the whole page's news, and an administrator who came back to add a
 * domain needs to be told before they start typing that something else broke.
 */
function FailureNotice({
  connection,
  steps,
  step,
  onResume,
}: Readonly<FailureNoticeProps>) {
  return (
    <div
      role="alert"
      className="bg-danger/10 flex flex-col gap-3 rounded-lg p-5 sm:flex-row sm:items-center sm:justify-between"
    >
      <p className="text-foreground text-sm">
        {failureSentenceFor(step, connection)}
      </p>
      <Button variant="secondary" size="sm" onPress={onResume}>
        {`Resume at ${stepLabel(steps, step)}`}
      </Button>
    </div>
  );
}

interface StepBodyProps {
  id: StepId;
  connection: SsoConnection;
  onBack: () => void;
  onContinue: () => void;
}

function StepBody({
  id,
  connection,
  onBack,
  onContinue,
}: Readonly<StepBodyProps>) {
  switch (id) {
    case "provider":
      return <ProviderStep connection={connection} onContinue={onContinue} />;
    case "credentials":
      return (
        <CredentialsStep
          connection={connection}
          onBack={onBack}
          onContinue={onContinue}
        />
      );
    case "connect":
      return (
        <ConnectStep
          connection={connection}
          onBack={onBack}
          onContinue={onContinue}
        />
      );
    case "domains":
      return (
        <DomainsStep
          connection={connection}
          onBack={onBack}
          onContinue={onContinue}
        />
      );
    case "test":
      return (
        <TestStep
          connection={connection}
          onBack={onBack}
          onContinue={onContinue}
        />
      );
  }
}

interface ConnectionWalkProps {
  connection: SsoConnection;
  steps: readonly ConnectionStepView[];
}

/**
 * The mode a connection is in until it is live: one step at a time, with the rail above it.
 *
 * Where the walk opens is `resumeStepId`'s answer and nothing else, so an administrator returning
 * to an unfinished connection lands on the thing that is actually outstanding rather than on step
 * one. Where it goes next is theirs: the position is local state, because a refetch that moved a
 * step's fact must not move somebody who is in the middle of reading another one.
 */
export function ConnectionWalk({
  connection,
  steps,
}: Readonly<ConnectionWalkProps>) {
  const navigate = useNavigate();
  // Where the walk is, and what failed, are two questions: an open step earlier in the order
  // stops `resumeStepId` before it ever reaches a later failure, and a failure nothing reported
  // would leave a two-word chip as the only trace of it on the whole page.
  const [selected, setSelected] = useState<StepId | undefined>(
    resumeStepId(steps),
  );
  const failed = firstFailedStepId(steps);

  const index = steps.findIndex((step) => step.id === selected);

  // Off either end of the walk is the list the connection came from. Step one has no Back at all,
  // so the only edge an administrator can actually reach this way is finishing the last step.
  function go(offset: number) {
    const step = steps[index + offset];
    if (step === undefined) {
      void navigate("..", { relative: "path" });
      return;
    }
    setSelected(step.id);
  }

  return (
    <div className="flex flex-col gap-8">
      {failed !== undefined && (
        <FailureNotice
          connection={connection}
          steps={steps}
          step={failed}
          onResume={() => {
            setSelected(failed);
          }}
        />
      )}
      <ConnectionStepRail
        steps={steps}
        viewing={selected}
        onSelect={setSelected}
      />
      {selected === undefined ? (
        <p className="text-muted-foreground text-sm">{NO_STEP_OUTSTANDING}</p>
      ) : (
        <StepBody
          id={selected}
          connection={connection}
          onBack={() => {
            go(-1);
          }}
          onContinue={() => {
            go(1);
          }}
        />
      )}
    </div>
  );
}
