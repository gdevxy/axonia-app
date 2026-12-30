import type { ReactNode } from "react";
import { Fragment, useState } from "react";
import { Link, useLocation } from "react-router-dom";

import type { NavGroup } from "@/components/patterns/nav-types";
import type { ShellChrome } from "@/components/patterns/shell-chrome";
import {
  groupHeaderClass,
  isItemActive,
  isPathActive,
  sheetLinkClass,
  tabClass,
} from "@/components/patterns/shell-nav";
import { Dialog } from "@/components/ui/Dialog";
import { cn } from "@/lib/cn";

export type ShellTab =
  | {
      kind: "link";
      to: string;
      icon: ReactNode;
      label: string;
      end?: boolean;
      owns?: readonly string[];
    }
  | {
      kind: "menu";
      key: string;
      icon: ReactNode;
      label: string;
      isActive: boolean;
      sheetTitle: string;
      groups: ReadonlyArray<NavGroup>;
    }
  | {
      /** A control that acts instead of going somewhere; it may draw nothing. */
      kind: "action";
      key: string;
      action: ReactNode;
    };

type MenuTab = Extract<ShellTab, { kind: "menu" }>;
type LinkTab = Extract<ShellTab, { kind: "link" }>;

/** A link tab matches its own page only, unless it says otherwise. */
function isTabActive(tab: LinkTab, pathname: string): boolean {
  return isPathActive(tab.to, pathname, tab.end ?? true, tab.owns ?? []);
}

function MenuSheetContent({
  menu,
  close,
}: Readonly<{ menu: MenuTab; close: () => void }>) {
  const { pathname } = useLocation();
  return (
    <nav aria-label={menu.sheetTitle} className="flex flex-col gap-4">
      {menu.groups.map((group) => (
        <div key={group.label} className="flex flex-col gap-1">
          {menu.groups.length > 1 && (
            <p className={groupHeaderClass}>{group.label}</p>
          )}
          {group.items.map((item) => (
            <Link
              key={item.to}
              to={item.to}
              aria-current={isItemActive(item, pathname) ? "page" : undefined}
              onClick={close}
              className={sheetLinkClass({
                isActive: isItemActive(item, pathname),
              })}
            >
              {item.icon}
              <span>{item.label}</span>
            </Link>
          ))}
        </div>
      ))}
    </nav>
  );
}

function LinkCell({
  tab,
  pathname,
}: Readonly<{ tab: LinkTab; pathname: string }>) {
  const isActive = isTabActive(tab, pathname);
  return (
    <Link
      to={tab.to}
      aria-current={isActive ? "page" : undefined}
      className={tabClass({ isActive })}
    >
      {tab.icon}
      <span>{tab.label}</span>
    </Link>
  );
}

/** The bar at the foot of a narrow screen. Link tabs navigate; menu tabs open a sheet listing
 *  their sections, with group headers only when there is more than one group. */
export function ShellTabBar({
  ariaLabel,
  testId,
  tabs,
  chrome,
}: Readonly<{
  ariaLabel: string;
  testId: string;
  tabs: ReadonlyArray<ShellTab>;
  chrome?: ShellChrome;
}>) {
  const { pathname } = useLocation();
  const [openMenu, setOpenMenu] = useState<string | null>(null);
  const menus = tabs.filter((tab): tab is MenuTab => tab.kind === "menu");

  return (
    <>
      <nav
        {...chrome}
        aria-label={ariaLabel}
        data-testid={testId}
        className="border-border bg-background fixed inset-x-0 bottom-0 z-10 flex items-center justify-around border-t px-1 pt-1.5 pb-[max(0.375rem,env(safe-area-inset-bottom))] lg:hidden"
      >
        {tabs.map((tab) => {
          if (tab.kind === "action") {
            return <Fragment key={tab.key}>{tab.action}</Fragment>;
          }
          if (tab.kind === "link") {
            return <LinkCell key={tab.to} tab={tab} pathname={pathname} />;
          }
          return (
            <button
              key={tab.key}
              type="button"
              onClick={() => setOpenMenu(tab.key)}
              aria-haspopup="dialog"
              aria-expanded={openMenu === tab.key}
              className={cn(
                tabClass({ isActive: tab.isActive }),
                "cursor-pointer",
              )}
            >
              {tab.icon}
              <span>{tab.label}</span>
            </button>
          );
        })}
      </nav>

      {menus.map((menu) => (
        <Dialog
          key={menu.key}
          isOpen={openMenu === menu.key}
          onOpenChange={(open) => setOpenMenu(open ? menu.key : null)}
          title={menu.sheetTitle}
        >
          {({ close }) => <MenuSheetContent menu={menu} close={close} />}
        </Dialog>
      ))}
    </>
  );
}
