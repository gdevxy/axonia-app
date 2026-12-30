/**
 * Who axonia is, legally. One record read by every legal document rather than prose repeated
 * across them, so that incorporating changes one file and rewrites none.
 *
 * The documents are written in the third person about axonia for the same reason: the sentences
 * have to read correctly whether the controller is a person or a company.
 */
type ControllerForm = "natural-person" | "company";

export interface Controller {
  readonly legalName: string;
  readonly form: ControllerForm;
  readonly address: readonly string[];
  /** Privacy and data-protection enquiries, which a privacy notice is required to carry. */
  readonly contactEmail: string;
  /** Everything else these documents route to a person. */
  readonly supportEmail: string;
  /** Company or trader number where the jurisdiction requires one in an imprint. */
  readonly registrationNumber?: string;
}

export const CONTROLLER: Controller = {
  legalName: "Gabriel Dinant",
  form: "natural-person",
  address: ["FILL IN BEFORE PUBLISHING", "Switzerland"],
  contactEmail: "privacy@axonia.dev",
  supportEmail: "support@axonia.dev",
};
