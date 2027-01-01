import { ArrowLeft } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";

import { PAGE_FRAME } from "@/components/patterns/page-frame";
import { PageHeader } from "@/components/patterns/PageHeader";
import { ThemeToggle } from "@/components/patterns/ThemeToggle";
import { Avatar } from "@/components/ui/Avatar";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { cn } from "@/lib/cn";

import type { HousedCommunity } from "./CompanyHome";
import { convertEntryPath } from "./conversion-paths";

const GUTTER = "px-4 md:px-6 lg:px-8";

/** A page of its own, outside the shells, whose one way out leads back to where it was entered. */
export function ConvertFrame({
  communityId,
  community,
  children,
}: Readonly<{
  communityId: string;
  community: HousedCommunity;
  children: ReactNode;
}>) {
  return (
    <div className="flex min-h-full flex-col">
      <header className={cn("flex h-16 items-center gap-1.5", GUTTER)}>
        <Link
          to={convertEntryPath(communityId)}
          className="text-foreground hover:bg-surface-sunken focus-visible:ring-focus-ring -ml-3 inline-flex min-h-11 items-center gap-2 rounded-full px-3 font-medium transition-colors outline-none focus-visible:ring-2"
        >
          <ArrowLeft size={20} aria-hidden className="text-muted-foreground" />
          Community settings
        </Link>
        <span className="flex-1" />
        <ThemeToggle />
        <AccountMenu />
      </header>
      <main
        className={cn(
          "mx-auto flex w-full flex-1 flex-col gap-10 pt-6 lg:pt-10 lg:pb-16",
          GUTTER,
          PAGE_FRAME,
        )}
      >
        <PageHeader
          title="Make this a company space"
          description={
            <span className="text-foreground flex items-center gap-3 font-medium">
              <Avatar
                name={community.name}
                hue={community.hue}
                src={community.badgeUrl}
              />
              <span className="min-w-0 wrap-anywhere">{community.name}</span>
            </span>
          }
        />
        {children}
      </main>
    </div>
  );
}
