import { render } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";

import { inQueryClient } from "@/test/query-client";

/** Renders something of the community "guild" under its own address, with the server stubbed. */
export function renderInGuild(ui: ReactElement) {
  const { wrapper: Client } = inQueryClient();
  return render(
    <Client>
      <MemoryRouter initialEntries={["/communities/guild/schedule"]}>
        <Routes>
          <Route path="/communities/:slug/schedule" element={ui} />
        </Routes>
      </MemoryRouter>
    </Client>,
  );
}
