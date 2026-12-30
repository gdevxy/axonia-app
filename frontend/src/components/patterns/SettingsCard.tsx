import type { ReactNode } from "react";

import { SectionTitle } from "@/components/ui/SectionTitle";

interface SettingsCardProps {
  title: string;
  action?: ReactNode;
  children: ReactNode;
}

/**
 * A settings section: a heading over rows separated by hairlines, on the open page.
 */
export function SettingsCard({
  title,
  action,
  children,
}: Readonly<SettingsCardProps>) {
  return (
    <section className="flex flex-col">
      <header className="flex items-center justify-between gap-3 pb-4">
        <SectionTitle>{title}</SectionTitle>
        {action}
      </header>
      <SettingsDivider />
      {children}
    </section>
  );
}

export function SettingsDivider() {
  return <div className="bg-border h-px" aria-hidden />;
}

export function SettingsRow({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <div className="flex min-h-16 items-center gap-4 py-4">{children}</div>
  );
}

export function SettingsFooter({
  children,
}: Readonly<{ children: ReactNode }>) {
  return <div className="flex justify-end pt-4">{children}</div>;
}
