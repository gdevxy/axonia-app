import { apiFetch, apiFetchVoid } from "@/lib/api-client";

import type { CompaniesGateway } from "../domain/companies-gateway";
import { companySchema, openedCompanySchema } from "../domain/company";
import { heldLinkSchema, madeLinkSchema } from "../domain/invite-link";

const CURRENT = "/axonia/companies/current";
const INVITE_LINK = `${CURRENT}/invite-link`;

async function postForLink(path: string) {
  const data = await apiFetch<unknown>(path, { method: "POST" });
  return madeLinkSchema.parse(data).link;
}

export const httpCompaniesGateway: CompaniesGateway = {
  async open(input) {
    const data = await apiFetch<unknown>("/axonia/companies", {
      method: "POST",
      body: JSON.stringify(input),
    });
    return openedCompanySchema.parse(data);
  },

  async current() {
    return companySchema.parse(await apiFetch<unknown>(CURRENT));
  },

  async rename(name) {
    await apiFetchVoid(`${CURRENT}/name`, {
      method: "PUT",
      body: JSON.stringify({ name }),
    });
  },

  async switchInviteLinks(enabled) {
    await apiFetchVoid(`${CURRENT}/invite-links`, {
      method: "PUT",
      body: JSON.stringify({ enabled }),
    });
  },

  async inviteLink() {
    return heldLinkSchema.parse(await apiFetch<unknown>(INVITE_LINK)).link;
  },

  makeInviteLink: () => postForLink(INVITE_LINK),

  resetInviteLink: () => postForLink(`${INVITE_LINK}/reset`),

  async remove(id, name) {
    await apiFetchVoid(`/axonia/companies/${encodeURIComponent(id)}`, {
      method: "DELETE",
      body: JSON.stringify({ name }),
    });
  },
};
