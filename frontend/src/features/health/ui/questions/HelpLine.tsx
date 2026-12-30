import { Link } from "react-router-dom";

import { buttonClass } from "@/components/ui/Button";
import type { Help } from "@/features/health/domain/help";

export function HelpLine({ help }: Readonly<{ help: Help | null }>) {
  if (help === null) return null;
  return (
    <div className="mt-8">
      <p className="text-muted-foreground max-w-[34ch]">{help.text}</p>
      {help.action !== null && (
        <Link
          to={help.action.to}
          className={buttonClass("outline", "md", "mt-4")}
        >
          {help.action.label}
        </Link>
      )}
    </div>
  );
}
