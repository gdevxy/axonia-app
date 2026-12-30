import { LogOut } from "lucide-react";

import type { SignedInSession } from "@/cloud/features/sessions/domain/signed-in-session";
import {
  sessionAddress,
  sessionDevice,
} from "@/cloud/features/sessions/domain/signed-in-session";
import { SettingsListRow } from "@/components/patterns/SettingsListRow";
import { IconButton } from "@/components/ui/IconButton";
import { StatusChip } from "@/components/ui/StatusChip";
import { cn } from "@/lib/cn";
import { absoluteTime, relativeTime } from "@/lib/period";

interface SignedInSessionRowProps {
  session: SignedInSession;
  now: Date;
  onEnd: (session: SignedInSession) => void;
}

/** Named for the row it acts on, so a screen reader hears which one is about to go. `IconButton`
 *  sets this as the entire accessible name, so two sessions sharing a device stay distinguishable
 *  by button alone: the address is carried as a secondary fact whenever both are known, not just
 *  the device. A session with neither a device nor an address says that, rather than reading a
 *  placeholder out as though it were one. */
function endLabel(
  session: SignedInSession,
  device: string | null,
  address: string | null,
): string {
  if (session.current) return "End this session";
  if (device !== null && address !== null)
    return `End the ${device} session from ${address}`;
  if (device !== null) return `End the ${device} session`;
  if (address !== null) return `End the session from ${address}`;
  return "End the session with no recorded device or address";
}

/**
 * What it was reached with, and where from, and when.
 *
 * The device is the row's name because a member recognises "the Chrome on my Mac" and never an
 * address. It is observed by axonia rather than read back from the identity provider, which holds
 * nothing of the kind, so a session axonia never saw a request from says it has no device rather
 * than being filled in with a guess. The address stays as the literal string it is, never dressed
 * up as a location.
 *
 * Both moments are relative, because that is what a member reads a list like this for, with the
 * exact timestamp on the title for the one case where the difference matters.
 */
export function SignedInSessionRow({
  session,
  now,
  onEnd,
}: Readonly<SignedInSessionRowProps>) {
  const device = sessionDevice(session);
  const address = sessionAddress(session);
  return (
    <SettingsListRow
      actions={
        <IconButton
          tone="danger"
          label={endLabel(session, device, address)}
          onPress={() => onEnd(session)}
        >
          <LogOut />
        </IconButton>
      }
    >
      <div className="flex items-center gap-2">
        <p
          className={cn(
            "truncate text-sm font-semibold",
            device === null
              ? "text-muted-foreground italic"
              : "text-foreground",
          )}
        >
          {device ?? "Device not recorded"}
        </p>
        {session.current && <StatusChip tone="success" label="This session" />}
      </div>
      {/* Three facts, and only the two moments ever share a line. At 390px a single row broke after
          "Last seen 2 minutes" and stranded "ago"; adding the address to that row makes it worse, so
          the address is its own line until there is width for all three. */}
      <div className="text-muted-foreground mt-1.5 text-xs">
        <p className="truncate font-mono">
          {address ?? "Address not recorded"}
        </p>
        <p className="mt-0.5 flex flex-col gap-x-1 sm:mt-0 sm:flex-row">
          <span
            className="whitespace-nowrap"
            title={absoluteTime(session.lastSeenAt)}
          >
            Last seen {relativeTime(session.lastSeenAt, now)}
          </span>
          <span aria-hidden className="hidden sm:inline">
            ·
          </span>
          <span
            className="whitespace-nowrap"
            title={absoluteTime(session.startedAt)}
          >
            Started {relativeTime(session.startedAt, now)}
          </span>
        </p>
      </div>
    </SettingsListRow>
  );
}
