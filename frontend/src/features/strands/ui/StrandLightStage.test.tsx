import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { act } from "react";
import { expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { StrandLightStage } from "@/features/strands/ui/StrandLightStage";
import { useStrandLight } from "@/features/strands/ui/use-strand-light";

const RUN = { strand: 1, name: "Testing", fromColumn: 0, toColumn: 4 };

function Page() {
  const light = useStrandLight();
  return (
    <>
      <button type="button" onClick={() => light.send(RUN)}>
        Send
      </button>
      <StrandLightStage towards={light.towards}>
        <p>The page</p>
      </StrandLightStage>
    </>
  );
}

it("clears the page while the light runs and brings it back on arrival", async () => {
  // given
  const store = new NerveStore();
  const travel = vi.spyOn(store, "travel").mockImplementation(() => undefined);
  render(
    <NerveContext value={store}>
      <Page />
    </NerveContext>,
  );

  // when
  await userEvent
    .setup({ delay: null })
    .click(screen.getByRole("button", { name: "Send" }));

  // then
  expect(screen.getByText("Added to Testing")).toBeInTheDocument();
  expect(screen.getByText("The page").parentElement).toHaveAttribute("inert");
  expect(travel).toHaveBeenCalledWith(
    expect.objectContaining({ strand: 1, fromColumn: 0, toColumn: 4 }),
  );

  // when
  act(() => travel.mock.calls[0]?.[0].onArrival?.());

  // then
  expect(screen.queryByText("Added to Testing")).not.toBeInTheDocument();
  expect(screen.getByText("The page").parentElement).not.toHaveAttribute(
    "inert",
  );
});
