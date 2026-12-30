import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { HandbackOutcome } from "@/cloud/features/sso/ui/steps/ConnectHandbackResult";

describe("HandbackOutcome", () => {
  it("lets the read back addresses wrap only after their separators", () => {
    // when
    render(
      <HandbackOutcome
        isReading={false}
        failure={null}
        parsed={{
          entityId: "https://idp.acme.example/saml",
          ssoUrl: "https://idp.acme.example/sso/redirect",
          signingCertificates: ["MIIC"],
        }}
      />,
    );

    // then
    expect(screen.getByText("https://idp.acme.example/saml").innerHTML).toBe(
      "https://<wbr>idp.<wbr>acme.<wbr>example/<wbr>saml",
    );
    expect(
      screen.getByText("https://idp.acme.example/sso/redirect"),
    ).toHaveClass("wrap-anywhere");
  });
});
