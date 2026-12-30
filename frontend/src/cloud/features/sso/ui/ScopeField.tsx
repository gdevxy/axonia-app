import {
  CHOOSABLE_SCOPES,
  choosableScopes,
  IMPLIED_SCOPE,
  toScopeString,
} from "@/cloud/features/sso/domain/oidc-scopes";
import { TagInput } from "@/components/ui/TagInput";

const DESCRIPTION = "openid is always sent. Space or Enter adds a scope.";

const SEPARATORS = [" ", ","];

const SUGGESTED = CHOOSABLE_SCOPES.map((scope) => scope.name);

const LOCKED = [IMPLIED_SCOPE];

interface ScopeFieldProps {
  value: string;
  onChange: (value: string) => void;
}

/**
 * What a connection asks its identity provider for, as the badges the request is made of.
 *
 * One control, not a chip row over a text box: the badges are the list. A bare box explained
 * nothing, which is how a connection came to be provisioned asking for a scope called `yes`, and a
 * fixed set of switches could not express the scope one provider needs and no other does.
 *
 * A removed scope is offered back rather than left to be remembered, and says what it costs: both
 * feed an attribute mapper, and the failure arrives much later as a member with a blank profile,
 * which reads as an axonia bug rather than as a scope nobody asked for.
 */
export function ScopeField({ value, onChange }: Readonly<ScopeFieldProps>) {
  const chosen = choosableScopes(value);
  const dropped = CHOOSABLE_SCOPES.filter(
    (scope) => !chosen.includes(scope.name),
  );

  return (
    <div className="flex flex-col gap-1">
      <TagInput
        label="Scopes"
        value={chosen}
        onChange={(tokens) => onChange(toScopeString(tokens))}
        lockedTags={LOCKED}
        suggestedTags={SUGGESTED}
        separators={SEPARATORS}
        description={DESCRIPTION}
      />
      {dropped.map((scope) => (
        <p key={scope.name} className="text-warning-ink text-xs">
          {scope.name} off: {scope.costOfDropping}
        </p>
      ))}
    </div>
  );
}
