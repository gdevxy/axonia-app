import type { CreateHubInput, Hub, PublicHubSummary } from "./hub";
import type {
  CreateInviteInput,
  Invite,
  InviteAddress,
  InvitePreview,
  JoinedByInvite,
} from "./invite";

export interface HubsGateway {
  directory(query: string): Promise<PublicHubSummary[]>;
  preview(address: string): Promise<PublicHubSummary>;
  create(input: CreateHubInput): Promise<Hub>;
  join(id: string): Promise<Hub>;
  /** Deletes the hub — the organization, its community, and everything in it. */
  remove(id: string): Promise<void>;
  createInvite(id: string, input: CreateInviteInput): Promise<Invite>;
  listInvites(id: string): Promise<Invite[]>;
  revokeInvite(id: string, inviteId: number): Promise<void>;
  /** Anonymous: a valid code reveals the community's card, even for a private one. */
  invitePreview(address: InviteAddress): Promise<InvitePreview>;
  acceptInvite(address: InviteAddress): Promise<JoinedByInvite>;
}
