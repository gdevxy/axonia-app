import { ConvertEntry } from "./ConvertEntry";
import { InviteLinksSwitch } from "./InviteLinksSwitch";

/** What an Owner decides under General: a company's invite links, or a community's future. */
export function OwnerDecisions() {
  return (
    <>
      <InviteLinksSwitch />
      <ConvertEntry />
    </>
  );
}
