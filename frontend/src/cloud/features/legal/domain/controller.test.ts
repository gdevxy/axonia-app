import { describe, expect, it } from "vitest";

import { SUPPORT_EMAIL } from "../../support/domain/report";
import { CONTROLLER } from "./controller";

// The identity is one record precisely so that incorporating later is a single edit rather than
// four rewritten documents. These assertions exist to keep it a record: a page that spells the
// name out in prose instead would pass a rendering test and quietly break that property.
describe("the controller record", () => {
  it("names a controller and a way to reach them", () => {
    expect(CONTROLLER.legalName).not.toHaveLength(0);
    expect(CONTROLLER.contactEmail).toContain("@");
    expect(CONTROLLER.supportEmail).toContain("@");
  });

  // The terms send people here, so an address that drifted from the one the product
  // itself offers would publish a route to a mailbox nobody reads.
  it("routes support to the same address the product offers in-app", () => {
    expect(CONTROLLER.supportEmail).toBe(SUPPORT_EMAIL);
  });

  it("declares which legal form it is, so the imprint can say the right thing", () => {
    expect(["natural-person", "company"]).toContain(CONTROLLER.form);
  });
});
