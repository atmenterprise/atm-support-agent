package uk.appsthatmatter.atm.agents.attachments;

import uk.appsthatmatter.atm.agents.contract.AssistRequest;

/** Where attachments come from: the portal, over signed URLs, in production. */
public interface AttachmentSource {

    /** The file's bytes and content type. */
    record Fetched(byte[] bytes, String contentType) {}

    /** A file that couldn't be read; the message is safe to give the bot. */
    final class AttachmentException extends Exception {
        public AttachmentException(String message) {
            super(message);
        }
    }

    Fetched fetch(AssistRequest.Attachment attachment) throws AttachmentException;

    /** For local runs and tests without a portal: every attachment is unreadable. */
    static AttachmentSource none() {
        return attachment -> {
            throw new AttachmentException("Attachments can't be read in this deployment.");
        };
    }
}
