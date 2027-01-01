import { useEdition } from "@/edition-context";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { CommunityLobby } from "@/features/community/ui/lobby/CommunityLobby";
import { LOBBY_COLUMN } from "@/features/community/ui/lobby/lobby-column";
import { cn } from "@/lib/cn";

export function CommunitiesPage() {
  const { can } = usePermissions();
  const { CommunitiesOpening, CommunitiesClosing } = useEdition();
  return (
    <div className="flex w-full flex-col">
      {CommunitiesOpening !== null && (
        <div className={cn(LOBBY_COLUMN, "mb-8 empty:hidden")}>
          <CommunitiesOpening />
        </div>
      )}
      <CommunityLobby canCreate={can("community:create")} />
      {CommunitiesClosing !== null && (
        <div className={cn(LOBBY_COLUMN, "mt-16 empty:hidden")}>
          <CommunitiesClosing />
        </div>
      )}
    </div>
  );
}
