import type { ReactNode } from "react";

import type { ParsedSamlFields } from "@/cloud/features/sso/domain/parsed-saml-fields";
import { IdentifierText } from "@/components/ui/IdentifierText";
import { cn } from "@/lib/cn";

/**
 * How the metadata box reports what came back, whatever it was.
 *
 * Its own module because `MetadataHandback` owns two mutations, a debounce and a form, and
 * carrying the presentation of their outcomes as well put it over the 300-line cap. The seam is a
 * real one either way: nothing in here knows that a read or a save exists, only that something
 * came back and how it went.
 */

/**
 * A failure and the two words naming which of the two things failed.
 *
 * Carried together rather than as a bare string, because one slot now holds both and they are not
 * the same fact: a document that could not be parsed was never offered to the server, and heading
 * that "Not saved" would blame a write that never happened.
 */
export interface Failure {
  heading: string;
  message: string;
}

export const READ_FAILED = "Could not be read";
export const SAVE_FAILED = "Not saved";

const PREVIEW_LABEL = "text-muted-foreground text-sm";

type ResultTone = "neutral" | "success" | "danger";

const RESULT_FRAME: Record<ResultTone, string> = {
  neutral: "border-border bg-surface-sunken",
  success: "border-border bg-surface-sunken",
  danger:
    "border-[color-mix(in_srgb,var(--danger)_45%,transparent)] bg-[color-mix(in_srgb,var(--danger)_8%,var(--surface))]",
};

const RESULT_HEADING: Record<ResultTone, string> = {
  neutral: "text-muted-foreground",
  success: "text-success-ink",
  danger: "text-danger-ink",
};

interface ResultProps {
  heading: string;
  tone: ResultTone;
  children?: ReactNode;
}

/**
 * The one frame under the box that every outcome is drawn in.
 *
 * One slot rather than two, because a read that succeeded, a read that failed and a save that was
 * refused are the same kind of fact and belong in the same place. They used to be drawn in two:
 * an error above the box, wedged between prose and four lines from what produced it, and a preview
 * dangling unframed below. Reading an outcome meant knowing in advance which of the two to look at.
 */
function HandbackResult({ heading, tone, children }: Readonly<ResultProps>) {
  return (
    <div
      // A failure is announced, an outcome that went as asked is not: the preview is already in
      // reading order under the box that produced it, and interrupting a screen reader to say so
      // would be noise.
      {...(tone === "danger" ? { role: "alert" as const } : {})}
      className={cn("rounded-lg p-5", RESULT_FRAME[tone])}
    >
      <p className={cn("text-sm font-semibold", RESULT_HEADING[tone])}>
        {heading}
      </p>
      {children !== undefined && <div className="mt-2.5">{children}</div>}
    </div>
  );
}

/**
 * What a read found. `entityId` and `ssoUrl` are shown in full; the signing certificates are not -
 * each is a base64 blob hundreds of characters long, and printing them would teach an administrator
 * nothing an eyeball could check against their own metadata file. The count stands in for them.
 */
function ParsedMetadataPreview({
  fields,
}: Readonly<{ fields: ParsedSamlFields }>) {
  return (
    <dl className="grid grid-cols-1 gap-3 text-sm">
      <div>
        <dt className={PREVIEW_LABEL}>Entity ID</dt>
        <dd className="mt-1 font-mono text-xs wrap-anywhere">
          <IdentifierText value={fields.entityId} />
        </dd>
      </div>
      <div>
        <dt className={PREVIEW_LABEL}>SSO URL</dt>
        <dd className="mt-1 font-mono text-xs wrap-anywhere">
          <IdentifierText value={fields.ssoUrl} />
        </dd>
      </div>
      <div>
        <dt className={PREVIEW_LABEL}>Signing certificates</dt>
        <dd className="mt-1">{fields.signingCertificates.length} found.</dd>
      </div>
    </dl>
  );
}

interface OutcomeProps {
  isReading: boolean;
  parsed: ParsedSamlFields | null;
  failure: Failure | null;
}

/**
 * Which of the four states the slot is in, in the order they can occur.
 *
 * A failure wins over everything, including a preview that is still on screen from an earlier
 * read: a save that was refused is the newest fact, and leaving the preview above it would let a
 * green tick sit over a red one.
 */
export function HandbackOutcome({
  isReading,
  parsed,
  failure,
}: Readonly<OutcomeProps>) {
  if (failure !== null) {
    return (
      <HandbackResult heading={failure.heading} tone="danger">
        <p className="text-sm">{failure.message}</p>
      </HandbackResult>
    );
  }
  if (isReading) {
    return <HandbackResult heading="Reading…" tone="neutral" />;
  }
  if (parsed !== null) {
    return (
      <HandbackResult heading="Read back" tone="success">
        <ParsedMetadataPreview fields={parsed} />
      </HandbackResult>
    );
  }
  return null;
}
