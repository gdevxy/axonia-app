import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { StatusTone } from "@/components/ui/StatusChip";

export interface RouteOutcomeView {
  tone: StatusTone;
  label: string;
}

/**
 * One chip per outcome of the sign-in through a route's own alias.
 *
 * Amber for a route nobody has tested rather than green: a chip reading "Routing sign-in" over a
 * reply URL the identity provider had never been given is the defect the per-route rows exist to
 * stop drawing.
 *
 * Here rather than beside either of its two callers, which are the domain row and the walk's Test
 * sign-in step. They report the same column about the same route, and two copies of this map are
 * exactly the shape jscpd cannot see at `minTokens: 50`: the day one of them gains a state or
 * rewords a label, the console says two things about one route and no gate notices.
 */
const ROUTE_CHIP: Record<"PASSED" | "FAILED" | "UNTESTED", RouteOutcomeView> = {
  PASSED: { tone: "success", label: "Routing sign-in" },
  FAILED: { tone: "danger", label: "Sign-in failed" },
  UNTESTED: { tone: "warning", label: "Sign-in not proved" },
};

export function routeOutcomeView(route: ConnectionRoute): RouteOutcomeView {
  return ROUTE_CHIP[route.lastTestOutcome ?? "UNTESTED"];
}
