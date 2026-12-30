import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { formatJoinedMonth } from "@/features/community/domain/member-directory";
import type {
  CommunityRole,
  Membership,
} from "@/features/community/domain/membership";
import { MemberActions } from "@/features/community/ui/MemberActions";
import { RoleSwitch } from "@/features/community/ui/RoleSwitch";
import type { MemberStatus, User } from "@/features/identity/domain/user";
import { MemberLabel } from "@/features/identity/ui/MemberLabel";
import { userHue } from "@/lib/user-hue";

interface MemberRowProps {
  member: Membership;
  user?: User | undefined;
  isYou: boolean;
  isDisabled: boolean;
  errorMessage?: string | undefined;
  onChangeRole: (role: CommunityRole) => void;
}

function statusOf(user?: User): MemberStatus {
  return user?.memberStatus ?? "PRESENT";
}

function secondaryLine(member: Membership, user?: User): string {
  const parts = [user?.department, user?.team].filter((part): part is string =>
    Boolean(part),
  );
  const joined = formatJoinedMonth(member.joinedAt);
  if (joined) parts.push(`joined ${joined}`);
  return parts.join(" · ");
}

export function MemberRow({
  member,
  user,
  isYou,
  isDisabled,
  errorMessage,
  onChangeRole,
}: Readonly<MemberRowProps>) {
  const name = user?.displayName ?? member.userId;
  const meta = secondaryLine(member, user);

  return (
    <li className="border-border flex min-h-16 flex-col justify-center gap-1 border-t py-3">
      <div className="flex items-center gap-3">
        <MemberAvatar
          name={name}
          hue={userHue(member.userId)}
          subject={member.userId}
          shape="circle"
          src={user?.avatarUrl ?? null}
        />
        <div className="flex min-w-0 flex-col">
          <span className="text-foreground flex items-center gap-2 font-semibold">
            <MemberLabel name={name} status={statusOf(user)} />
            {isYou && (
              <span className="text-muted-foreground font-normal">Me</span>
            )}
          </span>
          {meta && (
            <span className="text-muted-foreground text-sm">{meta}</span>
          )}
        </div>
        <div className="ml-auto flex items-center gap-2">
          <RoleSwitch
            role={member.role}
            label={name}
            isDisabled={isDisabled}
            onChange={onChangeRole}
          />
          <MemberActions userId={member.userId} name={name} />
        </div>
      </div>
      {errorMessage && (
        <p role="alert" className="text-danger-ink pl-12 text-xs">
          {errorMessage}
        </p>
      )}
    </li>
  );
}
