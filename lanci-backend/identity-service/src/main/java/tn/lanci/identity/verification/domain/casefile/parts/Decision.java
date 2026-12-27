package tn.lanci.identity.verification.domain.casefile.parts;

import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** What a reviewer decided; {@code reason} is null for an approval. */
public record Decision(UUID reviewerId, Instant at, RejectReason reason, String note) {}
