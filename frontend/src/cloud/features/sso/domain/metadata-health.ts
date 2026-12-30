import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { derivesItsMetadataUrl } from "@/cloud/features/sso/domain/sso-connection";
import type { StatusTone } from "@/components/ui/StatusChip";

/**
 * Whether a SAML connection's published metadata URL answers, derived once for everything that
 * reports it.
 *
 * Named for the URL rather than for "metadata", because the Connect step draws this beside a
 * verdict about the document axonia already holds and two pills both opening with the same word
 * read as one fact contradicting itself.
 *
 * What it decides is which of two things Keycloak is given, and the difference outlives the
 * setup: a URL that has answered at least once is handed over as `metadataDescriptorUrl`, and
 * Keycloak fetches the signing certificates itself from then on, so the customer's certificate
 * rolls over with nobody touching axonia. One that never answered leaves Keycloak with a static
 * certificate copied out of the pasted document, frozen until somebody pastes a newer one.
 *
 * One module because this was two, and they drifted. The Connect step told the two false cases
 * apart - an address that answered once and stopped, and one that has never answered at all - and
 * the credential warning did not, so a connection whose wizard was never finished was told its
 * address "stopped answering" about a stop that never happened. Two derivations over the same two
 * columns is how one of them ends up wrong while the other is right.
 *
 * What a caller draws of this is still the caller's: the Connect step has a whole verdict row and
 * shows the stamp and the sentence, while a chip in a list shows the label alone.
 */
export interface MetadataHealthView {
  tone: StatusTone;
  /** Stands alone. A caller that draws no detail must still say the whole thing with this. */
  label: string;
  /** Only where there is something the label does not already say. */
  detail?: string;
  stampedAt: string | null;
  /**
   * The word before the stamp, because the three verdicts date different facts and one word for
   * all of them would misdate two.
   *
   * A confirmation is the stronger fact and wins wherever there is one. Where there is none the
   * only stamp the row has is when the address was last asked, and that is the case the Connect
   * step's re-check is pressed on: `metadataConfirmedAt` never moves for an address that has
   * never answered, so without this the re-check would come back to an identical line every time.
   */
  stampLabel: string;
}

/**
 * The one case that carries a sentence, because it is the one whose consequence is not obvious:
 * a URL that stopped answering has not taken sign-in down with it.
 *
 * It deliberately promises no more than that. On the descriptor-URL path axonia holds no
 * certificate of its own - the only copy is the broker's cache, and how long that cache survives,
 * a restart included, is unmeasured, as ADR-0040 records for the refresh interval beside it.
 * Claiming certificates are "already on file", as this once did, asserted a durability nobody has
 * checked.
 */
const SIGN_IN_CONTINUES =
  "Sign-in continues on the certificates last fetched from it.";

/**
 * What being stuck on a pasted document actually costs, which is the only reason to care that this
 * address has never answered.
 *
 * It deliberately does not describe axonia's own machinery. Saying when the address gets asked
 * again is a fact about a sweep, not about this connection, and nobody reading a warning about
 * their identity provider has anything to do with it. What they do have something to do with is
 * the certificate: an address that has answered is handed to Keycloak as `metadataDescriptorUrl`
 * and the provider's rollover then costs nobody anything, while this state leaves the broker on a
 * static certificate parsed out of the document that was pasted, frozen until a newer one is. So
 * the sentence names the work that is coming and points at the box directly below it.
 */
const ROLLOVER_NEEDS_A_PASTE =
  "Until it answers, a certificate rollover needs a newer document pasted here.";

/**
 * The same cost, on a connection with no box to paste into.
 *
 * A vendor that publishes one metadata address per application registration has that address
 * derived from the directory ID and the application ID, so there is nothing to paste and
 * {@link ROLLOVER_NEEDS_A_PASTE} would name a control that is not on the screen. What is actually
 * wrong in that state is one of the two identifiers, or a registration that does not publish
 * federation metadata yet, so the sentence points there instead.
 */
const ROLLOVER_NEEDS_THE_REGISTRATION =
  "Until it answers, check the directory ID and the application ID this address is built from.";

/**
 * Whether a document pasted into this connection would actually be used.
 *
 * Mirrors the backend rule rather than restating a preference: `SamlMetadataUrlSource.resolvedInto`
 * resolves the document as `document.orElse(config.samlMetadataXml())` and keeps the URL only when
 * `document.isPresent() || confirmedBefore != null`. So on a connection whose derived address has
 * answered even once, a paste is parsed, previewed, saved, reported successful and dropped on the
 * floor; on one whose address has never answered, the paste is the only thing that can be brokered
 * from, because `isSamlDraft` holds while there is no XML and a DRAFT signs nobody in.
 *
 * Every other SAML connection publishes its own address and is always pasteable, which is why the
 * protocol is asked first and the derivation second.
 */
export function acceptsPastedMetadata(connection: SsoConnection): boolean {
  if (connection.protocol !== "SAML") {
    return false;
  }
  if (!derivesItsMetadataUrl(connection.provider, connection.protocol)) {
    return true;
  }
  return connection.metadataConfirmedAt === null;
}

/**
 * How the metadata address is doing, or null when there is nothing to report: a connection resting
 * on a pasted document has no URL to check, so the daily sweep never asks it anything.
 *
 * A URL that worked and stopped is `danger`: something that was true is not any more, and nobody
 * chose that. One that has never answered is `warning`, because nothing broke - the work simply is
 * not finished, and the control beside the verdict asks again - and drawing the two the same way
 * is how the one that needs somebody today gets read as the one that can wait.
 *
 * The failing verdict never says the URL is wrong. For the vendor this matters to the address is
 * derived rather than typed, and even where it is typed a server that has stopped answering is not
 * a URL somebody mistyped; sending an administrator to correct a correct address is worse than
 * saying only what is known.
 */
export function metadataHealthView(
  connection: SsoConnection,
): MetadataHealthView | null {
  const { samlMetadataUrl, metadataReachable, metadataConfirmedAt } =
    connection;
  if (samlMetadataUrl === null || metadataReachable === null) {
    return null;
  }
  if (metadataReachable) {
    return {
      tone: "success",
      label: "Metadata URL verified",
      stampedAt: metadataConfirmedAt,
      stampLabel: "Last confirmed",
    };
  }
  if (metadataConfirmedAt !== null) {
    return {
      tone: "danger",
      label: "Metadata URL unreachable",
      detail: SIGN_IN_CONTINUES,
      stampedAt: metadataConfirmedAt,
      stampLabel: "Last confirmed",
    };
  }
  return {
    tone: "warning",
    label: "Metadata URL verification pending",
    detail: derivesItsMetadataUrl(connection.provider, connection.protocol)
      ? ROLLOVER_NEEDS_THE_REGISTRATION
      : ROLLOVER_NEEDS_A_PASTE,
    stampedAt: connection.metadataCheckedAt,
    stampLabel: "Last checked",
  };
}
