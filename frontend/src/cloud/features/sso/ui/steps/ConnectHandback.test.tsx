import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { MetadataHandback } from "@/cloud/features/sso/ui/steps/ConnectHandback";
import { jsonResponse } from "@/test/fetch";

// Deliberately does not mock use-sso-mutations: the leak this guards against - an internal
// string (the ApiError fallback, a raw zod message, a bare "Failed to fetch") reaching the
// screen - can only be seen by driving the real gateway through a spied fetch, the way
// ConnectStep.metadata-handback.test.tsx's mocked-hook tests cannot.
//
// Nothing is pressed to set the read off: the paste itself does that, after a debounce that
// `findByRole` outlasts.

function wrapper({ children }: Readonly<{ children: ReactNode }>) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe("MetadataHandback, a read against the real gateway", () => {
  let fetchSpy: MockInstance<typeof fetch>;
  let user: ReturnType<typeof userEvent.setup>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
    user = userEvent.setup({ delay: null });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("shows the mandated sentence plus the backend's own reason", async () => {
    fetchSpy.mockResolvedValue(
      jsonResponse(
        { detail: "SAML metadata is missing an X509Certificate element" },
        400,
      ),
    );

    render(
      <MetadataHandback
        connection={ssoConnection({ protocol: "SAML" })}
        canWrite
      />,
      { wrapper },
    );

    await user.type(
      screen.getByRole("textbox", { name: "IdP metadata XML" }),
      "<EntityDescriptor/>",
    );

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/could not be read/i);
    expect(alert).toHaveTextContent(/X509Certificate/);
  });

  it("shows only the mandated sentence when the backend gives no reason", async () => {
    fetchSpy.mockResolvedValue(jsonResponse({}, 400));

    render(
      <MetadataHandback
        connection={ssoConnection({ protocol: "SAML" })}
        canWrite
      />,
      { wrapper },
    );

    await user.type(
      screen.getByRole("textbox", { name: "IdP metadata XML" }),
      "not xml",
    );

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/could not be read/i);
    expect(alert).not.toHaveTextContent(/Request to/i);
  });
});
