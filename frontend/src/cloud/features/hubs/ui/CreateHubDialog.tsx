import { useEffect, useState } from "react";

import { enterOrganization } from "@/auth/enter-organization";
import { useAuth } from "@/auth/session";
import { Button } from "@/components/ui/Button";
import { ChoiceCards } from "@/components/ui/ChoiceCards";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";
import { handOffCeremony } from "@/features/community/api/ceremony-handoff";
import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";

import { useCreateHub } from "../api/use-create-hub";
import type { HubVisibility } from "../domain/hub";
import { hubSlug } from "../domain/slug";

const VISIBILITY_OPTIONS = [
  {
    id: "PUBLIC",
    label: "Public",
    description: "Listed in Discover, anyone joins with one click",
  },
  {
    id: "PRIVATE",
    label: "Private",
    description: "Listed nowhere, one link lets colleagues in",
  },
] as const;

function CreateHubForm({ onDone }: Readonly<{ onDone: () => void }>) {
  const [name, setName] = useState("");
  const [tagline, setTagline] = useState("");
  const [visibility, setVisibility] = useState<HubVisibility>("PUBLIC");
  const [error, setError] = useState<string | undefined>(undefined);
  const auth = useAuth();
  const { mutate, isPending } = useCreateHub();
  useEffect(preloadHeroCeremony, []);

  const slug = hubSlug(name);

  const save = () => {
    const trimmedTagline = tagline.trim();
    mutate(
      {
        name: name.trim(),
        ...(trimmedTagline !== "" ? { tagline: trimmedTagline } : {}),
        visibility,
      },
      {
        // Landing inside the empty hub is the re-scope redirect, not a route change.
        onSuccess: (hub) => {
          handOffCeremony("birth", hub.id);
          enterOrganization(auth, hub.id);
        },
        onError: (cause) => setError(cause.message),
      },
    );
  };

  return (
    <div className="flex flex-col gap-4">
      <TextInput
        label="Name"
        value={name}
        onChange={setName}
        isRequired
        placeholder="Rust Practitioners"
        description={
          visibility === "PUBLIC"
            ? `axonia.dev/c/${slug}`
            : "Private, invite only"
        }
      />
      <TextInput
        label="Tagline"
        value={tagline}
        onChange={setTagline}
        placeholder="Shown on the card (optional)"
      />
      <ChoiceCards
        label="Visibility"
        value={visibility}
        options={VISIBILITY_OPTIONS}
        onChange={(value) => setVisibility(value as HubVisibility)}
      />
      {error !== undefined && (
        <p role="alert" className="text-danger-ink text-sm">
          {error}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onDone}>
          Cancel
        </Button>
        <Button onPress={save} isDisabled={isPending || name.trim() === ""}>
          Create
        </Button>
      </DialogFooter>
    </div>
  );
}

export function CreateHubDialog({
  isOpen,
  onOpenChange,
}: Readonly<{ isOpen: boolean; onOpenChange: (isOpen: boolean) => void }>) {
  return (
    <Dialog
      isOpen={isOpen}
      onOpenChange={onOpenChange}
      title="Create a community"
    >
      {({ close }) => <CreateHubForm onDone={close} />}
    </Dialog>
  );
}
