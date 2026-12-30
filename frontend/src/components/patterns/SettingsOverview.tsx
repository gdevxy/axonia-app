import { ListRow } from "@/components/patterns/ListRow";
import { PageHeader } from "@/components/patterns/PageHeader";
import type { SettingsGroup } from "@/components/patterns/settings-nav";

interface SettingsOverviewProps {
  title: string;
  /** Absolute prefix the sections' relative paths hang off. */
  base: string;
  groups: ReadonlyArray<SettingsGroup>;
}

/**
 * The landing page of a settings surface, and the only settings navigation a phone gets:
 * below `md` there is no side list, so this list is how a member moves between sections. It
 * renders from the same catalogue the side list does, which is what stops the two lists drifting.
 */
export function SettingsOverview({
  title,
  base,
  groups,
}: Readonly<SettingsOverviewProps>) {
  return (
    <div className="flex flex-col gap-10">
      <PageHeader title={title} />
      {groups.map((group) => (
        <section key={group.label} className="flex flex-col gap-3">
          {groups.length > 1 && (group.chrome ?? "header") === "header" && (
            <h2 className="text-muted-foreground">{group.label}</h2>
          )}
          <div className="border-border flex flex-col border-b">
            {group.items.map((item) => (
              <ListRow
                key={item.path}
                href={`${base}/${item.path}`}
                title={item.label}
                leading={
                  <item.icon
                    size={18}
                    aria-hidden
                    className="text-muted-foreground shrink-0"
                  />
                }
              />
            ))}
          </div>
        </section>
      ))}
    </div>
  );
}
