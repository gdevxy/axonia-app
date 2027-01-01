import { useEffect, useRef, useState } from "react";

import { useOpenCompany } from "@/cloud/features/companies/api/use-company-mutations";
import { knownReason } from "@/cloud/features/companies/ui/company-errors";
import { OpenCompanyForm } from "@/cloud/features/companies/ui/OpenCompanyForm";
import { Button } from "@/components/ui/Button";
import { ChoiceCards } from "@/components/ui/ChoiceCards";
import { Dialog } from "@/components/ui/Dialog";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";
import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";

import { useCreateHub } from "../api/use-create-hub";
import type { CreateHubInput, HubVisibility } from "../domain/hub";
import { hubSlug } from "../domain/slug";

const EXAMPLE = "Rust Practitioners";

type Audience = HubVisibility | "COMPANY";

const AUDIENCES = [
  {
    id: "PUBLIC",
    label: "Everyone",
    description: "Listed in Discover, open to join",
  },
  {
    id: "PRIVATE",
    label: "A private group",
    description: "One community, by invitation",
  },
  {
    id: "COMPANY",
    label: "A company",
    description: "Many communities, by invitation",
  },
] as const;

function CommunityForm({
  visibility,
  error,
  isBusy,
  onCreate,
  onCancel,
}: Readonly<{
  visibility: HubVisibility;
  error: Error | null;
  isBusy: boolean;
  onCreate: (input: CreateHubInput) => void;
  onCancel: () => void;
}>) {
  const [name, setName] = useState("");
  const [tagline, setTagline] = useState("");
  useEffect(preloadHeroCeremony, []);

  const slug = hubSlug(name.trim() === "" ? EXAMPLE : name);

  const save = () => {
    const trimmedTagline = tagline.trim();
    onCreate({
      name: name.trim(),
      ...(trimmedTagline !== "" ? { tagline: trimmedTagline } : {}),
      visibility,
    });
  };

  return (
    <>
      <TextInput
        label="Name"
        value={name}
        onChange={setName}
        isRequired
        placeholder={EXAMPLE}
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
      {error !== null && (
        <p role="alert" className="text-danger-ink text-sm">
          {knownReason(error) ?? error.message}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onCancel} isDisabled={isBusy}>
          Cancel
        </Button>
        <Button
          onPress={save}
          isPending={isBusy}
          isDisabled={name.trim() === ""}
        >
          Create
        </Button>
      </DialogFooter>
    </>
  );
}

/** Holds from the press itself: a second one can come before the first has drawn anything. */
function useStart() {
  const isUnderWay = useRef(false);
  const opening = useOpenCompany();
  const creating = useCreateHub();
  const isBusy = [opening, creating].some(
    ({ isPending, isSuccess }) => isPending || isSuccess,
  );
  const once =
    <Input,>(
      mutate: (input: Input, options: { onError: () => void }) => void,
    ) =>
    (input: Input) => {
      if (isUnderWay.current) return;
      isUnderWay.current = true;
      mutate(input, {
        onError: () => {
          isUnderWay.current = false;
        },
      });
    };
  /** Whether there was nothing under way, which is the only time a start can be forgotten. */
  const forget = (): boolean => {
    if (isUnderWay.current) return false;
    opening.reset();
    creating.reset();
    return true;
  };
  return {
    isBusy,
    forget,
    openCompany: once(opening.mutate),
    openingError: opening.error,
    createHub: once(creating.mutate),
    creatingError: creating.error,
  };
}

function StartForm({
  start,
  onCancel,
}: Readonly<{ start: ReturnType<typeof useStart>; onCancel: () => void }>) {
  const [audience, setAudience] = useState<Audience>("PUBLIC");
  const { isBusy } = start;
  return (
    <div className="flex flex-col gap-4">
      <ChoiceCards
        label="Who is it for?"
        value={audience}
        options={AUDIENCES}
        isStacked
        isDisabled={isBusy}
        onChange={(value) => {
          if (start.forget()) setAudience(value as Audience);
        }}
      />
      {audience === "COMPANY" ? (
        <OpenCompanyForm
          error={start.openingError}
          isBusy={isBusy}
          onCreate={start.openCompany}
          onCancel={onCancel}
        />
      ) : (
        <CommunityForm
          visibility={audience}
          error={start.creatingError}
          isBusy={isBusy}
          onCreate={start.createHub}
          onCancel={onCancel}
        />
      )}
    </div>
  );
}

/** Stays open while something is being created: closed, it would invite a second attempt. */
export function CreateHubDialog({
  isOpen,
  onOpenChange,
}: Readonly<{ isOpen: boolean; onOpenChange: (isOpen: boolean) => void }>) {
  const start = useStart();
  const changeOpen = (open: boolean) => {
    if (start.forget()) onOpenChange(open);
  };
  return (
    <Dialog isOpen={isOpen} onOpenChange={changeOpen} title="Start something">
      {({ close }) => <StartForm start={start} onCancel={close} />}
    </Dialog>
  );
}
