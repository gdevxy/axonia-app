import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import type { DeclareSuccessionBody } from "@/cloud/features/sso/domain/connection-succession";

const gateway = httpSsoGateway;

/**
 * One page of the members this succession recognised, newest match first and filtered by `q`.
 *
 * A read of its own rather than a component of the connection, unlike the window itself: the list
 * outlives the window that filled it, is paged rather than bounded to what fits on the connection,
 * and undoing one match changes it without changing anything else about the connection.
 *
 * No `placeholderData`: `keepPreviousData` is not stopped by a changed key, and a list of who was
 * matched under one connection - or one page, or one filter - painted under another names the
 * wrong people.
 */
export function useSuccessionLinks(
  connectionId: number,
  params: { q: string; page: number },
) {
  return useQuery({
    queryKey: ssoKeys.successionLinks(connectionId, params),
    queryFn: () => gateway.listSuccessionLinks(connectionId, params),
  });
}

/**
 * Every write against a succession refreshes the same three reads.
 *
 * The connection itself, because the window and the matched count ride on it and the section
 * renders them from the connection it was handed; the match list, because closing a window and
 * undoing a match both change what it holds; and the list of connections, because `succession`
 * rides on `ssoConnectionSchema`, which the list parses too, so a cached list would go on holding
 * the window this write just changed. That last one is the house rule every other connection write
 * follows, in `use-sso-mutations.ts`.
 *
 * Declared once and shared: a write that refreshed only one of them would leave a count disagreeing
 * with the list directly beneath it.
 */
function useSuccessionWrite<TArgs>(
  run: (args: TArgs) => Promise<unknown>,
  connectionIdOf: (args: TArgs) => number,
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: (_result, args) => {
      const id = connectionIdOf(args);
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connections(),
      });
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connection(id),
      });
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.successionLinks(id),
      });
    },
  });
}

interface DeclareArgs {
  id: number;
  body: DeclareSuccessionBody;
}

export function useDeclareSuccession() {
  return useSuccessionWrite(
    ({ id, body }: DeclareArgs) => gateway.declareSuccession(id, body),
    ({ id }) => id,
  );
}

export function useCloseSuccession() {
  return useSuccessionWrite(
    (id: number) => gateway.closeSuccession(id),
    (id) => id,
  );
}

interface UndoArgs {
  connectionId: number;
  userId: string;
}

export function useUndoSuccessionLink() {
  return useSuccessionWrite(
    ({ connectionId, userId }: UndoArgs) =>
      gateway.undoSuccessionLink(connectionId, userId),
    ({ connectionId }) => connectionId,
  );
}
