import type { SecretExpiryChoice } from "@/cloud/features/sso/domain/oidc-credential";
import { DatePicker } from "@/components/ui/DatePicker";
import { Select } from "@/components/ui/Select";
import { TextInput } from "@/components/ui/TextInput";
import { todayIso } from "@/lib/today-iso";

export function FieldError({ msg }: Readonly<{ msg: string | undefined }>) {
  return msg ? (
    <p role="alert" className="text-danger-ink text-sm">
      {msg}
    </p>
  ) : null;
}

/**
 * The issuer, drawn on its own rather than inside {@link ClientIdField}.
 *
 * A provider federating a Microsoft directory has no issuer to type: axonia derives it from the
 * directory ID and the backend refuses a write that carries one. Every other OIDC provider still
 * has to say where it lives, so the field is one input the caller chooses to draw rather than a
 * fixed part of the credential block.
 */
export function IssuerField({
  value,
  onChange,
}: Readonly<{ value: string; onChange: (v: string) => void }>) {
  return (
    <TextInput
      label="Issuer URL"
      value={value}
      onChange={onChange}
      isRequired
    />
  );
}

/**
 * The identifier of axonia's registration at the provider, prefilled wherever one is stored.
 *
 * Drawn on its own rather than paired with the secret, because what axonia already holds for the
 * secret is stated between the two: the client id is a fact carried forward, and everything after
 * it describes the credential being written.
 */
export function ClientIdField({
  value,
  onChange,
}: Readonly<{ value: string; onChange: (v: string) => void }>) {
  return (
    <TextInput label="Client ID" value={value} onChange={onChange} isRequired />
  );
}

/**
 * The secret, which is the whole of the rotate gesture.
 *
 * The box is empty on every render, including the render after a save, and holds no placeholder
 * standing in for a stored one. That is what makes filling it the gesture rather than a field to
 * leave alone. What axonia already holds is stated above it by whichever caller knows the
 * connection, and `describedBy` is how that sentence reaches somebody who hears this box rather
 * than sees it.
 *
 * Masked, and that is a narrower claim than it looks. Axonia still draws no masked placeholder
 * standing in for a stored secret: a row of asterisks over something already held is Keycloak's
 * trap, where the mask reads as the value and somebody eventually saves it back. The mask here
 * covers only characters the reader typed a moment ago and can retype, which is why it costs
 * nothing and stops a screen share, a screenshot or a neighbour from carrying the secret away.
 * The two are different things, and collapsing them would put the asterisks back.
 *
 * The scopes are not here. They belong to the connection rather than to the client, and the two
 * fields that describe the secret sit between them and it.
 */
export function ClientSecretField({
  label,
  value,
  onChange,
  describedBy,
}: Readonly<{
  label: string;
  value: string;
  onChange: (v: string) => void;
  describedBy?: string;
}>) {
  return (
    <TextInput
      label={label}
      type="password"
      value={value}
      onChange={onChange}
      isRequired
      {...(describedBy !== undefined ? { describedBy } : {})}
    />
  );
}

const EXPIRY_OPTIONS = [
  { id: "DATED" as const, label: "Expires on a date" },
  { id: "NEVER_EXPIRES" as const, label: "Does not expire" },
];

interface SecretExpiryFieldsProps {
  label: string;
  choice: SecretExpiryChoice;
  onChoice: (v: SecretExpiryChoice) => void;
  expiresAt: string;
  onExpiresAt: (v: string) => void;
  fieldErrors: Record<string, string>;
}

/**
 * The choice a secret cannot be written without: a date, or an explicit "does not expire".
 *
 * It opens on neither, so the choice has to be made rather than accepted. A default would be a
 * guess recorded as an assertion, and it is the assertion the expiry warning is later built on.
 *
 * The date field appears only under the dated choice, which is what keeps the form from ever
 * composing the one shape the backend refuses outright: a date carried by a secret that was said
 * not to expire.
 *
 * A past date is not offerable, following `CreateTokenDialog` and `DirectorySyncPage`: the secret
 * being described is being written now, so it cannot already have lapsed, and a mistyped year would
 * otherwise record a credential the expiry warning fires on the moment it is saved. Not offerable is
 * only half of it, because the date segments still take a typed year: `credentialsStepSchema`
 * carries the same floor as a rule, so a past date typed past the calendar is refused rather than
 * sent.
 */
export function SecretExpiryFields({
  label,
  choice,
  onChoice,
  expiresAt,
  onExpiresAt,
  fieldErrors,
}: Readonly<SecretExpiryFieldsProps>) {
  return (
    <>
      <Select
        label={label}
        value={choice === "" ? null : choice}
        options={EXPIRY_OPTIONS}
        onChange={onChoice}
        placeholder="Not stated yet"
      />
      <FieldError msg={fieldErrors["oidc.secretExpiry"]} />
      {choice === "DATED" && (
        <>
          <DatePicker
            label="Expires on"
            value={expiresAt}
            onChange={onExpiresAt}
            isRequired
            minValue={todayIso()}
            isInvalid={fieldErrors["oidc.secretExpiresAt"] !== undefined}
          />
          <FieldError msg={fieldErrors["oidc.secretExpiresAt"]} />
        </>
      )}
    </>
  );
}
