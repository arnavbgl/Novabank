package nova.customer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/**
 * Full Indian KYC application as submitted in the multipart "application" JSON part.
 * Dates stay as ISO strings here so the validator can report field-level errors
 * instead of failing JSON parsing. Unknown fields are ignored; every known field
 * is re-validated server-side in {@link KycValidator} (never trust the client).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KycApplication(
    String firstName,
    String middleName,
    String lastName,
    String dateOfBirth,
    String gender,
    String fatherOrSpouseName,
    String motherName,
    String maritalStatus,
    String nationality,
    String residentialStatus,
    String mobile,
    String alternateMobile,
    String email,
    String mobileOtp,
    String emailOtp,
    String panNumber,
    Boolean form60,
    String identityDocumentType,
    String identityDocumentNumber,
    String documentIssueDate,
    String documentExpiryDate,
    String houseFlatNumber,
    String buildingStreet,
    String locality,
    String landmark,
    String city,
    String district,
    String state,
    String country,
    String pinCode,
    Boolean permanentSameAsCurrent,
    Address permanentAddress,
    String occupation,
    String employmentType,
    String employerName,
    String designation,
    String annualIncomeRange,
    String sourceOfIncome,
    String taxResidency,
    Boolean politicallyExposed,
    Boolean declarationAccepted,
    Boolean consentAccepted,
    Boolean privacyAccepted,
    String signatureName,
    String declarationPlace,
    String declarationDate,
    BigDecimal initialDeposit) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Address(
      String houseFlatNumber,
      String buildingStreet,
      String locality,
      String landmark,
      String city,
      String district,
      String state,
      String country,
      String pinCode) {}
}
