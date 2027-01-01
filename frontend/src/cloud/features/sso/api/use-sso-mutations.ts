import {
  type QueryKey,
  useMutation,
  useQueryClient,
} from "@tanstack/react-query";

import { companyKeys } from "@/cloud/features/companies/api/query-keys";
import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import type {
  CreateSsoConnectionBody,
  SsoConnection,
  UpdateConnectionDetailsBody,
  UpdateSsoConnectionBody,
} from "@/cloud/features/sso/domain/sso-connection";
import { privacyKeys } from "@/features/privacy/api/query-keys";

const gateway = httpSsoGateway;

/**
 * Every write that answers with a connection refreshes both the list and that one connection.
 *
 * The detail route reads `ssoKeys.connection(id)`, and the setup walk renders its ticks off
 * exactly the facts these routes rewrite, so invalidating only the list would leave a step
 * showing the verdict from before its own action ran.
 */
function useConnectionWrite<TArgs>(
  run: (args: TArgs) => Promise<SsoConnection>,
  alsoChanged: ReadonlyArray<QueryKey> = [],
) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: (connection) => {
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connections(),
      });
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connection(connection.id),
      });
      for (const queryKey of alsoChanged) {
        void queryClient.invalidateQueries({ queryKey });
      }
    },
  });
}

/** The first connection opens the settings that build on one. */
export function useCreateSsoConnection() {
  return useConnectionWrite(
    (body: CreateSsoConnectionBody) => gateway.createConnection(body),
    [companyKeys.current()],
  );
}

interface UpdateArgs {
  id: number;
  body: UpdateSsoConnectionBody;
}

export function useUpdateSsoConnection() {
  return useConnectionWrite(({ id, body }: UpdateArgs) =>
    gateway.updateConnection(id, body),
  );
}

interface DetailsArgs {
  id: number;
  body: UpdateConnectionDetailsBody;
}

/**
 * The write behind renaming a connection and declaring a domain on it.
 *
 * Separate from {@link useUpdateSsoConnection} because the route is: that one replaces the whole
 * connection and demands the provider credential, which no console holds.
 */
export function useUpdateConnectionDetails() {
  return useConnectionWrite(({ id, body }: DetailsArgs) =>
    gateway.updateConnectionDetails(id, body),
  );
}

export function useDeleteSsoConnection() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => gateway.deleteConnection(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: privacyKeys.dataRights(),
      });
      void queryClient.invalidateQueries({
        queryKey: companyKeys.current(),
      });
      void queryClient.invalidateQueries({
        queryKey: ssoKeys.connections(),
      });
    },
  });
}

export function useVerifySsoConnection() {
  return useConnectionWrite((id: number) => gateway.verifyConnection(id));
}

export function useCheckGraphConsent() {
  return useConnectionWrite((id: number) => gateway.checkGraphConsent(id));
}

/** The Credentials step's action: re-ask whether anything usable answers at the issuer. */
export function useCheckIssuer() {
  return useConnectionWrite((id: number) => gateway.checkIssuer(id));
}

/**
 * The Connect step's read-only action on SAML: parses a pasted metadata document without saving
 * it. Nothing is invalidated on success, on purpose - parsing changes no fact about the
 * connection, only what is shown before an administrator commits to it with
 * {@link useUpdateSsoConnection}.
 */
export function useParseSamlMetadata() {
  return useMutation({
    mutationFn: (xml: string) => gateway.parseSamlMetadata(xml),
  });
}
