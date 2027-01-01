import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextInput } from "@/components/ui/TextInput";

import { NAME_LIMIT, type OpenCompanyInput } from "../domain/company";
import { companyErrorMessage } from "./company-errors";

/** A company and its first community; it opens on the lobby. */
export function OpenCompanyForm({
  error,
  isBusy,
  onCreate,
  onCancel,
}: Readonly<{
  error: Error | null;
  isBusy: boolean;
  onCreate: (input: OpenCompanyInput) => void;
  onCancel: () => void;
}>) {
  const [company, setCompany] = useState("");
  const [community, setCommunity] = useState("");
  const name = company.trim();
  const communityName = community.trim();

  return (
    <>
      <TextInput
        label="Company"
        value={company}
        onChange={setCompany}
        isRequired
        maxLength={NAME_LIMIT}
        placeholder="Northwind"
        description="Only invited people see the name"
      />
      <TextInput
        label="First community"
        value={community}
        onChange={setCommunity}
        isRequired
        maxLength={NAME_LIMIT}
        placeholder="Platform Guild"
      />
      {error !== null && (
        <p role="alert" className="text-danger-ink text-sm">
          {companyErrorMessage(error)}
        </p>
      )}
      <DialogFooter>
        <Button variant="ghost" onPress={onCancel} isDisabled={isBusy}>
          Cancel
        </Button>
        <Button
          onPress={() => onCreate({ name, communityName })}
          isPending={isBusy}
          isDisabled={name === "" || communityName === ""}
        >
          Create
        </Button>
      </DialogFooter>
    </>
  );
}
