import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { useEdition } from "@/edition-context";
import { useCommunity } from "@/features/community/api/use-communities";

/** The way to bring somebody in, for whoever may; absent for everybody else. */
export function InvitePeople({ slug }: Readonly<{ slug: string }>) {
  const { CommunityInvite } = useEdition();
  const { data: community } = useCommunity(slug);
  const [inviting, setInviting] = useState(false);
  if (CommunityInvite === null || community === undefined) return null;
  return (
    <CommunityInvite.Offer slug={slug}>
      <Button onPress={() => setInviting(true)}>Invite people</Button>
      <CommunityInvite.Dialog
        slug={slug}
        community={community}
        isOpen={inviting}
        onOpenChange={setInviting}
      />
    </CommunityInvite.Offer>
  );
}
