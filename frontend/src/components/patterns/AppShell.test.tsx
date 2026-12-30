import { act, fireEvent, render, screen } from "@testing-library/react";
import {
  createMemoryRouter,
  Link,
  Outlet,
  RouterProvider,
} from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { AppShell } from "@/components/patterns/AppShell";

vi.mock("@/features/identity/ui/AccountMenu", () => ({
  AccountMenu: () => null,
}));

const shell = (name: "community" | "global", to: string) => (
  <AppShell
    key={name}
    shell={name}
    identity={<Link to={to}>leave</Link>}
    places={{ label: "Places", items: [] }}
    tabs={[]}
    tabsAriaLabel="Places"
    mainClassName=""
  >
    <p>{name}</p>
  </AppShell>
);

function renderApp() {
  const store = new NerveStore();
  const light = vi.fn();
  store.onDim(light);
  const router = createMemoryRouter(
    [
      {
        element: (
          <NerveContext value={store}>
            <Outlet />
          </NerveContext>
        ),
        children: [
          { path: "/guild", element: shell("community", "/all") },
          { path: "/all", element: shell("global", "/guild") },
          { path: "/waiting", element: <p>Loading</p> },
        ],
      },
    ],
    { initialEntries: ["/guild"] },
  );
  render(<RouterProvider router={router} />);
  return { light, router };
}

function scrollAway() {
  const main = screen.getByRole("main");
  main.scrollTop = 400;
  fireEvent.scroll(main);
}

afterEach(() => vi.restoreAllMocks());

it("lights the picture for a new shell, which stands at its top", () => {
  // given
  const { light } = renderApp();
  scrollAway();
  expect(light).toHaveBeenLastCalledWith(0);

  // when
  fireEvent.click(screen.getByRole("link", { name: "leave" }));

  // then
  expect(screen.getByText("global")).toBeInTheDocument();
  expect(light).toHaveBeenLastCalledWith(1);
});

it("lights it for a page that waits outside every shell", async () => {
  // given
  const { light, router } = renderApp();
  scrollAway();

  // when
  await act(() => router.navigate("/waiting"));

  // then
  expect(light).toHaveBeenLastCalledWith(1);
});

it("keeps it dark for a shell that comes back where it was scrolled", async () => {
  // given
  const { light, router } = renderApp();
  scrollAway();
  await act(() => router.navigate("/all"));

  // when
  await act(() => router.navigate(-1));

  // then
  expect(screen.getByRole("main").scrollTop).toBe(400);
  expect(light).toHaveBeenLastCalledWith(0);
});
