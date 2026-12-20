package uk.appsthatmatter.atm.agents.bots;

import java.util.List;
import java.util.Optional;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.Prices;

/** The models the bots use. Gemini in production; scripted models in tests. */
public interface Models {

    /** The model for a product bot at this escalation level, with its fallback. */
    ChatModel bot(int escalation);

    /**
     * The model that chooses a product when the router can't tell, or empty to ask the customer
     * instead. It needs no tools.
     */
    default Optional<ChatModel> triage() {
        return Optional.empty();
    }

    /** Every model that may be called, fallbacks included, for start-up checks. */
    List<ChatModel> all();

    /** A price for every model in {@link #all()}, so that cost limits apply. */
    Prices prices();
}
