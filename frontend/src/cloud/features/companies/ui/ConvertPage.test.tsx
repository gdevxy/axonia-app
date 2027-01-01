import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { deferred } from "@/test/deferred";
import { jsonResponse } from "@/test/fetch";

import { requestsOf } from "../company.test-helpers";
import {
  AMARA,
  candidate,
  CONVERSION,
  conversionOf,
  GUILD,
  JONAS,
  renderConvertPage,
  ROBIN,
} from "../conversion.test-helpers";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));
vi.mock("./CompanyCeremony", () => ({
  CompanyCeremony: ({ companyName }: { companyName: string }) => (
    <p>{companyName} ceremony</p>
  ),
}));

const POST = `POST ${CONVERSION}`;
const CONVERTED = {
  id: "guild-id",
  name: "Northwind",
  communitySlug: "guild-id",
};
const LATE = candidate("late", "Late Comer");

const mainButton = () =>
  screen.findByRole("button", { name: "Make it a company space" });
const press = async (name: string) =>
  userEvent.click(await screen.findByRole("button", { name }));
const posts = (spy: ReturnType<typeof renderConvertPage>["spy"]) =>
  requestsOf(spy).filter((request) => request.startsWith("POST"));
const sent = (spy: ReturnType<typeof renderConvertPage>["spy"], nth = 0) => {
  const bodies = spy.mock.calls.flatMap(([, init]) =>
    init?.method === "POST" ? [JSON.parse(init.body as string) as unknown] : [],
  );
  return bodies[nth];
};
const rowOf = (name: string) =>
  within(screen.getByText(name).closest("li") as HTMLElement);

const membersChanged = (...members: Parameters<typeof conversionOf>[0]) =>
  jsonResponse({ status: 409, code: "members_changed", members }, 409);

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("ConvertPage", () => {
  it("starts from the community's name and lists everybody, newest first", async () => {
    // when
    renderConvertPage();

    // then
    expect(await screen.findByLabelText("Company")).toHaveValue(
      "Platform Guild",
    );
    const names = screen
      .getAllByRole("listitem")
      .map(({ textContent }) => textContent)
      .filter((text) => /Amara|Jonas|Robin/.test(text));
    expect(names.map((text) => /Amara|Jonas|Robin/.exec(text)?.[0])).toEqual([
      "Amara",
      "Jonas",
      "Robin",
    ]);
  });

  it.each([
    ["PUBLIC", 1],
    ["PRIVATE", 0],
  ] as const)("speaks of Discover in a %s community", async (kind, times) => {
    // when
    renderConvertPage({ [CONVERSION]: conversionOf([ROBIN], kind) });

    // then
    await mainButton();
    expect(
      screen.queryAllByText("Leaves Discover, and its public page closes"),
    ).toHaveLength(times);
  });

  it("removes nobody before the button", async () => {
    // given
    const { spy } = renderConvertPage({ [POST]: CONVERTED });

    // when
    await press("Remove Jonas Lind");

    // then
    expect(
      screen.getByRole("button", { name: "Keep Jonas Lind" }),
    ).toBeVisible();
    expect(requestsOf(spy).every((request) => request.startsWith("GET"))).toBe(
      true,
    );

    // when
    await userEvent.click(await mainButton());

    // then
    await waitFor(() =>
      expect(sent(spy)).toEqual({
        companyName: "Platform Guild",
        seen: ["amara", "jonas", "sub-1"],
        removed: ["jonas"],
      }),
    );
  });

  it("offers the Owner who converts no way to remove themselves", async () => {
    // when
    renderConvertPage();

    // then
    await mainButton();
    expect(rowOf("Robin Vale").queryByRole("button")).toBeNull();
  });

  it("marks who is new and keeps the marks", async () => {
    // given
    const answers = [
      () => membersChanged(LATE, AMARA, JONAS, ROBIN),
      () => jsonResponse(CONVERTED),
    ];
    const { spy } = renderConvertPage({ [POST]: () => answers.shift()?.() });
    await press("Remove Jonas Lind");

    // when
    await userEvent.click(await mainButton());

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Late Comer joined in the meantime. Nothing has changed yet.",
    );
    expect(rowOf("Late Comer").getByText("New")).toBeVisible();
    expect(screen.getAllByText("New")).toHaveLength(1);
    expect(
      screen.getByRole("button", { name: "Keep Jonas Lind" }),
    ).toBeVisible();

    // when
    await userEvent.click(await mainButton());

    // then
    await screen.findByText("Northwind ceremony");
    expect(sent(spy, 1)).toMatchObject({
      seen: ["late", "amara", "jonas", "sub-1"],
      removed: ["jonas"],
    });
  });

  it("says nothing changed at the button, and can be pressed again", async () => {
    // given
    const { spy } = renderConvertPage({
      [POST]: () => jsonResponse({ status: 500 }, 500),
    });

    // when
    await userEvent.click(await mainButton());

    // then
    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Nothing has changed.");
    expect(alert.parentElement?.parentElement).toContainElement(
      await mainButton(),
    );

    // when
    await userEvent.click(await mainButton());

    // then
    await waitFor(() => expect(posts(spy)).toHaveLength(2));
  });

  it("converts once when pressed twice", async () => {
    // given
    const answer = deferred<Response>();
    const { spy } = renderConvertPage();
    const button = await mainButton();
    const answerReads = spy.getMockImplementation();
    spy.mockImplementation((input, init) =>
      init?.method === "POST"
        ? answer.promise
        : (answerReads?.(input, init) ?? answer.promise),
    );

    // when
    act(() => {
      button.click();
      button.click();
    });

    // then
    await waitFor(() => expect(posts(spy)).toHaveLength(1));
    answer.resolve(jsonResponse(CONVERTED));
    await screen.findByText("Northwind ceremony");
    expect(posts(spy)).toHaveLength(1);
  });

  it("searches a long list", async () => {
    // given
    const crowd = Array.from({ length: 7 }, (_, index) =>
      candidate(`p${String(index)}`, `Person ${String(index)}`),
    );
    renderConvertPage({ [CONVERSION]: conversionOf([...crowd, ROBIN]) });

    // when
    await userEvent.type(await screen.findByLabelText("Search people"), "n 3");

    // then
    expect(screen.getByText("Person 3")).toBeVisible();
    expect(screen.queryByText("Person 4")).toBeNull();
  });

  it("needs no search for a short list", async () => {
    // when
    renderConvertPage();

    // then
    await mainButton();
    expect(screen.queryByLabelText("Search people")).toBeNull();
  });

  it("asks for a company name", async () => {
    // given
    renderConvertPage();

    // when
    await userEvent.clear(await screen.findByLabelText("Company"));

    // then
    expect(await mainButton()).toBeDisabled();
  });

  it("leads somebody who is no Owner back to the community", async () => {
    // when
    renderConvertPage({}, []);

    // then
    expect(
      await screen.findByText("at /communities/guild-id"),
    ).toBeInTheDocument();
  });

  it("leads out of a company, which cannot be converted again", async () => {
    // when
    renderConvertPage({}, undefined, { ...GUILD, kind: "ENTERPRISE" });

    // then
    expect(await screen.findByText("at /communities")).toBeInTheDocument();
  });

  it("offers a retry when the members cannot be read", async () => {
    // when
    renderConvertPage({ [CONVERSION]: () => jsonResponse({}, 500) });

    // then
    expect(
      await screen.findByRole("button", { name: "Try again" }),
    ).toBeVisible();
  });
});
