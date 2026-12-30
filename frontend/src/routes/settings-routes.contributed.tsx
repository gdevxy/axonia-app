import type { ReactNode } from "react";
import { Route } from "react-router-dom";

import { ACCOUNT_SETTINGS } from "@/components/patterns/settings-nav";
import type { AccountPage, EditionSlots } from "@/edition";

/** The pages an edition adds to the organization settings, registered beside the open core's. */
export function contributedSectionRoutes(
  orgBase: string,
  sections: EditionSlots["settingsSections"],
): ReactNode {
  return sections.flatMap((section) =>
    Object.entries(section.pages).map(([path, Page]) => (
      <Route key={path} path={`${orgBase}/${path}`} element={<Page />} />
    )),
  );
}

/** The pages an edition adds to the account settings. */
export function accountPageRoutes(
  base: string,
  pages: ReadonlyArray<AccountPage>,
): ReactNode {
  return pages.map(({ item, Page }) => (
    <Route
      key={item.path}
      path={`${base}/${ACCOUNT_SETTINGS}/${item.path}`}
      element={<Page />}
    />
  ));
}
