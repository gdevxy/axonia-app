import { useMutation } from "@tanstack/react-query";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";

interface MintTestTicketInput {
  id: number;
  /** The route under test: the connection's own alias, or the alias of one of its routed domains. */
  alias: string;
}

/**
 * Authorisation for one brokered sign-in test, captured before the walk rather than after it.
 *
 * Nothing is invalidated on success on purpose: minting a ticket changes no fact the console
 * renders. The connection only moves once the test has actually run, and it runs in a different
 * browser, which is why the ticket exists at all.
 */
export function useMintTestTicket() {
  return useMutation({
    mutationFn: ({ id, alias }: MintTestTicketInput) =>
      httpSsoGateway.mintTestTicket(id, alias),
  });
}
