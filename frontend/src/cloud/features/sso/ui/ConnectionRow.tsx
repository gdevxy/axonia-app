import { Link } from "react-router-dom";

import { readinessView } from "@/cloud/features/sso/domain/connection-readiness";
import { credentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import {
  labelNamesProtocol,
  providerLabel,
} from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { IdpMark } from "@/cloud/features/sso/ui/IdpMark";
import { StatusChip } from "@/components/ui/StatusChip";
import { cn } from "@/lib/cn";
import { useNow } from "@/lib/use-wake-at";

/**
 * One sentence, not flex children: the separators share the text's inline flow
 * so a line break can never strand a `·` on a line of its own. The space before
 * each separator is non-breaking, so a `·` trails its own token rather than
 * starting the next line.
 */
const SEPARATOR = " · ";

interface MetadataLineProps {
  connection: SsoConnection;
}

/**
 * The connection in one sentence, with each typed domain marked routing or not.
 *
 * A domain on a connection is only a request: it routes sign-in once actually provisioned, and never
 * before. Left unmarked the row reads "acme.example, gmail.com" and gives no hint that one of them
 * routes nobody.
 *
 * The line deliberately does NOT truncate. `truncate` is `nowrap` plus `overflow: hidden`, so at a
 * phone width the first thing clipped off a connection with two or three domains is the trailing marker: the
 * one word the marking exists to show. It wraps instead, and each marker carries `whitespace-nowrap` so a
 * wrap can land between a domain and its marker but never inside "not routing".
 */
function MetadataLine({ connection }: Readonly<MetadataLineProps>) {
  const routes = (domain: string) =>
    connection.routedDomains.includes(domain.trim().toLowerCase());
  return (
    <p className="text-muted-foreground text-sm">
      {/* Inline rather than a flex item beside the line: the sentence wraps, and a mark laid out
          beside the whole block would drift away from the one token it names. */}
      <IdpMark
        provider={connection.provider}
        className="mr-1.5 inline-block size-3.5 align-[-0.2em]"
      />
      {providerLabel(connection.provider, connection.protocol)}
      {!labelNamesProtocol(connection.provider) && (
        <span>
          {SEPARATOR}
          <span className="whitespace-nowrap">{connection.protocol}</span>
        </span>
      )}
      {/* emailDomains is deduplicated nowhere, so a connection typed "acme.example,acme.example" would
          otherwise hand React the same key twice. */}
      {connection.emailDomains.map((domain, index) => (
        <span key={`${index}-${domain}`}>
          {SEPARATOR}
          {/* `break-words`, not `break-all`: a domain that fits on a line of its own moves there
              whole, and only one too long for any line is split. `break-all` cut a fifteen-character
              domain across two lines at a phone width, where the line had room the moment it
              wrapped. */}
          <span className="break-words">{domain}</span>{" "}
          <span
            className={cn(
              "whitespace-nowrap",
              routes(domain) ? "text-success-ink" : "text-warning-ink",
            )}
          >
            {routes(domain) ? "routing" : "not routing"}
          </span>
        </span>
      ))}
    </p>
  );
}

interface DetailLineProps {
  id: string;
  tone: "danger" | "warning";
  text: string;
}

/** One fact under the chip row, in the chip's own tone. Shared so the two never drift apart. */
function DetailLine({ id, tone, text }: Readonly<DetailLineProps>) {
  return (
    <p
      id={id}
      className={
        tone === "danger"
          ? "text-danger-ink text-sm"
          : "text-warning-ink text-sm"
      }
    >
      {text}
    </p>
  );
}

interface ChipDetail {
  id: string;
  text: string;
}

/** The id a chip's `aria-describedby` and its detail paragraph's own `id` share. */
function detailId(idPrefix: string, connectionId: number): string {
  return `${idPrefix}-${connectionId}`;
}

/**
 * That id paired with the text it points at, or null once there is no detail to point at. Pulled
 * out of the component so a null check here does not also count as one of its branches.
 *
 * Both chips need it now. A credential warning used to be guaranteed a detail, and the metadata
 * one lost its sentence when it stopped restating its own label, so a chip with nothing under it
 * must describe itself rather than point `aria-describedby` at a paragraph that is not drawn.
 */
function chipDetail(
  idPrefix: string,
  connectionId: number,
  detail: string | null | undefined,
): ChipDetail | null {
  return detail === null || detail === undefined
    ? null
    : { id: detailId(idPrefix, connectionId), text: detail };
}

/**
 * A connection on the index, and nothing an administrator can act on without opening it.
 *
 * The whole card is one link. Every control that used to sit here - the callback URL to copy, the
 * draft's setup block, the verify and edit actions - now lives at the step of the walk that owns
 * the fact it changes, so a row that offered any of them would be a second, shorter narrative
 * beside the real one.
 */
export function ConnectionRow({
  connection,
}: Readonly<{ connection: SsoConnection }>) {
  const readiness = readinessView(connection);
  const warning = credentialWarningView(connection, useNow());
  const readinessDetail = chipDetail(
    "sso-readiness-detail",
    connection.id,
    readiness.detail,
  );
  const warningDetail = chipDetail(
    "sso-credential-warning-detail",
    connection.id,
    warning?.detail,
  );

  return (
    <Link
      to={String(connection.id)}
      className="border-border hover:border-border-strong focus-visible:ring-focus-ring flex flex-col gap-2 border-t py-5 outline-none focus-visible:ring-2"
    >
      <div className="flex items-center gap-3">
        <div className="min-w-0 flex-1">
          <p className="text-foreground truncate font-semibold">
            {connection.displayName}
          </p>
          <MetadataLine connection={connection} />
        </div>
        <div className="flex flex-none items-center gap-2">
          <StatusChip
            tone={readiness.tone}
            label={readiness.label}
            {...(readinessDetail !== null
              ? { "aria-describedby": readinessDetail.id }
              : {})}
          />
          {warning !== null && (
            <StatusChip
              tone={warning.tone}
              label={warning.label}
              {...(warningDetail !== null
                ? { "aria-describedby": warningDetail.id }
                : {})}
            />
          )}
        </div>
      </div>
      {readinessDetail !== null && (
        <DetailLine
          id={readinessDetail.id}
          tone="danger"
          text={readinessDetail.text}
        />
      )}
      {warning !== null && warningDetail !== null && (
        <DetailLine
          id={warningDetail.id}
          tone={warning.tone}
          text={warningDetail.text}
        />
      )}
    </Link>
  );
}
