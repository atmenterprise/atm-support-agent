package uk.appsthatmatter.atm.agents.attachments;

/**
 * Turns a screenshot into text the bots can read. LangBraid 0.1.1 messages have no image part, so
 * images are transcribed by one direct model call instead, and the bot gets the transcription.
 */
public interface ScreenshotReader {

    /** @param inputTokens and outputTokens are 0 when not known */
    record Transcription(String text, long inputTokens, long outputTokens) {}

    Transcription read(byte[] image, String contentType);

    /** Without a vision model: screenshots can't be read. */
    static ScreenshotReader none() {
        return (image, contentType) -> {
            throw new IllegalStateException("Screenshots can't be read in this deployment.");
        };
    }
}
