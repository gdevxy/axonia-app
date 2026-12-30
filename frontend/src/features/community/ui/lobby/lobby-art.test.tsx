import { fireEvent, render } from "@testing-library/react";
import { expect, it } from "vitest";

import { LobbyArt } from "@/features/community/ui/lobby/lobby-art";
import { lobbyItem } from "@/test/lobby-fixture";

const hero = (heroUrl: string) => lobbyItem({ heroUrl });

it("draws the community's threads when the picture cannot be loaded", () => {
  // given
  const { container } = render(<LobbyArt item={hero("/gone.png")} />);

  // when
  fireEvent.error(container.querySelector("img")!);

  // then
  expect(container.querySelector("img")).toBeNull();
  expect(container.querySelector("[aria-hidden] svg")).toBeInTheDocument();
});

it("tries a new picture after one that failed", () => {
  // given
  const { container, rerender } = render(<LobbyArt item={hero("/gone.png")} />);
  fireEvent.error(container.querySelector("img")!);

  // when
  rerender(<LobbyArt item={hero("/new.png")} />);

  // then
  expect(container.querySelector("img")).toHaveAttribute("src", "/new.png");
});

it("draws a community without a picture the same wherever it shows, and unlike any other", () => {
  // given
  const drawn = (slug: string) =>
    render(<LobbyArt item={lobbyItem({ heroUrl: null, slug })} />).container
      .innerHTML;

  // when / then
  expect(drawn("frontend")).toBe(drawn("frontend"));
  expect(drawn("frontend")).not.toBe(drawn("platform"));
});
