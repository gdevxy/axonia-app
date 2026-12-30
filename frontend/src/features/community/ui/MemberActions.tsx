import { MoreHorizontal } from "lucide-react";
import type { ComponentType } from "react";
import { Dialog, DialogTrigger, Popover } from "react-aria-components";

import { IconButton } from "@/components/ui/IconButton";
import { menuPopoverClass } from "@/components/ui/Menu";
import type { MemberRemovalProps } from "@/edition";
import { useEdition } from "@/edition-context";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useMayEndMembership } from "@/features/admin/api/use-may-end-membership";
import { cn } from "@/lib/cn";

/** Where the community is the whole organization, its roster is also where an Owner ends a
 *  membership. In an organization of many communities that happens on the Users page. */
export function MemberActions(props: MemberRemovalProps) {
  const { MemberRemoval } = useEdition();
  return MemberRemoval === null ? null : (
    <RemovalMenu {...props} MemberRemoval={MemberRemoval} />
  );
}

function RemovalMenu({
  userId,
  name,
  MemberRemoval,
}: MemberRemovalProps &
  Readonly<{ MemberRemoval: ComponentType<MemberRemovalProps> }>) {
  const { data: organization } = useCurrentOrganization();
  const offered = useMayEndMembership(userId);
  if (organization?.kind !== "HUB" || !offered) return null;
  return (
    <DialogTrigger>
      <IconButton label={`Actions for ${name}`}>
        <MoreHorizontal aria-hidden />
      </IconButton>
      <Popover
        placement="bottom end"
        // The library's own level would float it above the confirmation it opens.
        style={{ zIndex: 40 }}
        className={cn(menuPopoverClass, "p-4")}
      >
        <Dialog
          aria-label={`Actions for ${name}`}
          className="max-w-64 outline-none"
        >
          <MemberRemoval userId={userId} name={name} />
        </Dialog>
      </Popover>
    </DialogTrigger>
  );
}
