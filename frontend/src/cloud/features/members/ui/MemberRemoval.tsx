import { useState } from "react";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Button } from "@/components/ui/Button";
import { Skeleton } from "@/components/ui/Skeleton";
import type { MemberRemovalProps } from "@/edition";
import { failedToLoad } from "@/lib/failed-to-load";

import { useLetBackIn } from "../api/use-member-removal";
import { useMembershipStanding } from "../api/use-membership-standing";
import type { MembershipStanding } from "../domain/membership-standing";
import {
  isRefusedToCaller,
  LAST_OWNER_STAYS,
  OWNERS_ONLY,
  removalErrorMessage,
  REMOVED_IN_DIRECTORY,
} from "./membership-errors";
import { RemoveMemberDialog } from "./RemoveMemberDialog";

/** What an Owner can do about one person's membership: end it, or restore it once it ended. */
export function MemberRemoval({ userId, name }: MemberRemovalProps) {
  return (
    <section className="flex flex-col items-start gap-2">
      <h2 className="font-display text-foreground text-lg font-semibold">
        Membership
      </h2>
      <Standing userId={userId} name={name} />
    </section>
  );
}

function Standing({ userId, name }: MemberRemovalProps) {
  const query = useMembershipStanding(userId);

  if (failedToLoad(query)) {
    return isRefusedToCaller(query.error) ? (
      <Fact>{OWNERS_ONLY}</Fact>
    ) : (
      <LoadFailed
        inline
        message="Could not load the membership."
        query={query}
      />
    );
  }
  if (query.data === undefined) return <Skeleton className="h-8 w-24" />;
  if (query.data.state !== "PRESENT") {
    return <Departed userId={userId} state={query.data.state} />;
  }
  return <Present userId={userId} name={name} standing={query.data} />;
}

function Present({
  userId,
  name,
  standing,
}: MemberRemovalProps & Readonly<{ standing: MembershipStanding }>) {
  const [removing, setRemoving] = useState(false);

  if (standing.directoryManaged) return <Fact>{REMOVED_IN_DIRECTORY}</Fact>;
  if (standing.lastOwner) return <Fact>{LAST_OWNER_STAYS}</Fact>;
  return (
    <>
      <Button
        variant="danger-outline"
        size="sm"
        onPress={() => setRemoving(true)}
      >
        Remove
      </Button>
      {removing && (
        <RemoveMemberDialog
          userId={userId}
          name={name}
          resettableInvites={standing.resettableInvites}
          onClose={() => setRemoving(false)}
        />
      )}
    </>
  );
}

function Departed({
  userId,
  state,
}: Readonly<{ userId: string; state: "REMOVED" | "LEFT" }>) {
  const letBackIn = useLetBackIn();
  return (
    <>
      <Fact>{state === "REMOVED" ? "Removed by an Owner." : "Left."}</Fact>
      <Button
        variant="outline"
        size="sm"
        isPending={letBackIn.isPending}
        onPress={() => letBackIn.mutate(userId)}
      >
        Let back in
      </Button>
      {letBackIn.isError && (
        <p role="alert" className="text-danger-ink text-sm">
          {removalErrorMessage(letBackIn.error)}
        </p>
      )}
    </>
  );
}

function Fact({ children }: Readonly<{ children: string }>) {
  return <p className="text-muted-foreground text-sm">{children}</p>;
}
