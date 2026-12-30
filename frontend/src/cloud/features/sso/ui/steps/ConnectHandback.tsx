import { useEffect, useState } from "react";

import {
  useParseSamlMetadata,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import { messageOf } from "@/cloud/features/sso/domain/action-error";
import { carriedForward } from "@/cloud/features/sso/domain/connection-update";
import type { ParsedSamlFields } from "@/cloud/features/sso/domain/parsed-saml-fields";
import { portalPath } from "@/cloud/features/sso/domain/provider-catalogue";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { PortalPath } from "@/cloud/features/sso/ui/PortalPath";
import type { Failure } from "@/cloud/features/sso/ui/steps/ConnectHandbackResult";
import {
  HandbackOutcome,
  READ_FAILED,
  SAVE_FAILED,
} from "@/cloud/features/sso/ui/steps/ConnectHandbackResult";
import { Button } from "@/components/ui/Button";
import { TextArea } from "@/components/ui/TextArea";
import { ApiError } from "@/lib/api-client";

/**
 * The right-hand half of the Connect step, on SAML: the document that comes back.
 *
 * Its own module because it owns two mutations and a failure of its own, and because inlined it
 * put the step over the 300-line cap. It had an OIDC sibling that recorded an administrator's word
 * that the redirect URI was registered; that button is gone, because the sign-in test one step
 * later proves the same fact and a click proved nothing.
 */

/**
 * How long a paste is left alone before it is read.
 *
 * Reading used to be a button, and it should never have been one: pasting is already the gesture
 * that says "here it is", and a second press to find out whether the paste was any good is a
 * question the screen can answer by itself. The delay exists only so a paste arriving as several
 * change events costs one read rather than several; a real paste is a single event and settles
 * inside it.
 */
const READ_DEBOUNCE_MS = 400;

/** The message shown for a failed read, whatever the cause. Always present, so a rejection that
 *  is not even an Error still says something rather than failing silently. */
const METADATA_COULD_NOT_BE_READ = "The pasted metadata could not be read.";

/**
 * The mandated sentence, plus the provider's own reason when the backend supplied one.
 *
 * `ApiError.detail` carries only what the server actually said - never the synthesized
 * `message` fallback (`Request to ... failed`), never a raw zod message, never a bare
 * `Failed to fetch`. Those are internal strings and none of them may reach the screen; only a
 * `ProblemDetail.detail` earns a place beside the mandated sentence.
 */
function readFailureMessage(e: unknown): string {
  if (!(e instanceof ApiError) || e.detail === undefined) {
    return METADATA_COULD_NOT_BE_READ;
  }
  return `${METADATA_COULD_NOT_BE_READ} ${e.detail}`;
}

interface HandbackProps {
  connection: SsoConnection;
  canWrite: boolean;
}

/** SAML: a document comes back, and receiving it is the checked fact this step ticks on. */
export function MetadataHandback({
  connection,
  canWrite,
}: Readonly<HandbackProps>) {
  const update = useUpdateSsoConnection();
  const parse = useParseSamlMetadata();
  const [xml, setXml] = useState("");
  const [settled, setSettled] = useState("");
  const [parsed, setParsed] = useState<ParsedSamlFields | null>(null);
  const [failure, setFailure] = useState<Failure | null>(null);

  // A preview describes the xml that produced it, not whatever is in the box right now: any edit
  // invalidates it, and so does a read that fails against what is there today.
  function editXml(value: string) {
    setXml(value);
    setParsed(null);
    setFailure(null);
  }

  // The raw paste settles, not a trimmed copy of it. Two reasons, and the first is a defect this
  // had: `editXml` drops the preview on every edit, so if a whitespace-only edit left the settled
  // value equal the read would never re-run and the save would stay shut with no way back. The
  // second is that the read has to answer for the exact text the save will store, and the save
  // stores what was typed.
  useEffect(() => {
    const timer = setTimeout(() => setSettled(xml), READ_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [xml]);

  const { mutate: read } = parse;
  useEffect(() => {
    if (settled.trim() === "") {
      return;
    }
    read(settled, {
      onSuccess: (fields) => {
        setParsed(fields);
        setFailure(null);
      },
      onError: (e) => {
        setParsed(null);
        setFailure({ heading: READ_FAILED, message: readFailureMessage(e) });
      },
    });
  }, [settled, read]);

  function save() {
    setFailure(null);
    update.mutate(
      {
        id: connection.id,
        body: {
          ...carriedForward(connection),
          providerConfig: { samlMetadataXml: xml },
        },
      },
      {
        onSuccess: () => {
          setXml("");
          setSettled("");
          setParsed(null);
        },
        onError: (e) =>
          setFailure({
            heading: SAVE_FAILED,
            message: messageOf(e, "The metadata could not be saved."),
          }),
      },
    );
  }

  const path = portalPath(connection.provider, connection.protocol);
  // Nothing that could not be read can be saved: the backend runs the same parser on both paths,
  // so a document this refuses is one the save would refuse too, one round trip later and with a
  // worse message. Gating on the read is what lets the box carry a single button.
  const canSave = parsed !== null && !update.isPending;

  // Text with no answer against it yet is already being read, whether or not the request has left:
  // the debounce is a few hundred milliseconds of nothing on screen otherwise, right after the
  // paste that is the most likely moment for somebody to wonder whether anything happened.
  const isReading =
    parse.isPending ||
    (xml.trim() !== "" && parsed === null && failure === null);

  return (
    <>
      {path !== null && <PortalPath segments={path} />}
      {canWrite && (
        <>
          <TextArea
            label="IdP metadata XML"
            value={xml}
            onChange={editXml}
            rows={6}
          />
          <div>
            <Button onPress={save} isDisabled={!canSave}>
              {update.isPending ? "Saving…" : "Save metadata"}
            </Button>
          </div>
          <HandbackOutcome
            isReading={isReading}
            parsed={parsed}
            failure={failure}
          />
        </>
      )}
    </>
  );
}
