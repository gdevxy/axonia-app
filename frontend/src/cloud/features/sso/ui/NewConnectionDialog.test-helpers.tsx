import { render } from "@testing-library/react";
import { vi } from "vitest";

import type { ProviderCatalogueId } from "@/cloud/features/sso/domain/provider-catalogue";
import { catalogueEntry } from "@/cloud/features/sso/domain/provider-catalogue";
import { NewConnectionDialog } from "@/cloud/features/sso/ui/NewConnectionDialog";

/**
 * The create mutation every file driving this dialog stands the real one down for.
 *
 * Exported rather than declared per file because each of those files still has to hoist its own
 * `vi.mock` of the mutations module: the factory is what vitest hoists, and it reads this binding
 * when the hook is called rather than when the module is mocked.
 */
export const createMutate = vi.fn();

export function renderDialog(
  id: ProviderCatalogueId,
  onCreated = vi.fn(),
): ReturnType<typeof render> {
  return render(
    <NewConnectionDialog
      entry={catalogueEntry(id)}
      onOpenChange={vi.fn()}
      onCreated={onCreated}
    />,
  );
}

export function bodyOfCreate(): Record<string, unknown> {
  const [body] = createMutate.mock.calls[0] as [Record<string, unknown>];
  return body;
}
