/**
 * How an administrator's action reports that it could not be run at all.
 *
 * Deliberately separate from a step's verdict. A verdict is what a check found; this is the
 * check never having run, which covers a rate limit and an origin that could not be reached.
 * Neither may be drawn as a failed check.
 */
export function ErrorLine({ message }: Readonly<{ message: string | null }>) {
  if (message === null) {
    return null;
  }
  return (
    <p role="alert" className="text-danger-ink text-sm">
      {message}
    </p>
  );
}
