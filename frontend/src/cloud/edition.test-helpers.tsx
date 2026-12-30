import { render, type RenderResult } from "@testing-library/react";
import type { ReactElement, ReactNode } from "react";

import App from "@/App";
import { cloudEdition } from "@/cloud/edition";
import type { Edition, EditionSlots } from "@/edition";
import { EditionProvider } from "@/edition-context";

export function renderApp({
  edition = cloudEdition,
}: Readonly<{ edition?: Edition }> = {}): RenderResult {
  return render(<App edition={edition} />);
}

export function renderInEdition(
  ui: ReactElement,
  edition: EditionSlots = cloudEdition,
): RenderResult {
  return render(ui, {
    wrapper: function EditionWrapper({
      children,
    }: Readonly<{ children: ReactNode }>) {
      return <EditionProvider edition={edition}>{children}</EditionProvider>;
    },
  });
}
