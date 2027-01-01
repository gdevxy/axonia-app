import { Link } from "react-router-dom";

import { buttonClass } from "@/components/ui/Button";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";

import { useIsOwner } from "../api/use-company";
import { convertPath } from "./conversion-paths";

/** An Owner's way to turn their community into a company. */
export function ConvertEntry() {
  const isOwner = useIsOwner();
  const { data: organization } = useCurrentOrganization();
  if (!isOwner || organization?.kind !== "HUB") return null;

  return (
    <section
      aria-label="Company space"
      className="flex flex-wrap items-center justify-between gap-x-6 gap-y-4"
    >
      <div className="flex flex-col gap-0.5">
        <p className="text-foreground text-base font-medium">Company space</p>
        <p className="text-muted-foreground text-sm">
          Many communities, by invitation
        </p>
      </div>
      <Link
        to={convertPath(organization.id)}
        className={buttonClass("outline")}
      >
        Make this a company space
      </Link>
    </section>
  );
}
