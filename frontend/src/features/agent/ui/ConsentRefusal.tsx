import type { ReactNode } from "react";

import { PreviewTitle } from "@/components/patterns/PreviewFrame";

import {
  refusalLine,
  type RefusalReason,
} from "../domain/authorization-request";
import { ConsentOrganization } from "./ConsentOrganization";

interface ConsentNoticeProps {
  title: string;
  line: string;
  children?: ReactNode;
}

/** A card that stands in for the consent card when there is nothing to allow. */
export function ConsentNotice({
  title,
  line,
  children,
}: Readonly<ConsentNoticeProps>) {
  return (
    <div className="flex w-full flex-col gap-4">
      <PreviewTitle>{title}</PreviewTitle>
      <p className="text-muted-foreground text-lg">{line}</p>
      {children}
    </div>
  );
}

export function OrganizationChoice() {
  return (
    <div className="flex items-center justify-between gap-3 text-sm">
      <span className="text-muted-foreground">Organization</span>
      <ConsentOrganization />
    </div>
  );
}

export function ConsentRefusal({
  reason,
}: Readonly<{ reason: RefusalReason }>) {
  return (
    <ConsentNotice title="Connection refused" line={refusalLine(reason)}>
      {reason === "NO_AGENT_ACCESS" && <OrganizationChoice />}
    </ConsentNotice>
  );
}
