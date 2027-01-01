import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { CopyButton } from "@/components/ui/CopyButton";
import { stubClipboard } from "@/test/clipboard";
import { deferred } from "@/test/deferred";

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe("CopyButton", () => {
  it("shows the given text", () => {
    // when
    render(
      <CopyButton value="x" label="Copy diagnostics" text="Copy diagnostics" />,
    );

    // then
    expect(screen.getByRole("button")).toHaveTextContent("Copy diagnostics");
  });

  it("defaults to Copy", () => {
    // when
    render(<CopyButton value="x" label="Copy the link" />);

    // then
    expect(screen.getByRole("button")).toHaveTextContent(/^Copy$/);
  });

  it("comes back to the given text once the copy has been acknowledged", async () => {
    // given
    vi.useFakeTimers();
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal("navigator", { ...navigator, clipboard: { writeText } });
    render(
      <CopyButton value="x" label="Copy diagnostics" text="Copy diagnostics" />,
    );
    fireEvent.click(screen.getByRole("button"));
    await act(async () => {
      await Promise.resolve();
    });
    const acknowledged = screen.getByRole("button").textContent;

    // when
    act(() => {
      vi.advanceTimersByTime(2000);
    });

    // then
    expect(acknowledged).toBe("Copied");
    expect(screen.getByRole("button")).toHaveTextContent("Copy diagnostics");
  });
});

describe("CopyButton for text still on its way", () => {
  it("copies it once it is there", async () => {
    // given
    const writeText = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup();
    stubClipboard({ writeText });
    render(
      <CopyButton value={() => Promise.resolve("late")} label="Copy link" />,
    );

    // when
    await user.click(screen.getByRole("button"));

    // then
    expect(await screen.findByText("Copied")).toBeInTheDocument();
    expect(writeText).toHaveBeenCalledExactlyOnceWith("late");
  });

  it("starts the write within the press where the browser takes a promise", async () => {
    // given
    const items: Record<string, Promise<Blob>>[] = [];
    vi.stubGlobal(
      "ClipboardItem",
      class {
        constructor(item: Record<string, Promise<Blob>>) {
          items.push(item);
        }
      },
    );
    const write = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup();
    stubClipboard({ write });
    const text = deferred<string>();
    render(<CopyButton value={() => text.promise} label="Copy link" />);

    // when
    await user.click(screen.getByRole("button"));

    // then
    expect(write).toHaveBeenCalledOnce();
    text.resolve("late");
    const blob = await items[0]?.["text/plain"];
    expect(blob?.type).toBe("text/plain");
    expect(blob?.size).toBe("late".length);
  });

  it("says so when the text never came", async () => {
    // given
    const user = userEvent.setup();
    stubClipboard({ writeText: vi.fn() });
    render(
      <CopyButton
        value={() => Promise.reject(new Error("refused"))}
        label="Copy link"
      />,
    );

    // when
    await user.click(screen.getByRole("button"));

    // then
    expect(await screen.findByText("Copy failed")).toBeInTheDocument();
  });
});
