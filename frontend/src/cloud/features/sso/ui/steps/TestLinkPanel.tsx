import type {
  SsoConnection,
  TestTicket,
} from "@/cloud/features/sso/domain/sso-connection";
import { formatStamp } from "@/cloud/features/sso/ui/steps/StepVerdict";
import { buttonClass } from "@/components/ui/Button";
import { CopyField } from "@/components/ui/CopyField";

/**
 * Measured 2026-09-05 against Keycloak 26.7.3, and this replaces a warning that was reasoned
 * rather than measured. Rendered inside {@link TestLinkPanel} and nowhere else, because it names
 * a link: on a step with no ticket minted it was an instruction about something not on the page.
 *
 * The earlier draft said completing a test ends the administrator's own sign-in. It does not.
 * Keycloak refuses the second sign-in instead, `HTTP 400` with `different_user_authenticated`,
 * and the cookie, the server session and the refresh token all survive untouched.
 *
 * Reduced to the instruction the measurement resolves to. The reasoning it replaced ran to two
 * clauses of explanation before reaching the one thing to do, and everything it explained is
 * still on the page in a form that costs nothing to skip: "Open it here anyway" names itself as
 * a caveat, and the sentence under it says what trying anyway leaves behind.
 */
const CANNOT_RUN_HERE = "Open the link in a private window.";

/**
 * The side effect of trying anyway, which belongs beside the link rather than in a support
 * ticket. Keycloak runs `Create User If Unique` before it refuses, so the refused attempt still
 * leaves a row behind.
 */
const REFUSED_ATTEMPT_LEAVES_A_USER =
  "A refused attempt still creates the person, and their next genuine sign-in meets the account-linking screen.";

/**
 * The link the edge's `/auth/sso-test` route expects, whole: it refuses an incomplete one.
 *
 * The alias is a parameter rather than read off the connection because a connection routes
 * through several: its own alias, and one per domain after the first. The edge hands it to
 * Keycloak as `kc_idp_hint`, so it is the one provider the sign-in is walked through, and the
 * verdict is stamped on whichever route the ticket named.
 */
export function testLink(
  connection: SsoConnection,
  ticket: string,
  alias: string,
): string {
  const url = new URL("/auth/sso-test", window.location.origin);
  url.searchParams.set("alias", alias);
  url.searchParams.set("ticket", ticket);
  url.searchParams.set("connectionId", String(connection.id));
  return url.href;
}

interface TestLinkPanelProps {
  connection: SsoConnection;
  ticket: TestTicket;
  /** The route under test: the connection's own alias, or the alias of one of its routed domains. */
  alias: string;
}

/**
 * The link first, and the button that opens it here second and quieter.
 *
 * That order is the measurement's doing. In the administrator's own browser the button is close
 * to useless, so leading with it would put the one control that cannot work where the eye lands
 * and leave the one that does as an afterthought.
 *
 * Its own module because two places draw it: the Test sign-in step, for the connection's own
 * alias, and a routed domain's row on the Connect card, for that domain's alias. One panel, so
 * the two can never say different things about the same link.
 */
export function TestLinkPanel({
  connection,
  ticket,
  alias,
}: Readonly<TestLinkPanelProps>) {
  const link = testLink(connection, ticket.ticket, alias);
  return (
    <>
      <p className="text-muted-foreground text-sm">{CANNOT_RUN_HERE}</p>
      <CopyField
        label="Sign-in test link"
        value={link}
        copyLabel="Copy the sign-in test link"
        hint={`One use, until ${formatStamp(ticket.expiresAt)}.`}
      />
      <div className="flex flex-col gap-1.5">
        <a href={link} className={buttonClass("ghost", "sm", "self-start")}>
          Open it here anyway
        </a>
        <p className="text-muted-foreground text-xs">
          {REFUSED_ATTEMPT_LEAVES_A_USER}
        </p>
      </div>
    </>
  );
}
