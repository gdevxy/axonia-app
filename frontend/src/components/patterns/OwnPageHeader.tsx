import type { ReactNode } from "react";

import { MemberAvatar } from "@/components/patterns/MemberAvatar";
import { PageHeader } from "@/components/patterns/PageHeader";

interface Person {
  readonly name: string;
  readonly role: string | null;
  readonly hue: string;
  readonly avatarUrl: string | null;
}

/** The head of a member's own page: what the page is, whose it is, and where they stand. */
export function OwnPageHeader({
  title,
  person,
  subject,
  standing,
  action,
  avatarRef,
  children,
}: Readonly<{
  title: string;
  person: Person;
  subject: string | null;
  /** One sentence; left out while it is not known. */
  standing?: string | undefined;
  action?: ReactNode;
  avatarRef?: ((element: HTMLElement | null) => void) | undefined;
  children?: ReactNode;
}>) {
  const { name, role, hue, avatarUrl } = person;
  return (
    <header className="flex flex-col gap-6">
      <PageHeader title={title} action={action} />
      <div className="flex items-center gap-4">
        <MemberAvatar
          name={name}
          hue={hue}
          subject={subject}
          src={avatarUrl}
          className="size-16 text-xl"
          {...(avatarRef === undefined ? {} : { ref: avatarRef })}
        />
        <div className="min-w-0">
          <p className="text-foreground text-lg font-semibold wrap-anywhere">
            {name}
          </p>
          {role !== null && <p className="text-muted-foreground">{role}</p>}
        </div>
      </div>
      {standing !== undefined && (
        <p className="font-display text-foreground max-w-[32ch] text-2xl leading-snug font-semibold tracking-[-0.025em] text-balance md:text-3xl">
          {standing}
        </p>
      )}
      {children}
    </header>
  );
}
