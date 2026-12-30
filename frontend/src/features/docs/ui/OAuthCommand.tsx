import { mcpEndpointUrl } from "@/features/agent/domain/mcp";

import { claudeCodeOAuthCommand } from "./config-snippets";
import { SnippetBlock } from "./SnippetBlock";

export function OAuthCommand() {
  return (
    <div className="my-6 overflow-hidden rounded-lg">
      <SnippetBlock
        snippet={claudeCodeOAuthCommand(mcpEndpointUrl())}
        testId="oauth-command"
      />
    </div>
  );
}
