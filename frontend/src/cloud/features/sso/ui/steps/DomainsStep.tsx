import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { DomainsBlock } from "@/cloud/features/sso/ui/steps/DomainsBlock";
import { WizardStep } from "@/cloud/features/sso/ui/WizardStep";

const WHAT_A_DOMAIN_DOES =
  "A domain has to be proved before sign-in can be routed to it.";

interface DomainsStepProps {
  connection: SsoConnection;
  onBack?: (() => void) | undefined;
  onContinue?: (() => void) | undefined;
}

/**
 * The fourth step, and the one the sign-in test rests on: which email domains this connection
 * answers for.
 *
 * It spent a slice as the lower block of the Connect card, on the ground that every domain after
 * the first is one more address the identity provider has to be told. That ground is served by the
 * reply URL staying on the domain's own row, where the address and its proof are read together.
 * What it could not serve was the order: a test cannot pass before a domain routes, so a walk that
 * asked for the test one step after the handover ended with a disabled Finish and a sentence
 * pointing back at the card before it.
 *
 * `testsHere` is false, and that is the second half of the same tidy-up. The walk proves sign-ins
 * on the step after this one, one row per route; offering the same button here as well would put
 * one fact under two controls in the same walk, which is what the connection-level test link and
 * the per-row test link already were.
 */
export function DomainsStep({
  connection,
  onBack,
  onContinue,
}: Readonly<DomainsStepProps>) {
  return (
    <WizardStep
      title="Domains"
      description={WHAT_A_DOMAIN_DOES}
      onBack={onBack}
      onContinue={onContinue}
    >
      <DomainsBlock connection={connection} testsHere={false} />
    </WizardStep>
  );
}
