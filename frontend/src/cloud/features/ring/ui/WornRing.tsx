import { useWornRing } from "../api/use-worn-ring";
import { RingOverlay } from "./RingOverlay";

/** The Cloud's avatar decoration: the ring the subject wears, if any. */
export function WornRing({ subject }: Readonly<{ subject: string }>) {
  const ring = useWornRing(subject);
  if (ring == null) return null;
  return <RingOverlay ring={ring} />;
}
