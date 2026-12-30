import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";

const HEADING = "Sign-in test complete";

/**
 * Outcome-free on purpose, and the constraint is not a stylistic one.
 *
 * The verdict went from the edge straight to the origin, and the browser reading this page holds
 * no axonia session and never will, so nothing here can read what the answer was. A tick or the
 * word "passed" would be an assertion made from no evidence, and a failed walk lands here by
 * exactly the same path a passing one does.
 */
const DETAIL =
  "The result went back to the administrator who shared this link. This window can be closed.";

/**
 * Where a brokered sign-in test ends, for whoever ran it.
 *
 * Registered outside the authenticated tree (App.tsx) because the person on this page is the one
 * the test signed in at the customer's identity provider and then signed straight back out: the
 * edge's `ssoTestCallback` sets no session cookie on any path, and Keycloak's RP-initiated logout
 * is the last hop before here. They may also be a colleague in the customer's directory who has no
 * axonia account at all, so an auth guard here would answer a finished test with a login prompt.
 *
 * Before this existed the edge fell back to "/", and the last thing a test showed anybody was the
 * marketing landing page.
 */
export function SsoTestCompletePage() {
  return (
    <PreviewFrame>
      <PreviewTitle>{HEADING}</PreviewTitle>
      <p className="text-muted-foreground max-w-[44ch] text-lg">{DETAIL}</p>
    </PreviewFrame>
  );
}
