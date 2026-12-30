import { render } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";

import type {
  IdpProvider,
  SsoConnection,
} from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectionRow } from "@/cloud/features/sso/ui/ConnectionRow";

export function renderRow(connection: Partial<SsoConnection> = {}) {
  return render(
    <MemoryRouter>
      <ConnectionRow connection={ssoConnection(connection)} />
    </MemoryRouter>,
  );
}

export function pairedWith(
  provider: IdpProvider,
  aadTenantId: string | null,
): Partial<SsoConnection> {
  return { provider, aadTenantId };
}
