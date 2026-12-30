export const ringKeys = {
  own: () => ["ring", "own"] as const,
  worn: (subject: string) => ["ring", "worn", subject] as const,
};
