import { describe, expect, it } from "vitest";

import { hubSchema, publicHubSummarySchema } from "./hub";

describe("hub schemas", () => {
  it("parses a public hub with an address", () => {
    const hub = hubSchema.parse({
      id: "01hzid",
      address: "rust",
      name: "Rust",
      visibility: "PUBLIC",
      tagline: null,
      memberCount: 1,
    });
    expect(hub.id).toBe("01hzid");
    expect(hub.address).toBe("rust");
  });

  it("parses a private hub with a null address", () => {
    const hub = hubSchema.parse({
      id: "01hzid",
      address: null,
      name: "Secret",
      visibility: "PRIVATE",
      tagline: null,
      memberCount: 1,
    });
    expect(hub.address).toBeNull();
  });

  it("parses a public hub summary with id + address", () => {
    const summary = publicHubSummarySchema.parse({
      id: "01hzid",
      address: "rust",
      name: "Rust",
      tagline: null,
      memberCount: 1,
    });
    expect(summary.id).toBe("01hzid");
    expect(summary.address).toBe("rust");
  });
});
