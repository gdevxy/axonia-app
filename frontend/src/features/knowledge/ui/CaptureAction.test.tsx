import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

import {
  CaptureButton,
  CaptureDialog,
  CaptureTab,
} from "@/features/knowledge/ui/CaptureAction";

const { access, runTo, notify } = vi.hoisted(() => ({
  access: vi.fn(),
  runTo: vi.fn(),
  notify: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: access,
}));
vi.mock("@/features/strands/api/use-strand-run", () => ({
  useStrandRun: () => runTo,
}));
vi.mock("@/components/ui/notice-queue", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  notify,
}));
vi.mock("@/features/knowledge/ui/CaptureArtifactForm", () => ({
  CaptureArtifactForm: ({
    onCaptured,
  }: {
    onCaptured: (artifact: object) => void;
  }) => (
    <button
      type="button"
      onClick={() =>
        onCaptured({
          id: 1,
          title: "Slides",
          tags: ["kafka"],
          provenance: { sessionId: 7 },
        })
      }
    >
      do-capture
    </button>
  ),
}));

const RUN = { strand: 1, name: "Events", fromColumn: 0, toColumn: 6 };

beforeEach(() => {
  vi.clearAllMocks();
  access.mockReturnValue({ member: true });
});

const TRIGGERS = [
  ["top bar", CaptureButton],
  ["bottom bar", CaptureTab],
] as const;

function Harness({
  Trigger = CaptureTab,
  onAdded = vi.fn(),
}: Readonly<{
  Trigger?: typeof CaptureTab;
  onAdded?: (run: object) => void;
}>) {
  const [isOpen, setIsOpen] = useState(false);
  return (
    <MemoryRouter>
      <Trigger slug="guild" onPress={() => setIsOpen(true)} />
      <CaptureDialog
        slug="guild"
        isOpen={isOpen}
        onOpenChange={setIsOpen}
        onAdded={onAdded}
      />
    </MemoryRouter>
  );
}

async function capture() {
  const user = userEvent.setup({ delay: null });
  const onAdded = vi.fn();
  render(<Harness onAdded={onAdded} />);
  await user.click(screen.getByRole("button", { name: "Capture" }));
  await user.click(screen.getByRole("button", { name: "do-capture" }));
  return onAdded;
}

it.each(TRIGGERS)("opens the form from the %s", async (_, Trigger) => {
  // given
  const user = userEvent.setup({ delay: null });
  render(<Harness Trigger={Trigger} />);

  // when
  await user.click(screen.getByRole("button", { name: "Capture" }));

  // then
  expect(
    screen.getByRole("dialog", { name: "Add to the library" }),
  ).toBeInTheDocument();
});

it.each(TRIGGERS)(
  "is not in the %s of somebody who is no member",
  (_, Trigger) => {
    // given
    access.mockReturnValue({ member: false });

    // when
    render(<Harness Trigger={Trigger} />);

    // then
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  },
);

it("closes on a capture, says so and sends the light to its subject", async () => {
  // given
  runTo.mockReturnValue(RUN);

  // when
  const onAdded = await capture();

  // then
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  expect(runTo).toHaveBeenCalledWith(["kafka"], 7);
  expect(onAdded).toHaveBeenCalledExactlyOnceWith(RUN);
  expect(notify).toHaveBeenCalledWith(
    "Slides is in the library",
    expect.objectContaining({ label: "Show it" }),
  );
});

it("sends no light for a capture that belongs to no subject", async () => {
  // given
  runTo.mockReturnValue(null);

  // when
  const onAdded = await capture();

  // then
  expect(onAdded).not.toHaveBeenCalled();
  expect(notify).toHaveBeenCalledOnce();
});
