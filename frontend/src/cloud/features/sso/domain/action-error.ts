/**
 * The message an administrator's action reports when it could not be run at all: an `Error`'s
 * own message, or the given fallback for anything that is not an `Error`.
 */
export function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}
