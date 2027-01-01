import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { signOutOfTest } from "@/test/access-token";
import { bodyOf, jsonResponse } from "@/test/fetch";

import { renderInCompany, requestsOf } from "../company.test-helpers";
import { RenameCompany } from "./RenameCompany";

const PUT = "PUT /axonia/companies/current/name";
const ORGANIZATION = "GET /axonia/organizations/current";

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

async function openDialog() {
  await userEvent.click(
    await screen.findByRole("button", { name: "Rename company" }),
  );
  return screen.getByRole("textbox", { name: /Company/ });
}

async function typeName(name: string) {
  const field = await openDialog();
  await userEvent.clear(field);
  await userEvent.type(field, name);
}

const submit = () => screen.getByRole("button", { name: "Rename" });

describe("RenameCompany", () => {
  it("renames the company and reads it again", async () => {
    // given
    const { spy } = renderInCompany(<RenameCompany />, {
      routes: { [PUT]: jsonResponse(null, 204) },
    });
    await typeName(" Southwind ");

    // when
    await userEvent.click(submit());

    // then
    await waitFor(() =>
      expect(screen.queryByRole("dialog")).not.toBeInTheDocument(),
    );
    const requests = requestsOf(spy);
    expect(bodyOf(spy, requests.indexOf(PUT))).toEqual({ name: "Southwind" });
    expect(requests.lastIndexOf(ORGANIZATION)).toBeGreaterThan(
      requests.indexOf(PUT),
    );
  });

  it("is sent with Enter", async () => {
    // given
    const { spy } = renderInCompany(<RenameCompany />, {
      routes: { [PUT]: jsonResponse(null, 204) },
    });

    // when
    await typeName("Southwind{Enter}");

    // then
    await waitFor(() => expect(requestsOf(spy)).toContain(PUT));
  });

  it("waits for another name", async () => {
    // given
    const { spy } = renderInCompany(<RenameCompany />);

    // when
    const field = await openDialog();

    // then
    expect(field).toHaveValue("Northwind");
    expect(submit()).toBeDisabled();
    await userEvent.type(field, "  {Enter}");
    expect(submit()).toBeDisabled();
    await userEvent.clear(field);
    expect(submit()).toBeDisabled();
    expect(requestsOf(spy)).not.toContain(PUT);
  });

  it("says that only an Owner can when refused, and keeps what was typed", async () => {
    // given
    renderInCompany(<RenameCompany />, {
      routes: { [PUT]: jsonResponse({}, 403) },
    });
    await typeName("Southwind");

    // when
    await userEvent.click(submit());

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Only an Owner can do this.",
    );
    expect(screen.getByRole("textbox")).toHaveValue("Southwind");
  });

  it("is absent for everybody else", async () => {
    // when
    const { container, spy } = renderInCompany(<RenameCompany />, {
      permissions: ["invite:write"],
    });

    // then
    await waitFor(() => expect(requestsOf(spy)).toContain(ORGANIZATION));
    expect(container).toBeEmptyDOMElement();
  });

  it("is absent in a community", async () => {
    // when
    const { container, spy } = renderInCompany(<RenameCompany />, {
      organization: { id: "guild", name: "Platform Guild", kind: "HUB" },
    });

    // then
    await waitFor(() => expect(requestsOf(spy)).toContain(ORGANIZATION));
    expect(container).toBeEmptyDOMElement();
  });
});
