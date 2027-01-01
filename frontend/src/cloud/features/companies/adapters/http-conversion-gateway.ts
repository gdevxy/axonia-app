import { currentOrganizationSchema } from "@/features/admin/domain/current-organization";
import { ApiError, apiFetch, apiFetchVoid } from "@/lib/api-client";

import { openedCompanySchema } from "../domain/company";
import {
  changedMembersSchema,
  conversionSchema,
  heldNoticeSchema,
  MembersChangedError,
  OtherOrganizationError,
} from "../domain/conversion";
import type { ConversionGateway } from "../domain/conversion-gateway";

const NOTICE = "/axonia/companies/current/notice";

const pathOf = (communityId: string) =>
  `/axonia/hubs/${encodeURIComponent(communityId)}/conversion`;

function refusalOf(error: unknown): unknown {
  if (!(error instanceof ApiError) || error.code !== "members_changed") {
    return error;
  }
  return new MembersChangedError(
    changedMembersSchema.parse(error.problem).members,
  );
}

export const httpConversionGateway: ConversionGateway = {
  async read(communityId) {
    return conversionSchema.parse(await apiFetch<unknown>(pathOf(communityId)));
  },

  async convert(communityId, input) {
    try {
      const data = await apiFetch<unknown>(pathOf(communityId), {
        method: "POST",
        body: JSON.stringify(input),
      });
      return openedCompanySchema.parse(data);
    } catch (error) {
      throw refusalOf(error);
    }
  },

  async companyNow(communityId) {
    const { id, name, kind } = currentOrganizationSchema.parse(
      await apiFetch<unknown>("/axonia/organizations/current"),
    );
    if (id !== communityId) {
      throw new OtherOrganizationError();
    }
    return kind === "ENTERPRISE" ? { id, name, communitySlug: id } : null;
  },

  async notice() {
    return heldNoticeSchema.parse(await apiFetch<unknown>(NOTICE)).notice;
  },

  async closeNotice() {
    await apiFetchVoid(NOTICE, { method: "DELETE" });
  },
};
