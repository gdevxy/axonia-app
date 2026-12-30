import { FieldError } from "@/cloud/features/sso/ui/SsoConnectionFields";
import { TextInput } from "@/components/ui/TextInput";

const NAME_REQUIRED = "A name is required.";

/** The one refusal a name can carry, keyed the way every other field on these forms is. */
export function nameRefusals(typed: string): Record<string, string> {
  return typed.trim() === "" ? { displayName: NAME_REQUIRED } : {};
}

interface ConnectionNameFieldProps {
  value: string;
  onChange: (value: string) => void;
  error: string | undefined;
}

/**
 * What a connection is called, drawn the same way where it is first typed and where it is changed.
 *
 * Two callers, both writing it through a route that carries no credential: the dialog that creates
 * a connection, and {@link import("@/cloud/features/sso/ui/ConnectionName").ConnectionName} on the
 * Provider step. Sharing the field is what keeps its label and its one refusal identical, which
 * matters because the second is where an administrator arrives having read the first.
 */
export function ConnectionNameField({
  value,
  onChange,
  error,
}: Readonly<ConnectionNameFieldProps>) {
  return (
    <>
      <TextInput label="Name" value={value} onChange={onChange} isRequired />
      <FieldError msg={error} />
    </>
  );
}
