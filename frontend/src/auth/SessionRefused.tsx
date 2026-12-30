import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";

export const SESSION_REFUSED =
  "Signed in, but this server refuses the session. An administrator can check the server's log.";

/**
 * The page's own state when the server refuses the token a sign-in brought back moments ago, in
 * place of a sign-in that would only come back refused again. The sign-in it offers is the
 * person's choice, for once the server has been put right.
 */
export function SessionRefused({
  onSignIn,
}: Readonly<{ onSignIn: () => void }>) {
  return (
    <PreviewFrame>
      <div role="alert" className="flex flex-col gap-5">
        <PreviewTitle>Session refused</PreviewTitle>
        <p className="text-muted-foreground text-lg">{SESSION_REFUSED}</p>
      </div>
      <Button onPress={onSignIn}>Sign in</Button>
    </PreviewFrame>
  );
}
