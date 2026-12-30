import type { CSSProperties, ReactNode } from "react";
import { Link, type LinkProps } from "react-router-dom";

import { cn } from "@/lib/cn";

interface ListRowBaseProps {
  title: ReactNode;
  meta?: string;
  leading?: ReactNode;
  trailing?: ReactNode;
  action?: ReactNode;
  accent?: string;
  /** Puts the trailing part under the title on a phone, for one too wide to stand beside it. */
  stacked?: boolean;
  className?: string;
  linkProps?: Pick<LinkProps, "onClick" | "onPointerEnter" | "onFocus">;
}

type ListRowProps = ListRowBaseProps &
  ({ href: string; onPress?: never } | { onPress: () => void; href?: never });

const ROW_SHELL_CLASS = cn(
  "group border-border relative flex w-full items-center border-t transition-colors hover:bg-surface-sunken/60",
  "before:pointer-events-none before:absolute before:inset-y-3 before:left-0 before:w-1 before:rounded-full before:bg-[var(--k)] before:opacity-0 before:transition-opacity hover:before:opacity-100",
);

const ROW_CLASS = cn(
  ROW_SHELL_CLASS,
  "cursor-pointer min-h-16 gap-4 px-4 py-3.5 text-left outline-none focus-visible:ring-focus-ring focus-visible:ring-2",
);

const ACTION_ROW_CLASS = cn(
  ROW_SHELL_CLASS,
  "flex-wrap gap-x-3 gap-y-1 pr-4 has-[[data-row-link]:focus-visible]:ring-focus-ring has-[[data-row-link]:focus-visible]:ring-2",
);

const ACTION_LINK_CLASS =
  "flex min-w-0 flex-1 cursor-pointer items-center min-h-16 gap-4 py-3.5 pl-4 text-left outline-none";

interface BodyProps {
  title: ReactNode;
  meta: string | undefined;
  leading: ReactNode | undefined;
  trailing: ReactNode | undefined;
  stacked: boolean;
}

function Body({
  title,
  meta,
  leading,
  trailing,
  stacked,
}: Readonly<BodyProps>) {
  return (
    <>
      {leading}
      <span className={cn("flex min-w-0 flex-col", stacked && "flex-1")}>
        <span className="text-foreground truncate text-base font-semibold">
          {title}
        </span>
        {meta && <span className="text-muted-foreground text-sm">{meta}</span>}
      </span>
      {trailing && (
        <span
          className={cn(
            "flex",
            stacked ? "w-full pl-13 sm:ml-auto sm:w-auto sm:pl-0" : "ml-auto",
          )}
        >
          {trailing}
        </span>
      )}
    </>
  );
}

export function ListRow({
  title,
  meta,
  leading,
  trailing,
  action,
  accent = "var(--primary)",
  stacked = false,
  className,
  linkProps,
  ...activation
}: Readonly<ListRowProps>) {
  const style = { "--k": accent } as CSSProperties;
  const body = (
    <Body
      title={title}
      meta={meta}
      leading={leading}
      trailing={trailing}
      stacked={stacked}
    />
  );

  if (action !== undefined) {
    return (
      <div style={style} className={cn(ACTION_ROW_CLASS, className)}>
        {"href" in activation ? (
          <Link
            to={activation.href}
            {...linkProps}
            data-row-link
            className={ACTION_LINK_CLASS}
          >
            {body}
          </Link>
        ) : (
          <button
            type="button"
            onClick={activation.onPress}
            data-row-link
            className={ACTION_LINK_CLASS}
          >
            {body}
          </button>
        )}
        <div className="contents">{action}</div>
      </div>
    );
  }

  const rowClass = cn(
    ROW_CLASS,
    stacked && "flex-wrap gap-y-2 sm:flex-nowrap",
    className,
  );
  return "href" in activation ? (
    <Link
      to={activation.href}
      {...linkProps}
      style={style}
      className={rowClass}
    >
      {body}
    </Link>
  ) : (
    <button
      type="button"
      onClick={activation.onPress}
      style={style}
      className={rowClass}
    >
      {body}
    </button>
  );
}
