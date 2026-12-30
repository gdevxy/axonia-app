import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { Checkbox } from "@/components/ui/Checkbox";

describe("Checkbox", () => {
  it("is named by its label and shows whether it is checked", () => {
    // given / when
    render(<Checkbox label="Reset the invite link" isSelected />);

    // then
    expect(
      screen.getByRole("checkbox", { name: "Reset the invite link" }),
    ).toBeChecked();
  });

  it("reports the next value when its label is pressed", async () => {
    // given
    const onChange = vi.fn();
    render(<Checkbox label="Reset" isSelected onChange={onChange} />);

    // when
    await userEvent.click(screen.getByText("Reset"));

    // then
    expect(onChange).toHaveBeenCalledExactlyOnceWith(false);
  });
});
