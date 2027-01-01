import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { pendingCeremony } from "@/features/community/api/ceremony-handoff";
import { deferred } from "@/test/deferred";
import { bodyOf, jsonResponse } from "@/test/fetch";
import { renderInQueryClient } from "@/test/query-client";

import { CreateHubDialog } from "./CreateHubDialog";

const signinRedirect = vi.hoisted(() => vi.fn(() => Promise.resolve()));
vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
vi.mock("@/features/community/ui/ceremony/lazy-ceremonies", () => ({
  preloadHeroCeremony: vi.fn(),
}));

const onOpenChange = vi.fn();

const COMMUNITY = {
  choice: /Everyone/,
  fields: { Name: "Rust" },
  sent: { name: "Rust", visibility: "PUBLIC" },
  created: {
    id: "rust",
    address: "rust",
    name: "Rust",
    visibility: "PUBLIC",
    tagline: null,
    memberCount: 1,
  },
};
const COMPANY = {
  choice: /A company/,
  fields: { Company: "Northwind", "First community": "Platform Guild" },
  sent: { name: "Northwind", communityName: "Platform Guild" },
  created: { id: "nw", name: "Northwind", communitySlug: "platform-guild" },
};

type Subject = typeof COMMUNITY | typeof COMPANY;

const pressCreate = () =>
  userEvent.click(screen.getByRole("button", { name: "Create" }));

/** Two presses, the second before the first one has drawn anything. */
function pressCreateTwice() {
  const button = screen.getByRole("button", { name: "Create" });
  act(() => {
    button.click();
    button.click();
  });
  return Promise.resolve();
}

/** Presses Create and leaves the answer to the test. */
async function create({ choice, fields }: Subject, press = pressCreate) {
  const answer = deferred<Response>();
  const spy = vi.spyOn(globalThis, "fetch").mockReturnValue(answer.promise);
  const view = renderInQueryClient(
    <CreateHubDialog isOpen onOpenChange={onOpenChange} />,
  );
  await userEvent.click(screen.getByRole("radio", { name: choice }));
  for (const [label, text] of Object.entries(fields)) {
    await userEvent.type(screen.getByLabelText(label), text);
  }
  await press();
  await waitFor(() => expect(spy).toHaveBeenCalled());
  return { answer, spy, ...view };
}

const entered = (id: string) =>
  waitFor(() =>
    expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
      scope: `openid profile email organization:${id}`,
      state: { returnTo: "/" },
    }),
  );

beforeEach(() => vi.clearAllMocks());

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  sessionStorage.clear();
});

describe.each([
  ["a community", COMMUNITY],
  ["a company", COMPANY],
])("while %s is being created", (_, subject) => {
  it("sends it once and enters it", async () => {
    // given
    const { answer, spy } = await create(subject);

    // when
    answer.resolve(jsonResponse(subject.created, 201));

    // then
    await entered(subject.created.id);
    expect(spy).toHaveBeenCalledOnce();
    expect(bodyOf(spy)).toEqual(subject.sent);
  });

  it("holds the dialog and the choice", async () => {
    // given
    await create(subject);

    // when
    await userEvent.keyboard("{Escape}");
    await userEvent.click(document.body);

    // then
    expect(onOpenChange).not.toHaveBeenCalled();
    expect(screen.getByRole("button", { name: "Cancel" })).toBeDisabled();
    for (const choice of screen.getAllByRole("radio")) {
      expect(choice).toBeDisabled();
    }
  });

  it("shows Create at work, which a second press leaves alone", async () => {
    // given
    const { spy } = await create(subject);
    const button = screen.getByRole("button", { name: /Create/ });

    // when
    await userEvent.click(button);

    // then
    expect(button).toHaveAttribute("data-pending", "true");
    expect(button).toHaveFocus();
    expect(spy).toHaveBeenCalledOnce();
  });

  it("is sent once by two presses at once", async () => {
    // when
    const { answer, spy } = await create(subject, pressCreateTwice);
    answer.resolve(jsonResponse(subject.created, 201));

    // then
    await entered(subject.created.id);
    expect(spy).toHaveBeenCalledOnce();
  });

  it("can be tried again after a refusal", async () => {
    // given
    const { answer, spy } = await create(subject);
    answer.resolve(jsonResponse({ code: "owned_spaces_limit" }, 409));
    await screen.findByRole("alert");

    // when
    spy.mockResolvedValue(jsonResponse(subject.created, 201));
    await pressCreate();

    // then
    await entered(subject.created.id);
    expect(spy).toHaveBeenCalledTimes(2);
  });

  it("still enters it when the page has gone", async () => {
    // given
    const { answer, unmount } = await create(subject);
    unmount();

    // when
    answer.resolve(jsonResponse(subject.created, 201));

    // then
    await entered(subject.created.id);
  });

  it("lets go with the reason when refused, and starts afresh after that", async () => {
    // given
    const { answer } = await create(subject);

    // when
    answer.resolve(jsonResponse({ code: "owned_spaces_limit" }, 409));

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "This account has reached the limit of communities and companies. Deleting one makes room.",
    );
    expect(signinRedirect).not.toHaveBeenCalled();
    await userEvent.click(
      screen.getByRole("radio", { name: /A private group/ }),
    );
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onOpenChange).toHaveBeenCalledExactlyOnceWith(false);
  });
});

it("a new community is born on arrival", async () => {
  // given
  const { answer } = await create(COMMUNITY);

  // when
  answer.resolve(jsonResponse(COMMUNITY.created, 201));

  // then
  await entered("rust");
  expect(pendingCeremony("rust")).toBe("birth");
});
