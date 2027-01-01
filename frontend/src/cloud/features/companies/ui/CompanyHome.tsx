import { Avatar } from "@/components/ui/Avatar";

export type HousedCommunity = Readonly<{
  name: string;
  hue: string;
  badgeUrl: string | null;
}>;

/** A company's walls around its first community. A picture: the words beside it say the same. */
export function CompanyHome({
  companyName,
  community,
}: Readonly<{ companyName: string; community: HousedCommunity }>) {
  return (
    <div
      aria-hidden
      className="relative flex flex-col items-center gap-5 px-6 py-8 text-center"
    >
      <div
        data-ceremony-part="walls"
        className="bg-surface border-primary/55 absolute inset-0 rounded-[1.25rem] border-2 shadow-[0_0_2.5rem_color-mix(in_srgb,var(--primary)_22%,transparent)]"
      />
      <p
        data-ceremony-part="company"
        className="font-display text-foreground relative text-2xl font-semibold tracking-[-0.025em] wrap-anywhere"
      >
        {companyName}
      </p>
      <div
        data-ceremony-part="community"
        className="relative flex items-center gap-3"
      >
        <Avatar
          name={community.name}
          hue={community.hue}
          src={community.badgeUrl}
          className="size-11"
        />
        {community.name !== companyName && (
          <span className="text-foreground min-w-0 text-base font-medium wrap-anywhere">
            {community.name}
          </span>
        )}
      </div>
    </div>
  );
}
