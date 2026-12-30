import { useState } from "react";

import {
  useClaimEmailDomain,
  useRevokeEmailDomainClaim,
} from "@/cloud/features/sso/api/use-email-domain-claims";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { validateEmailDomain } from "@/cloud/features/sso/domain/email-domain";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";

/**
 * The three write controls a claimed domain needs.
 *
 * Their own module because {@link import("@/cloud/features/sso/ui/steps/DomainsBlock").DomainsBlock}
 * is a chooser, not a form: with these inlined it crossed the 300-line cap, and a block that owns
 * a text field, a confirmation dialog and a list reads as three things at once.
 */
export function AddDomainForm() {
  const claim = useClaimEmailDomain();
  const [domain, setDomain] = useState("");
  const [error, setError] = useState<string | null>(null);

  function add() {
    const hint = validateEmailDomain(domain);
    if (hint !== null) {
      setError(hint);
      return;
    }
    setError(null);
    claim.mutate(domain.trim(), {
      onSuccess: () => setDomain(""),
      onError: (e) => setError(messageOf(e, "The domain could not be added.")),
    });
  }

  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-end gap-2">
        <TextInput
          label="Domain"
          value={domain}
          onChange={setDomain}
          placeholder="acme.example"
          maxLength={253}
          className="flex-1"
        />
        <Button onPress={add} isDisabled={claim.isPending}>
          Add domain
        </Button>
      </div>
      <ErrorLine message={error} />
    </div>
  );
}

interface RemoveDomainDialogProps {
  claim: EmailDomainClaim | null;
  /**
   * Whether the connection being walked declares this domain, in which case removing it has to
   * take the declaration off too.
   *
   * Required, and deliberately not defaulted, for the reason `DomainRow`'s own flags are: the
   * default that reads best, false, is the one that reintroduces the bug. Revoking the claim
   * alone leaves the domain declared, `withDeclaredButUnclaimed` redraws it as an unproved row,
   * and nothing on that row can take it off - so the domain is stuck on the connection, holding
   * the base alias, and every later domain derives an alias no provider exists under.
   */
  declaredHere: boolean;
  /** Takes the domain off the connection. Callback-shaped rather than awaited, so the dialog
   *  reports one failure in one place whichever of the two writes produced it. */
  onUndeclare: (
    domain: string,
    handlers: { onSuccess: () => void; onError: (error: unknown) => void },
  ) => void;
  onOpenChange: (open: boolean) => void;
}

/** Owns the removal and its failure: the step behind a modal is inert to assistive technology,
 *  so an error reported out there is an error nobody is told about. */
export function RemoveDomainDialog({
  claim,
  declaredHere,
  onUndeclare,
  onOpenChange,
}: Readonly<RemoveDomainDialogProps>) {
  const revoke = useRevokeEmailDomainClaim();
  const [error, setError] = useState<string | null>(null);

  /**
   * The declaration goes first, and the order is the design rather than a preference. A failure
   * while withdrawing leaves both halves intact and the row exactly as it was; revoking first
   * and then failing would give up the proof and strand the declaration, which is the
   * unremovable state this dialog exists to stop producing.
   *
   * The claim is revoked afterwards whatever the row is, including one nothing ever claimed: the
   * delete matches by organization and domain, so it removes nothing and answers the same way,
   * and branching on the synthetic row's empty record name would tie this to how that row
   * happens to be built.
   */
  function remove(close: () => void) {
    if (claim === null) return;
    setError(null);
    const domain = claim.domain;
    const fail = (e: unknown) =>
      setError(messageOf(e, "The domain could not be removed."));
    const giveUpTheClaim = () =>
      revoke.mutate(domain, { onSuccess: close, onError: fail });

    if (declaredHere) {
      onUndeclare(domain, { onSuccess: giveUpTheClaim, onError: fail });
      return;
    }
    giveUpTheClaim();
  }

  return (
    <Dialog
      isOpen={claim !== null}
      onOpenChange={onOpenChange}
      title={claim !== null ? `Remove “${claim.domain}”?` : "Remove"}
      role="alertdialog"
    >
      {({ close }) => (
        <div className="flex flex-col gap-4">
          <p className="text-muted-foreground text-sm">
            Removing gives up the proof and takes the domain off this
            connection.
          </p>
          <ErrorLine message={error} />
          <DialogFooter>
            <Button variant="ghost" onPress={close}>
              Cancel
            </Button>
            <Button
              variant="danger"
              isDisabled={revoke.isPending}
              onPress={() => remove(close)}
            >
              Remove
            </Button>
          </DialogFooter>
        </div>
      )}
    </Dialog>
  );
}

interface RoutingActionProps {
  domain: string;
  isProved: boolean;
  declaredHere: boolean;
  /**
   * Whether this connection can take on another domain at all.
   *
   * False only for an OIDC connection that already declares one: its second registration would have
   * to be copied from the first, and Keycloak will not read the stored client secret back to copy.
   * An action offered where the answer is always a refusal is worse than no action, and the absence
   * is explained beside the list rather than left for the reader to work out.
   */
  canTakeAnother: boolean;
  isBusy: boolean;
  onDeclare: ((domain: string) => void) | undefined;
  onWithdraw: ((domain: string) => void) | undefined;
}

/**
 * The declaration, which is the only half of routing a connection owns.
 *
 * Offered on a proved domain alone. Declaring an unproved one changes nothing an administrator can
 * see - the write is accepted and the domain still routes nobody, because Keycloak is only ever
 * told about proved names - so an action there would read as a failure of the product.
 */
export function RoutingAction({
  domain,
  isProved,
  declaredHere,
  canTakeAnother,
  isBusy,
  onDeclare,
  onWithdraw,
}: Readonly<RoutingActionProps>) {
  if (!isProved) {
    return null;
  }
  if (declaredHere) {
    return onWithdraw === undefined ? null : (
      <Button
        variant="ghost"
        isDisabled={isBusy}
        onPress={() => onWithdraw(domain)}
      >
        Stop routing here
      </Button>
    );
  }
  if (!canTakeAnother || onDeclare === undefined) {
    return null;
  }
  return (
    <Button
      variant="secondary"
      isDisabled={isBusy}
      onPress={() => onDeclare(domain)}
    >
      Route through this connection
    </Button>
  );
}
