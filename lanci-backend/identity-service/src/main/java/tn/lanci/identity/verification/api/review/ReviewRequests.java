package tn.lanci.identity.verification.api.review;

import tn.lanci.identity.verification.domain.status.RejectReason;

final class ReviewRequests {

  private ReviewRequests() {}

  record RejectRequest(RejectReason reason, String note) {}

  record EscalateRequest(String note) {}
}
