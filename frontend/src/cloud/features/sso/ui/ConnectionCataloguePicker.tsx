import { useState } from "react";

import type {
  ProviderCatalogueEntry,
  ProviderCatalogueId,
} from "@/cloud/features/sso/domain/provider-catalogue";
import {
  catalogueEntry,
  PROVIDER_CATALOGUE,
} from "@/cloud/features/sso/domain/provider-catalogue";
import { IdpMark } from "@/cloud/features/sso/ui/IdpMark";
import { Button } from "@/components/ui/Button";
import { ChoiceCards } from "@/components/ui/ChoiceCards";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";

interface ConnectionCataloguePickerProps {
  isOpen: boolean;
  onOpenChange: (open: boolean) => void;
  onSelect: (entry: ProviderCatalogueEntry) => void;
}

const DEFAULT_ENTRY: ProviderCatalogueId = "entra";

/**
 * The one question a new connection starts from: which identity provider is on the other end.
 *
 * A radio card rather than a protocol toggle, because the protocol is a consequence of the
 * answer rather than a second question: an administrator knows they have Entra, and knowing that
 * Entra speaks OIDC is axonia's job.
 */
export function ConnectionCataloguePicker({
  isOpen,
  onOpenChange,
  onSelect,
}: Readonly<ConnectionCataloguePickerProps>) {
  const [selected, setSelected] = useState<ProviderCatalogueId>(DEFAULT_ENTRY);

  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={onOpenChange}
      title="Add a login method"
      size="2xl"
    >
      {({ close }) => (
        <div className="flex flex-col gap-4">
          <ChoiceCards
            label="Identity provider"
            value={selected}
            options={PROVIDER_CATALOGUE.map((entry) => ({
              id: entry.id,
              label: entry.label,
              description: entry.description,
              icon: <IdpMark provider={entry.provider} className="size-5" />,
            }))}
            onChange={(value) => setSelected(value as ProviderCatalogueId)}
          />
          <DialogFooter>
            <Button variant="ghost" onPress={close}>
              Cancel
            </Button>
            <Button
              onPress={() => {
                onSelect(catalogueEntry(selected));
              }}
            >
              Continue
            </Button>
          </DialogFooter>
        </div>
      )}
    </Dialog>
  );
}
