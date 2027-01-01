import { inviteUrl } from "@/cloud/features/hubs/domain/invite";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button } from "@/components/ui/Button";
import { CopyButton } from "@/components/ui/CopyButton";
import { failedToLoad } from "@/lib/failed-to-load";
import { useNow } from "@/lib/use-wake-at";

import { useMayInviteColleagues } from "../api/use-company";
import {
  useInviteLink,
  useMakeInviteLink,
  useResetInviteLink,
} from "../api/use-invite-link";
import { liveLink } from "../domain/invite-link";
import { companyErrorMessage, knownReason } from "./company-errors";
import { linkTerms } from "./link-copy";

/** The company's one link, on the lobby, for whoever may hand it out. */
export function InviteBar() {
  return useMayInviteColleagues() ? <Bar /> : null;
}

function Bar() {
  const query = useInviteLink();
  return (
    <section
      aria-label="Invite colleagues"
      className="border-border bg-surface flex flex-wrap items-center justify-between gap-x-6 gap-y-3 rounded-lg border px-5 py-4"
    >
      {failedToLoad(query) || query.isError ? (
        <LoadFailed
          inline
          message={
            knownReason(query.error) ?? "Could not load the invite link."
          }
          query={query}
        />
      ) : (
        <LinkRow held={query.data} />
      )}
    </section>
  );
}

function LinkRow({
  held,
}: Readonly<{ held: ReturnType<typeof useInviteLink>["data"] }>) {
  const now = useNow();
  const make = useMakeInviteLink();
  const reset = useResetInviteLink();
  const link = liveLink(held, now);
  const failure = reset.error ?? make.error;

  return (
    <>
      <div className="min-w-0 max-sm:w-full">
        <p className="text-foreground text-base font-semibold">
          Invite colleagues
        </p>
        <p className="text-muted-foreground text-sm">{linkTerms(link, now)}</p>
        {link !== null && (
          <p className="text-muted-foreground mt-1 truncate font-mono text-xs">
            {inviteUrl(link.code)}
          </p>
        )}
      </div>
      <div className="flex items-center justify-end gap-2 max-sm:w-full">
        {(link !== null || reset.isPending) && (
          <Button
            variant="ghost"
            size="sm"
            isPending={reset.isPending}
            onPress={() => {
              make.reset();
              reset.mutate();
            }}
          >
            Reset
          </Button>
        )}
        <CopyButton
          value={
            link === null
              ? async () => {
                  reset.reset();
                  return inviteUrl((await make.mutateAsync()).code);
                }
              : inviteUrl(link.code)
          }
          label="Copy link"
          text="Copy link"
          isDisabled={held === undefined || reset.isPending}
        />
      </div>
      <span aria-live="polite" className="sr-only">
        {reset.isSuccess ? "New link ready." : ""}
      </span>
      {failure !== null && (
        <p role="alert" className="text-danger-ink w-full text-sm">
          {companyErrorMessage(failure)}
        </p>
      )}
    </>
  );
}
