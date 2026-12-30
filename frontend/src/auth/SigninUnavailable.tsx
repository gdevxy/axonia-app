import { SigningIn } from "@/auth/SigningIn";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";
import { Button } from "@/components/ui/Button";

export const SIGNIN_UNAVAILABLE = "Sign-in is unavailable. Retrying.";

/**
 * The guard's wait, which becomes the page's own state while the identity provider cannot be
 * reached and there is no page to keep. The sign-in it offers is the way out of a wait the
 * provider is not the cause of. One live region for both, so the change is announced.
 */
export function SigningInOrUnavailable({
  unavailable,
  onSignIn,
}: Readonly<{ unavailable: boolean; onSignIn: () => void }>) {
  return (
    <div role="status">
      {unavailable ? (
        <PreviewFrame>
          <PreviewTitle>{SIGNIN_UNAVAILABLE}</PreviewTitle>
          <Button onPress={onSignIn}>Sign in</Button>
        </PreviewFrame>
      ) : (
        <SigningIn />
      )}
    </div>
  );
}
