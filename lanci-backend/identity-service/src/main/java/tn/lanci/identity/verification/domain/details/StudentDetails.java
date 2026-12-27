package tn.lanci.identity.verification.domain.details;

import java.time.LocalDate;

/** The nine fields of the verification form (W04). The CIN number is kept apart once saved. */
public record StudentDetails(
    String fullName,
    String cin,
    LocalDate birthDate,
    String phone,
    String school,
    String fieldOfStudy,
    String studentNumber,
    String academicYear,
    LocalDate cardExpiry) {}
