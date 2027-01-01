import { PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Avatar } from "@/components/ui/Avatar";
import { kindHue } from "@/lib/kind-hue";
import { plural } from "@/lib/plural";

interface CommunityCardHeaderProps {
  name: string;
  tagline: string | null;
  badgeUrl?: string | null;
  accentColor?: string | null;
  memberCount: number | null;
}

/** The community's card identity: mark, name, tagline, member count. The shared face of preview and invite. */
export function CommunityCardHeader({
  name,
  tagline,
  badgeUrl,
  accentColor,
  memberCount,
}: Readonly<CommunityCardHeaderProps>) {
  return (
    <header className="flex w-full flex-col items-start gap-4">
      <Avatar
        name={name}
        hue={accentColor ?? kindHue(name)}
        src={badgeUrl ?? null}
        className="size-16 text-2xl"
      />
      <PreviewTitle>{name}</PreviewTitle>
      {tagline !== null && (
        <p className="text-muted-foreground max-w-[44ch] text-lg">{tagline}</p>
      )}
      {memberCount !== null && (
        <p className="text-muted-foreground text-sm">
          {plural(memberCount, "member")}
        </p>
      )}
    </header>
  );
}
