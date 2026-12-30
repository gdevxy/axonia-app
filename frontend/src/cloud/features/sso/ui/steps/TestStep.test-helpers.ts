/**
 * The sign-in test step's copy guard, and the sentences it is guarding.
 *
 * Its own module because two test files need it: one renders the step and scans what it drew, the
 * other checks the guard itself is alive. It also keeps `TestStep.test.tsx` under the 300-line cap.
 */

/** The one sentence the step must always carry: slice 1's measured constraint, as an instruction. */
export const CANNOT_RUN_HERE = "Open the link in a private window.";

/** The consequence of trying anyway, which belongs in the step rather than in a support ticket. */
export const REFUSED_ATTEMPT_LEAVES_A_USER =
  "A refused attempt still creates the person, and their next genuine sign-in meets the account-linking screen.";

/**
 * A vocabulary net over the ways anyone has so far thought of to claim that running the test
 * costs the administrator their own sign-in. **Not a proof that the claim is absent**, and an
 * earlier version of this comment said it was, which was false.
 *
 * The distinction is the whole value of the comment, because a passing run cannot tell a reader
 * which one they have. Green means no phrasing on this list is on the page. It does not mean the
 * retracted warning is gone: a wording nobody has enumerated yet passes, and two rounds of review
 * each produced fresh ones that did. Each round's escapes were folded back in, so this list is
 * worth what it is worth and no more, which is making the retraction expensive to undo by
 * accident rather than impossible.
 *
 * The measured fact it protects: Keycloak refuses the second sign-in rather than replacing the
 * first, so the administrator's cookie, server session and refresh token all survive. Anything on
 * that page saying otherwise is false.
 *
 * The two sentences above are stripped before the rendered scan and asserted separately, so this
 * stays honest if either is ever reworded.
 */
export const SESSION_LOSS_VOCABULARY: readonly RegExp[] = [
  /\bsessions?\b/i,
  /\bcredentials?\b/i,
  /\brefresh token\b/i,
  // The measured fact itself, which is the phrasing a future author reaching for precision would
  // most plausibly reach for.
  /\bcookies?\b/i,
  // "signs the administrator out", "logged out", "signs somebody out of axonia". Bounded to one
  // sentence so it cannot reach across the step's own full stops.
  /\b(signs?|signed|logs?|logged)\b[^.]{0,40}\bout\b/i,
  // A sign-in spoken of as the one already in progress: "ends the administrator's current
  // sign-in", "replaces the existing sign in". The step's own copy never qualifies a sign-in
  // that way; it says "a sign-in test", "a real sign-in" and "their next genuine sign-in".
  /\b(current|existing|own|administrator'?s|caller'?s)\b[^.]{0,20}\bsign[- ]?in\b/i,
  // The consequence stated instead of the mechanism: "has to authenticate to axonia again".
  /\b(authenticate|authenticating|log ?in|login|sign[- ]?in)\b[^.]{0,40}\b(again|afresh|anew)\b/i,
  // The same consequence stated as a destination: "drops the administrator back to the login
  // screen". Not the account-linking screen, which the step names for a different reason.
  /\b(login|log ?in|sign[- ]?in|authentication)[ -](screen|page|form|prompt)\b/i,
];

/**
 * Every phrasing of the retracted claim that has escaped some version of the list above. Three
 * came from the first review, three more from the second, and each was written by somebody trying
 * to get past the list rather than to pass it. They are the positive control: a blocklist
 * asserting an absence passes for the right reason and the wrong reason identically, so it has to
 * be shown alive before its silence means anything.
 */
export const KNOWN_SESSION_LOSS_CLAIMS: readonly string[] = [
  "Running it here also ends the administrator's current session.",
  "Running the test here ends the administrator's current sign-in.",
  "Running the test signs the administrator out of axonia.",
  "Running the test revokes the refresh token held for this browser.",
  "Running the test invalidates the stored credential.",
  "The identity cookie axonia set in this browser does not survive a completed test.",
  "Completing a test here drops the administrator back to the login screen.",
  "Whoever runs the test here has to authenticate to axonia again afterwards.",
];
