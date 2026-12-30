import { useState } from "react";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import type { TestTicket } from "@/cloud/features/sso/domain/sso-connection";

/** Why a mint that never reached the backend says nothing about the connection under test. */
const COULD_NOT_MINT = "The test link could not be created.";

interface TestLink {
  /** The minted ticket, and null until one has been asked for on this alias. */
  ticket: TestTicket | null;
  /** Why the mint was refused, and null while nothing has been refused. */
  error: string | null;
  isPending: boolean;
  createLink: () => void;
}

/**
 * One brokered sign-in test, for one alias: the ticket, the refusal, and the ask that mints it.
 *
 * A ticket names exactly one route and lives no longer than the panel showing it, so it is state
 * of whichever component draws that panel - the Test step for the connection's base alias, and a
 * domain row for its own. Both held the same three pieces and the same error sentence, which is a
 * duplication jscpd cannot see at `minTokens: 50` and would let drift: two places that mint the
 * same credential must report the same refusal.
 */
export function useTestLink(connectionId: number, alias: string): TestLink {
  const mint = useMintTestTicket();
  const [ticket, setTicket] = useState<TestTicket | null>(null);
  const [error, setError] = useState<string | null>(null);

  function createLink() {
    setError(null);
    mint.mutate(
      { id: connectionId, alias },
      {
        onSuccess: setTicket,
        onError: (e) => setError(messageOf(e, COULD_NOT_MINT)),
      },
    );
  }

  return { ticket, error, isPending: mint.isPending, createLink };
}
