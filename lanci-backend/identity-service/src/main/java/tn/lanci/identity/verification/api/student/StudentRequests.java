package tn.lanci.identity.verification.api.student;

import java.time.LocalDate;
import tn.lanci.identity.verification.app.VerificationModels.DetailsCommand;

/** Bodies of the student endpoints. Missing or wrong values are reported field by field by the use case. */
final class StudentRequests {

  private StudentRequests() {}

  record DetailsRequest(String fullName, String cin, LocalDate birthDate, String phone, String school,
      String fieldOfStudy, String studentNumber, String academicYear, LocalDate cardExpiry) {

    DetailsCommand toCommand() {
      return new DetailsCommand(fullName, cin, birthDate, phone, school, fieldOfStudy, studentNumber,
          academicYear, cardExpiry);
    }
  }

  record ConsentRequest(String version) {}
}
