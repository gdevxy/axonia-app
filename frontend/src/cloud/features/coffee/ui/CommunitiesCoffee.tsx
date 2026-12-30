import { useLobby } from "@/features/community/api/use-lobby";

import { CoffeeCard } from "./CoffeeCard";

/** Waits for the lobby above it, so it never moves away from under a finger. */
export function CommunitiesCoffee() {
  const { data: lobby } = useLobby();
  const joined =
    lobby?.shelves.some((shelf) => shelf.key === "JOINED") ?? false;
  return <CoffeeCard isMember={joined} />;
}
