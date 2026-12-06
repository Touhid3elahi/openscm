package com.openscm.edi;

import java.time.LocalDateTime;
import java.util.List;

/** Public read API of the edi module for use by other modules. */
public interface EdiMessageQuery {

    /** Message counts grouped by direction, transaction set and status for messages created at or after {@code since}. */
    List<EdiMessageCount> countByTypeAndStatusSince(LocalDateTime since);
}
