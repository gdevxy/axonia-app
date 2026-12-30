/** The person's own signed-in sessions at the identity provider, rooted apart from the events
 *  slice's `["events", "sessions"]` so neither name nor prefix can be taken for the other. */
export const signedInSessionKeys = {
  all: ["signed-in-sessions"] as const,
  list: () => [...signedInSessionKeys.all, "list"] as const,
};
