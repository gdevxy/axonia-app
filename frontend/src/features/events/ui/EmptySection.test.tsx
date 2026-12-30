import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { EmptySection } from "@/features/events/ui/EmptySection";
import { aSection } from "@/test/session-fixture";

const LOADED = {
  isPending: false,
  data: [
    { id: 1, label: "Round Table", expectsPresenter: false },
    { id: 2, label: "Deep Dive", expectsPresenter: true },
  ],
};
const sectionTypes = vi.hoisted(() => ({ read: vi.fn() }));
vi.mock("@/features/events/api/use-section-types", () => ({
  useSectionTypes: sectionTypes.read,
}));

beforeEach(() => {
  sectionTypes.read.mockReturnValue(LOADED);
});

describe("EmptySection", () => {
  it.each([
    { sectionTypeId: 2, shaping: true, says: "No talk yet" },
    { sectionTypeId: 2, shaping: false, says: "No talk was recorded" },
    { sectionTypeId: 1, shaping: true, says: "Open discussion" },
    { sectionTypeId: null, shaping: true, says: "Open discussion" },
  ])("says $says", ({ sectionTypeId, shaping, says }) => {
    render(
      <EmptySection
        section={aSection({ sectionTypeId, slots: [] })}
        shaping={shaping}
      />,
    );

    expect(screen.getByText(says)).toBeInTheDocument();
  });

  it("claims nothing before the section types are known", () => {
    sectionTypes.read.mockReturnValue({ isPending: true, data: undefined });
    const { container } = render(
      <EmptySection section={aSection({ slots: [] })} shaping />,
    );

    expect(container.textContent?.trim()).toBe("");
  });

  it("says only that no talk is there when the section types cannot be read", () => {
    sectionTypes.read.mockReturnValue({ isPending: false, data: undefined });
    render(<EmptySection section={aSection({ slots: [] })} shaping />);

    expect(screen.getByText("No talk yet")).toBeInTheDocument();
  });
});
