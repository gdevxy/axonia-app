import { ArrowRight } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";

interface SectionCardProps {
  title: string;
  action?: { label: string; to: string };
  children: ReactNode;
}

/** One calm part of the community home: a hairline, a name, what it holds. */
export function SectionCard({
  title,
  action,
  children,
}: Readonly<SectionCardProps>) {
  return (
    <section className="border-border border-t">
      <header className="flex items-center justify-between gap-3 pt-5 pb-2">
        <h2 className="font-display text-foreground min-w-0 text-2xl font-semibold tracking-[-0.025em] text-balance">
          {title}
        </h2>
        {action && (
          <Link
            to={action.to}
            className="text-primary-ink inline-flex shrink-0 items-center gap-1 text-sm font-medium whitespace-nowrap hover:underline"
          >
            {action.label}
            <ArrowRight size={13} />
          </Link>
        )}
      </header>
      <div className="pb-3">{children}</div>
    </section>
  );
}
