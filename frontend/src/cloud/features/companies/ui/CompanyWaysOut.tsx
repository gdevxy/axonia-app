import { LeaveCompany } from "@/cloud/features/members/ui/LeaveCompany";

import { DeleteCompany } from "./DeleteCompany";

export function CompanyWaysOut() {
  return (
    <div className="flex flex-col gap-3 empty:hidden">
      <LeaveCompany />
      <DeleteCompany />
    </div>
  );
}
