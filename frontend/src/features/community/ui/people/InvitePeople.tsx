import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { useEdition } from "@/edition-context";
import { useCommunity } from "@/features/community/api/use-communities";
import { useMayInvite } from "@/features/community/api/use-may-invite";

/** The way to bring somebody in, for whoever may; absent for everybody else. */
export function InvitePeople({ slug }: Readonly<{ slug: string }>) {
  const { CommunityInvite } = useEdition();
  const mayInvite = useMayInvite(slug);
  const { data: community } = useCommunity(slug);
  const [inviting, setInviting] = useState(false);
  if (!mayInvite || CommunityInvite === null || community === undefined)
    return null;
  return (
    <>
      <Button onPress={() => setInviting(true)}>Invite people</Button>
      <CommunityInvite
        slug={slug}
        community={community}
        isOpen={inviting}
        onOpenChange={setInviting}
      />
    </>
  );
}
