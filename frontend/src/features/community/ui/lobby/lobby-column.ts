import { useMediaQuery } from "@/lib/use-media-query";

/** The frame the sections under the front stand in, in line with the front and the bar. */
export const LOBBY_COLUMN = "flex w-full max-w-[156rem] flex-col gap-8";

/** As many cards beside each other as `useLobbyColumns` counts, each about 17 to 20rem wide. */
export const LOBBY_GRID =
  "grid grid-cols-1 gap-x-6 gap-y-10 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 min-[100rem]:grid-cols-5 min-[118rem]:grid-cols-6 min-[138rem]:grid-cols-7 min-[158rem]:grid-cols-8";

export function useLobbyColumns(): number {
  const reached = [
    useMediaQuery("(min-width: 40rem)"),
    useMediaQuery("(min-width: 64rem)"),
    useMediaQuery("(min-width: 80rem)"),
    useMediaQuery("(min-width: 100rem)"),
    useMediaQuery("(min-width: 118rem)"),
    useMediaQuery("(min-width: 138rem)"),
    useMediaQuery("(min-width: 158rem)"),
  ];
  return 1 + reached.filter(Boolean).length;
}
