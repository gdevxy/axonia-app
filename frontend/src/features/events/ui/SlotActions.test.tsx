import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { SlotActions } from "@/features/events/ui/SlotActions";

const baseProps = {
  removePending: false,
  onEdit: vi.fn(),
  onRemove: vi.fn(),
};

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

describe("SlotActions - management gating", () => {
  it("shows Edit and Remove to a presenter or a schedule manager", () => {
    render(<SlotActions {...baseProps} canManageSlot />);
    expect(screen.getByLabelText("Edit talk")).toBeInTheDocument();
    expect(screen.getByLabelText("Remove talk")).toBeInTheDocument();
  });

  it("hides management actions from a plain member", () => {
    render(<SlotActions {...baseProps} canManageSlot={false} />);
    expect(screen.queryByLabelText("Edit talk")).not.toBeInTheDocument();
    expect(screen.queryByLabelText("Remove talk")).not.toBeInTheDocument();
  });
});

describe("SlotActions - interactions", () => {
  it("calls onEdit when the edit button is pressed", async () => {
    const onEdit = vi.fn();
    render(<SlotActions {...baseProps} canManageSlot onEdit={onEdit} />);
    await user.click(screen.getByLabelText("Edit talk"));
    expect(onEdit).toHaveBeenCalledOnce();
  });

  it("calls onRemove when the remove button is pressed", async () => {
    const onRemove = vi.fn();
    render(<SlotActions {...baseProps} canManageSlot onRemove={onRemove} />);
    await user.click(screen.getByLabelText("Remove talk"));
    expect(onRemove).toHaveBeenCalledOnce();
  });

  it("disables the remove button while a removal is pending", () => {
    render(<SlotActions {...baseProps} canManageSlot removePending />);
    expect(screen.getByLabelText("Remove talk")).toBeDisabled();
  });
});
