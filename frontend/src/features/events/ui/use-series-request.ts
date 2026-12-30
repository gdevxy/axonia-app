import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";

/** Whether whoever led here asked for the first series to be planned at once. */
function asksForSeries(state: unknown): boolean {
  return (
    typeof state === "object" &&
    state !== null &&
    "create" in state &&
    state.create === "series"
  );
}

/**
 * Reads that request once and takes it out of the history entry, where it would ask again on a
 * reload or a step back.
 */
export function useSeriesRequest(): boolean {
  const location = useLocation();
  const { pathname, search, hash } = location;
  const navigate = useNavigate();
  const asking = asksForSeries(location.state);
  const [asked] = useState(asking);
  useEffect(() => {
    if (!asking) return;
    void navigate({ pathname, search, hash }, { replace: true, state: null });
  }, [asking, navigate, pathname, search, hash]);
  return asked;
}
