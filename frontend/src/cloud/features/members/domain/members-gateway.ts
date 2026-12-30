import type { MembershipStanding, RemovalInput } from "./membership-standing";

export interface MembersGateway {
  standing(userId: string): Promise<MembershipStanding>;
  remove(removal: RemovalInput): Promise<void>;
  letBackIn(userId: string): Promise<void>;
  leave(): Promise<void>;
}
