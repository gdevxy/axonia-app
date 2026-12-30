import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import AgentOverview from "./agent-overview.mdx";

describe("agent-overview content", () => {
  it("renders its heading", () => {
    render(<AgentOverview />);
    expect(
      screen.getByRole("heading", { name: /agent overview/i, level: 1 }),
    ).toBeInTheDocument();
  });
});
