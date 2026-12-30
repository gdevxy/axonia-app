import type { ReactNode } from "react";

interface SettingsListRowProps {
  /** The row's own content. Free to shrink, so a long value can truncate. */
  children: ReactNode;
  /** Chips and controls at the trailing edge. Held in a `flex-none` row by this component, so
   *  nothing here shrinks to make room for the body however long the body gets. */
  actions?: ReactNode;
}

/**
 * The shell a settings list row shares: a hairline above, a body that may shrink, and trailing
 * controls that may not.
 *
 * Not {@link ListRow}, which is a Link or a button - a whole-row activation surface with a hover
 * ground. These rows navigate nowhere; they state something and carry their own
 * controls, so an activation surface around them would announce a destination that is not there.
 */
export function SettingsListRow({
  children,
  actions,
}: Readonly<SettingsListRowProps>) {
  return (
    <li className="border-border flex min-h-16 flex-wrap items-center gap-x-4 gap-y-3 border-t py-4">
      <div className="min-w-0 flex-[1_1_15rem]">{children}</div>
      {/* The row owns the `flex-none` rather than trusting every caller to bring it: the
          guarantee the prop's doc makes is only worth making if it cannot be forgotten. */}
      {actions !== undefined && (
        <div className="flex flex-none items-center gap-3">{actions}</div>
      )}
    </li>
  );
}
