import { useState } from "react";

import { useUpdateConnectionDetails } from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ErrorLine } from "@/cloud/features/sso/ui/ActionFeedback";
import {
  ConnectionNameField,
  nameRefusals,
} from "@/cloud/features/sso/ui/ConnectionNameField";
import { Button } from "@/components/ui/Button";
import { usePermissions } from "@/features/admin/api/use-permissions";

/**
 * What the connection is called, where the Provider step already displayed it.
 *
 * One home for both protocols and both modes of the page: the Provider step is a step of the walk
 * and a section of the summary, so a name typed wrong during setup and a name outgrown a year later
 * are corrected in the same place. It writes through the details route, which carries no
 * credential at all, so an administrator who does not hold the client secret can still fix a typo.
 *
 * The declared domains ride the same write and are carried across untouched here, because this
 * control is about the name and the Connect card's Domains block owns those.
 */
export function ConnectionName({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const { can } = usePermissions();
  const rename = useUpdateConnectionDetails();
  const [name, setName] = useState(connection.displayName);
  const [fieldError, setFieldError] = useState<string | undefined>(undefined);
  const [error, setError] = useState<string | null>(null);

  if (!can("sso:write")) {
    return (
      <dl>
        <dt className="text-muted-foreground text-sm">Name</dt>
        <dd className="text-foreground text-sm">{connection.displayName}</dd>
      </dl>
    );
  }

  // Trimmed once, and compared in the same form it is sent in: validating the typed value while
  // sending a trimmed one left "Save name" enabled after a successful save of a trailing space.
  const typed = name.trim();

  function save() {
    const refusals = nameRefusals(typed);
    setFieldError(refusals["displayName"]);
    if (refusals["displayName"] !== undefined) {
      return;
    }
    setError(null);
    rename.mutate(
      {
        id: connection.id,
        body: {
          displayName: typed,
          emailDomains: connection.emailDomains,
        },
      },
      {
        onError: (e) => setError(messageOf(e, "The name could not be saved.")),
      },
    );
  }

  return (
    <div className="flex flex-col gap-2">
      <ConnectionNameField value={name} onChange={setName} error={fieldError} />
      <ErrorLine message={error} />
      <div className="flex">
        <Button
          variant="secondary"
          size="sm"
          onPress={save}
          isDisabled={rename.isPending || typed === connection.displayName}
        >
          Save name
        </Button>
      </div>
    </div>
  );
}
