import {
  classifySubmitError,
  submitErrorMessage,
  SUPPORT_EMAIL,
} from "@/cloud/features/support/domain/report";

/**
 * The banner a failed submit leaves behind. The address is the one thing on it a member is likely
 * to act on, and a bare string cannot be clicked, so the message is split around the address and
 * only that substring becomes a link. Splitting here rather than composing the sentence from parts
 * keeps the copy written as one readable line in the domain.
 */
export function SubmitError({ error }: Readonly<{ error: unknown }>) {
  const message = submitErrorMessage(classifySubmitError(error));
  const [before, after] = message.split(SUPPORT_EMAIL);
  return (
    <p
      role="alert"
      className="border-danger/45 bg-danger/12 text-foreground rounded-sm border p-2.5 text-xs leading-relaxed"
    >
      {before ?? ""}
      <a
        className="text-primary-ink font-medium underline-offset-2 hover:underline"
        href={`mailto:${SUPPORT_EMAIL}`}
      >
        {SUPPORT_EMAIL}
      </a>
      {after ?? ""}
    </p>
  );
}
