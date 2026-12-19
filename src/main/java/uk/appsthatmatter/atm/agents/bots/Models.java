package uk.appsthatmatter.atm.agents.bots;

import java.util.List;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.Prices;

/** The models the bots use. Gemini in production; scripted models in tests. */
public interface Models {

    /** The model for a product bot at this escalation level, with its fallback. */
    ChatModel bot(int escalation);

    /** Every model that may be called, fallbacks included, for start-up checks. */
    List<ChatModel> all();

    /** A price for every model in {@link #all()}, so that cost limits apply. */
    Prices prices();
}
