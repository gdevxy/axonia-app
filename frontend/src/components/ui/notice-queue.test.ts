import { afterEach, describe, expect, it, vi } from "vitest";

import { noticeStore, notify, notifyError } from "@/components/ui/notice-queue";

describe("the notice queue", () => {
  afterEach(() => noticeStore.clear());

  it("holds the last thing everybody sees, and only that", () => {
    // when
    notify("Saved");
    notify("Removed", { label: "Undo", onPress: vi.fn() });
    notifyError("Could not save.");

    // then
    const { passing, spoken } = noticeStore.read();
    expect(passing).toMatchObject({ title: "Could not save.", tone: "error" });
    expect(spoken).toBeNull();
  });

  it("keeps a place for each kind of notice", () => {
    // when
    noticeStore.raise({ title: "Offline", tone: "neutral", lasting: true });
    notifyError("Could not save.");
    notify("Saved");

    // then
    expect(noticeStore.read()).toMatchObject({
      lasting: { title: "Offline" },
      passing: { title: "Could not save." },
      spoken: { title: "Saved" },
    });
  });

  it("dismisses one notice and leaves the others", () => {
    // given
    noticeStore.raise({ title: "Offline", tone: "neutral", lasting: true });
    notifyError("Could not save.");

    // when
    noticeStore.dismiss(noticeStore.read().passing?.id ?? 0);

    // then
    expect(noticeStore.read().passing).toBeNull();
    expect(noticeStore.read().lasting?.title).toBe("Offline");
  });

  it("carries what can be undone", () => {
    // given
    const onPress = vi.fn();

    // when
    notify("Removed", { label: "Undo", onPress });

    // then
    expect(noticeStore.read().passing?.action).toEqual({
      label: "Undo",
      onPress,
    });
  });

  it("tells its listeners until they leave", () => {
    // given
    const heard = vi.fn();
    const leave = noticeStore.subscribe(heard);

    // when
    notify("One");
    leave();
    notify("Two");

    // then
    expect(heard).toHaveBeenCalledOnce();
  });

  it("clears with the page, except what lasts", () => {
    // given
    notifyError("Could not save.");

    // when
    noticeStore.leavePage();

    // then
    expect(noticeStore.read().passing).toBeNull();
    noticeStore.raise({ title: "Offline", tone: "error", lasting: true });
    noticeStore.leavePage();
    expect(noticeStore.read().lasting?.title).toBe("Offline");
  });

  it("withdraws only its own notice", () => {
    // given
    const withdraw = noticeStore.raise({ title: "Offline", tone: "error" });
    notifyError("Could not save.");

    // when
    withdraw();

    // then
    expect(noticeStore.read().passing?.title).toBe("Could not save.");
  });
});
