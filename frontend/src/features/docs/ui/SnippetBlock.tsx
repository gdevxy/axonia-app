import { useState } from "react";

/** A ready-to-paste snippet with a copy button, shared by every code box in the guides. */
export function SnippetBlock({
  snippet,
  testId,
}: Readonly<{ snippet: string; testId: string }>) {
  const [copiedSnippet, setCopiedSnippet] = useState<string | null>(null);

  async function copy() {
    await navigator.clipboard.writeText(snippet);
    setCopiedSnippet(snippet);
  }

  return (
    <div className="bg-surface-sunken flex items-start">
      <pre
        data-testid={testId}
        className="text-foreground min-w-0 flex-1 overflow-x-auto p-5 font-mono text-sm leading-relaxed whitespace-pre"
      >
        {snippet}
      </pre>
      <button
        type="button"
        onClick={() => void copy()}
        className="border-border-strong text-foreground hover:border-foreground m-3 min-h-11 shrink-0 cursor-pointer rounded-full border px-4 text-sm font-medium"
      >
        {copiedSnippet === snippet ? "Copied" : "Copy"}
      </button>
    </div>
  );
}
