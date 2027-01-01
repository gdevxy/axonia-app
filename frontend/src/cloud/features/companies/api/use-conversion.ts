import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { adminKeys } from "@/features/admin/api/query-keys";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { ApiError } from "@/lib/api-client";

import { httpConversionGateway } from "../adapters/http-conversion-gateway";
import type { OpenedCompany } from "../domain/company";
import {
  type ConvertInput,
  MembersChangedError,
  OtherOrganizationError,
  OutcomeUnknownError,
} from "../domain/conversion";
import { companyKeys } from "./query-keys";

const gateway = httpConversionGateway;

const isGone = (error: unknown) =>
  error instanceof ApiError && error.status === 404;

/** Who would come along, read anew on every visit. Where there is no such community, the
 *  organization is read again before this fails: it may be a company, or another one, by now. */
export function useConversion(communityId: string) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: companyKeys.conversion(communityId),
    queryFn: async () => {
      try {
        return await gateway.read(communityId);
      } catch (error) {
        if (isGone(error)) {
          await queryClient.invalidateQueries({
            queryKey: adminKeys.currentOrganization(),
          });
        }
        throw error;
      }
    },
    staleTime: 0,
    gcTime: 0,
    refetchOnReconnect: false,
  });
}

/** Whether the server said no, which leaves the community as it was. */
function isRefusal(error: unknown): boolean {
  return (
    error instanceof MembersChangedError ||
    (error instanceof ApiError &&
      error.status >= 400 &&
      error.status < 500 &&
      error.status !== 408)
  );
}

type Attempt = Readonly<{
  /** Left out to only look at what became of an earlier attempt. */
  input?: ConvertInput;
  /** An earlier attempt may have worked, in which case a refusal proves nothing. */
  isInDoubt: boolean;
}>;

/** What an attempt that got no usable answer came to, told by the organization itself. */
async function outcomeOf(
  communityId: string,
  failure: unknown,
): Promise<OpenedCompany> {
  const company = await gateway.companyNow(communityId).catch((error) => {
    throw error instanceof OtherOrganizationError
      ? error
      : new OutcomeUnknownError();
  });
  if (company === null) throw failure;
  return company;
}

async function settle(
  communityId: string,
  { input, isInDoubt }: Attempt,
): Promise<OpenedCompany> {
  if (input === undefined)
    return outcomeOf(communityId, new Error("Nothing converted."));
  try {
    return await gateway.convert(communityId, input);
  } catch (error) {
    if (!isInDoubt && isRefusal(error)) throw error;
    return outcomeOf(communityId, error);
  }
}

export type OnFailure = Readonly<{ onError: (error: Error) => void }>;

/** Turns the community into a company, and fails only once it is known what came of it or that
 *  this cannot be known. */
export function useConvertCommunity({ id, name, kind }: CurrentOrganization) {
  const queryClient = useQueryClient();
  const { mutate, data, error, isPending, variables } = useMutation({
    mutationFn: (attempt: Attempt) => settle(id, attempt),
    // Opens the lobby without a wait; whatever else was read is read again by whoever follows the
    // organization (see useFollowConversion).
    onSuccess: (company) =>
      queryClient.setQueryData<CurrentOrganization>(
        adminKeys.currentOrganization(),
        (held) =>
          held?.id === id
            ? { ...held, name: company.name, kind: "ENTERPRISE" }
            : held,
      ),
    onError: (failure) => {
      const mayHaveMoved =
        isGone(failure) || failure instanceof OtherOrganizationError;
      if (!mayHaveMoved && !(failure instanceof OutcomeUnknownError)) return;
      void queryClient.invalidateQueries({
        queryKey: adminKeys.currentOrganization(),
        refetchType: mayHaveMoved ? "active" : "none",
      });
    },
  });
  const isLookingAgain = isPending && variables.input === undefined;
  const isInDoubt = isLookingAgain || error instanceof OutcomeUnknownError;
  const isFoundOut = isInDoubt && kind === "ENTERPRISE";

  return {
    company: isFoundOut ? { name } : data,
    error,
    isPending,
    isInDoubt,
    convert: (input: ConvertInput, options?: OnFailure) =>
      mutate({ input, isInDoubt }, options),
    lookAgain: (options?: OnFailure) => mutate({ isInDoubt }, options),
  };
}

export type CommunityConversion = ReturnType<typeof useConvertCommunity>;
