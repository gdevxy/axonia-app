import { createContext, use } from "react";

/** Sends a light along a thread, from its start or, going `back`, from its end. */
export type SendLight = (thread: string, back?: boolean) => void;

export const SendLightContext = createContext<SendLight>(() => {});

export function useSendLight(): SendLight {
  return use(SendLightContext);
}
