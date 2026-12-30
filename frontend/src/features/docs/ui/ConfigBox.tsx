import { useState } from "react";

import { mcpEndpointUrl } from "@/features/agent/domain/mcp";
import { cn } from "@/lib/cn";

import type { Provider } from "./config-snippets";
import { DEFAULT_PROVIDER, PROVIDERS } from "./config-snippets";
import { SnippetBlock } from "./SnippetBlock";

export function ConfigBox() {
  const endpoint = mcpEndpointUrl();
  const [active, setActive] = useState<Provider>(DEFAULT_PROVIDER);

  return (
    <div className="bg-surface-sunken my-6 overflow-hidden rounded-lg">
      <div role="tablist" className="flex flex-wrap gap-1 px-3 pt-3">
        {PROVIDERS.map((provider) => {
          const on = provider.id === active.id;
          return (
            <button
              key={provider.id}
              role="tab"
              type="button"
              aria-selected={on}
              onClick={() => setActive(provider)}
              className={cn(
                "min-h-11 cursor-pointer rounded-full px-4 text-sm font-medium",
                on
                  ? "bg-foreground text-background"
                  : "text-muted-foreground hover:text-foreground",
              )}
            >
              {provider.label}
            </button>
          );
        })}
      </div>
      <SnippetBlock
        snippet={active.snippet(endpoint)}
        testId="config-snippet"
      />
      <p className="text-muted-foreground px-5 pb-5 text-sm">{active.note}</p>
    </div>
  );
}
