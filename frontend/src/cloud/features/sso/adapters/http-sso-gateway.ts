import { z } from "zod";

import type { DeclareSuccessionBody } from "@/cloud/features/sso/domain/connection-succession";
import {
  connectionSuccessionSchema,
  successionLinkPageSchema,
} from "@/cloud/features/sso/domain/connection-succession";
import {
  emailDomainClaimSchema,
  verificationResultSchema,
} from "@/cloud/features/sso/domain/email-domain-claim";
import { parsedSamlFieldsSchema } from "@/cloud/features/sso/domain/parsed-saml-fields";
import type {
  CreateSsoConnectionBody,
  UpdateConnectionDetailsBody,
  UpdateSsoConnectionBody,
} from "@/cloud/features/sso/domain/sso-connection";
import {
  spMetadataSchema,
  ssoConnectionSchema,
  testTicketSchema,
} from "@/cloud/features/sso/domain/sso-connection";
import type { SsoGateway } from "@/cloud/features/sso/domain/sso-gateway";
import { apiFetch, apiFetchVoid } from "@/lib/api-client";

const ssoConnectionListSchema = z.array(ssoConnectionSchema);
const emailDomainClaimListSchema = z.array(emailDomainClaimSchema);

const EMAIL_DOMAINS = "/axonia/sso/email-domains";
const SUCCESSION_PAGE_SIZE = 20;

function successionOf(id: number): string {
  return `/axonia/sso/connections/${id}/succession`;
}

export const httpSsoGateway: SsoGateway = {
  async listConnections() {
    const data = await apiFetch<unknown>("/axonia/sso/connections");
    return ssoConnectionListSchema.parse(data);
  },

  async getConnection(id: number) {
    const data = await apiFetch<unknown>(`/axonia/sso/connections/${id}`);
    return ssoConnectionSchema.parse(data);
  },

  async createConnection(body: CreateSsoConnectionBody) {
    const data = await apiFetch<unknown>("/axonia/sso/connections", {
      method: "POST",
      body: JSON.stringify(body),
    });
    return ssoConnectionSchema.parse(data);
  },

  async updateConnection(id: number, body: UpdateSsoConnectionBody) {
    const data = await apiFetch<unknown>(`/axonia/sso/connections/${id}`, {
      method: "PUT",
      body: JSON.stringify(body),
    });
    return ssoConnectionSchema.parse(data);
  },

  async updateConnectionDetails(id: number, body: UpdateConnectionDetailsBody) {
    const data = await apiFetch<unknown>(
      `/axonia/sso/connections/${id}/details`,
      { method: "PUT", body: JSON.stringify(body) },
    );
    return ssoConnectionSchema.parse(data);
  },

  async deleteConnection(id: number) {
    await apiFetchVoid(`/axonia/sso/connections/${id}`, { method: "DELETE" });
  },

  async getSpMetadata() {
    const data = await apiFetch<unknown>("/axonia/sso/sp-metadata");
    return spMetadataSchema.parse(data);
  },

  async verifyConnection(id: number) {
    const data = await apiFetch<unknown>(
      `/axonia/sso/connections/${id}/verify`,
      { method: "POST" },
    );
    return ssoConnectionSchema.parse(data);
  },

  async checkGraphConsent(id: number) {
    const data = await apiFetch<unknown>(
      `/axonia/sso/connections/${id}/graph-consent/check`,
      { method: "POST" },
    );
    return ssoConnectionSchema.parse(data);
  },

  async checkIssuer(id: number) {
    const data = await apiFetch<unknown>(
      `/axonia/sso/connections/${id}/check-issuer`,
      { method: "POST" },
    );
    return ssoConnectionSchema.parse(data);
  },

  async mintTestTicket(id: number, alias: string) {
    const data = await apiFetch<unknown>(
      `/axonia/sso/connections/${id}/test-ticket`,
      { method: "POST", body: JSON.stringify({ alias }) },
    );
    return testTicketSchema.parse(data);
  },

  async parseSamlMetadata(xml: string) {
    const data = await apiFetch<unknown>(
      "/axonia/sso/connections/parse-metadata",
      { method: "POST", body: JSON.stringify({ xml }) },
    );
    return parsedSamlFieldsSchema.parse(data);
  },

  async declareSuccession(id: number, body: DeclareSuccessionBody) {
    const data = await apiFetch<unknown>(successionOf(id), {
      method: "PUT",
      body: JSON.stringify(body),
    });
    return connectionSuccessionSchema.parse(data);
  },

  async closeSuccession(id: number) {
    await apiFetchVoid(successionOf(id), { method: "DELETE" });
  },

  async listSuccessionLinks(id, { q, page }) {
    const query = new URLSearchParams({
      q,
      page: String(page),
      size: String(SUCCESSION_PAGE_SIZE),
    });
    const data = await apiFetch<unknown>(
      `${successionOf(id)}/links?${query.toString()}`,
    );
    return successionLinkPageSchema.parse(data);
  },

  async undoSuccessionLink(id: number, userId: string) {
    await apiFetchVoid(
      `${successionOf(id)}/links/${encodeURIComponent(userId)}`,
      { method: "DELETE" },
    );
  },

  async listEmailDomainClaims() {
    const data = await apiFetch<unknown>(EMAIL_DOMAINS);
    return emailDomainClaimListSchema.parse(data);
  },

  async claimEmailDomain(domain: string) {
    const data = await apiFetch<unknown>(EMAIL_DOMAINS, {
      method: "POST",
      body: JSON.stringify({ domain }),
    });
    return emailDomainClaimSchema.parse(data);
  },

  async verifyEmailDomain(domain: string) {
    const data = await apiFetch<unknown>(
      `${EMAIL_DOMAINS}/${encodeURIComponent(domain)}/verify`,
      { method: "POST" },
    );
    return verificationResultSchema.parse(data);
  },

  async verifyEmailDomainViaDirectory(domain: string) {
    const data = await apiFetch<unknown>(
      `${EMAIL_DOMAINS}/${encodeURIComponent(domain)}/verify-via-directory`,
      { method: "POST" },
    );
    return verificationResultSchema.parse(data);
  },

  async revokeEmailDomainClaim(domain: string) {
    await apiFetchVoid(`${EMAIL_DOMAINS}/${encodeURIComponent(domain)}`, {
      method: "DELETE",
    });
  },
};
