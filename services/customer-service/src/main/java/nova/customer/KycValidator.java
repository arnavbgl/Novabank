package nova.customer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import nova.common.ApiException;

/**
 * Server-side validation for the full KYC application. Collects every problem and
 * reports them as "field: message" pairs so the UI can show field-level errors.
 */
final class KycValidator {
  private KycValidator() {}

  static final Set<String> IDENTITY_TYPES = Set.of(
      "Aadhaar", "Passport", "Voter ID", "Driving Licence",
      "NREGA Job Card", "National Population Register Letter");

  /** Indian states and union territories (plus a couple of common aliases). */
  static final Set<String> INDIAN_STATES = Set.of(
      "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh", "Goa",
      "Gujarat", "Haryana", "Himachal Pradesh", "Jharkhand", "Karnataka", "Kerala",
      "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya", "Mizoram", "Nagaland",
      "Odisha", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
      "Uttar Pradesh", "Uttarakhand", "West Bengal",
      "Andaman and Nicobar Islands", "Chandigarh",
      "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "NCT of Delhi",
      "Jammu and Kashmir", "Ladakh", "Lakshadweep", "Puducherry");

  private static final String NAME = "[\\p{L}][\\p{L} .'-]{0,79}";
  private static final String MOBILE = "[6-9][0-9]{9}";
  private static final String EMAIL = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+";

  static String trim(String v) { return v == null ? null : v.trim(); }

  static boolean blank(String v) { return v == null || v.isBlank(); }

  /** Upper-cased identity number with spaces removed (Aadhaar is often typed in groups). */
  static String normalizeId(String v) {
    return v == null ? null : v.trim().toUpperCase(Locale.ROOT).replace(" ", "");
  }

  static String normalizePan(String v) {
    return blank(v) ? null : v.trim().toUpperCase(Locale.ROOT).replace(" ", "");
  }

  static boolean validIdentityNumber(String type, String normalized) {
    if (type == null || normalized == null) return false;
    return switch (type) {
      case "Aadhaar" -> normalized.matches("[0-9]{12}");
      case "Passport" -> normalized.matches("[A-Z][0-9]{7}");
      case "Voter ID" -> normalized.matches("[A-Z]{3}[0-9]{7}");
      case "Driving Licence" -> normalized.matches("[A-Z0-9/-]{8,20}");
      case "NREGA Job Card", "National Population Register Letter" ->
          normalized.matches("[A-Z0-9/-]{6,20}");
      default -> false;
    };
  }

  private static String identityHint(String type) {
    return switch (type == null ? "" : type) {
      case "Aadhaar" -> "must be 12 digits";
      case "Passport" -> "must be one letter followed by 7 digits (e.g. A1234567)";
      case "Voter ID" -> "must be 3 letters followed by 7 digits (e.g. ABC1234567)";
      case "Driving Licence" -> "must be 8-20 letters, digits, '/' or '-'";
      case "NREGA Job Card", "National Population Register Letter" ->
          "must be 6-20 letters, digits, '/' or '-'";
      default -> "is invalid for the selected document type";
    };
  }

  static boolean validMobile(String v) { return v != null && v.trim().matches(MOBILE); }

  static boolean validEmail(String v) {
    return v != null && v.trim().length() <= 200 && v.trim().matches(EMAIL);
  }

  private static LocalDate parseDate(List<String> errors, String field, String value) {
    if (blank(value)) return null;
    try {
      return LocalDate.parse(value.trim());
    } catch (DateTimeParseException e) {
      errors.add(field + ": must be a valid date (YYYY-MM-DD)");
      return null;
    }
  }

  private static void optionalText(List<String> errors, String field, String value, int max) {
    if (!blank(value) && value.trim().length() > max) {
      errors.add(field + ": must be at most " + max + " characters");
    }
  }

  private static void name(List<String> errors, String field, String value, boolean required) {
    if (blank(value)) {
      if (required) errors.add(field + ": is required");
    } else if (!value.trim().matches(NAME)) {
      errors.add(field + ": must contain only letters, spaces, '.' , '-' or '\\''");
    }
  }

  private static void address(List<String> errors, String prefix, String house, String building,
      String locality, String landmark, String city, String district, String state,
      String country, String pinCode) {
    if (blank(house)) errors.add(prefix + "houseFlatNumber: is required");
    optionalText(errors, prefix + "houseFlatNumber", house, 100);
    optionalText(errors, prefix + "buildingStreet", building, 200);
    optionalText(errors, prefix + "locality", locality, 100);
    optionalText(errors, prefix + "landmark", landmark, 100);
    if (blank(city)) errors.add(prefix + "city: is required");
    optionalText(errors, prefix + "city", city, 80);
    optionalText(errors, prefix + "district", district, 80);
    if (blank(state)) {
      errors.add(prefix + "state: is required");
    } else if (INDIAN_STATES.stream().noneMatch(s -> s.equalsIgnoreCase(state.trim()))) {
      errors.add(prefix + "state: must be an Indian state or union territory");
    }
    if (blank(country)) errors.add(prefix + "country: is required");
    optionalText(errors, prefix + "country", country, 80);
    if (blank(pinCode) || !pinCode.trim().matches("[1-9][0-9]{5}")) {
      errors.add(prefix + "pinCode: must be a 6-digit PIN code not starting with 0");
    }
  }

  /**
   * Validates everything except OTP codes and document files (checked by the
   * controller, which knows which files were uploaded).
   */
  static void validate(KycApplication a, boolean hasSignatureFile) {
    if (a == null) throw ApiException.badRequest("application: is required");
    var errors = new ArrayList<String>();

    name(errors, "firstName", a.firstName(), true);
    name(errors, "middleName", a.middleName(), false);
    name(errors, "lastName", a.lastName(), true);

    if (blank(a.dateOfBirth())) {
      errors.add("dateOfBirth: is required");
    } else {
      LocalDate dob = parseDate(errors, "dateOfBirth", a.dateOfBirth());
      if (dob != null) {
        LocalDate today = LocalDate.now();
        if (dob.isAfter(today)) {
          errors.add("dateOfBirth: must not be in the future");
        } else if (Period.between(dob, today).getYears() < 18) {
          errors.add("dateOfBirth: applicant must be at least 18 years old");
        } else if (Period.between(dob, today).getYears() > 120) {
          errors.add("dateOfBirth: is not a plausible date of birth");
        }
      }
    }

    optionalText(errors, "gender", a.gender(), 30);
    name(errors, "fatherOrSpouseName", a.fatherOrSpouseName(), false);
    name(errors, "motherName", a.motherName(), false);
    optionalText(errors, "maritalStatus", a.maritalStatus(), 30);
    if (blank(a.nationality())) errors.add("nationality: is required");
    optionalText(errors, "nationality", a.nationality(), 60);
    if (blank(a.residentialStatus())) errors.add("residentialStatus: is required");
    optionalText(errors, "residentialStatus", a.residentialStatus(), 60);

    if (!validMobile(a.mobile())) {
      errors.add("mobile: must be a 10-digit Indian mobile number starting with 6-9");
    }
    if (!blank(a.alternateMobile()) && !validMobile(a.alternateMobile())) {
      errors.add("alternateMobile: must be a 10-digit Indian mobile number starting with 6-9");
    }
    if (!blank(a.email()) && !validEmail(a.email())) {
      errors.add("email: must be a valid email address");
    }
    if (blank(a.mobileOtp()) || !a.mobileOtp().trim().matches("[0-9]{6}")) {
      errors.add("mobileOtp: must be the 6-digit OTP sent to your mobile");
    }
    if (!blank(a.emailOtp()) && !a.emailOtp().trim().matches("[0-9]{6}")) {
      errors.add("emailOtp: must be the 6-digit OTP sent to your email");
    }

    String pan = normalizePan(a.panNumber());
    if (pan != null && !pan.matches("[A-Z]{5}[0-9]{4}[A-Z]")) {
      errors.add("panNumber: must be in the format ABCDE1234F");
    }
    if (pan == null && !Boolean.TRUE.equals(a.form60())) {
      errors.add("panNumber: provide a PAN number or declare Form 60");
    }

    if (blank(a.identityDocumentType()) || !IDENTITY_TYPES.contains(a.identityDocumentType().trim())) {
      errors.add("identityDocumentType: must be one of " + String.join(", ", IDENTITY_TYPES));
    } else if (!validIdentityNumber(a.identityDocumentType().trim(),
        normalizeId(a.identityDocumentNumber()))) {
      errors.add("identityDocumentNumber: " + identityHint(a.identityDocumentType().trim()));
    }

    LocalDate issue = parseDate(errors, "documentIssueDate", a.documentIssueDate());
    LocalDate expiry = parseDate(errors, "documentExpiryDate", a.documentExpiryDate());
    if (issue != null && issue.isAfter(LocalDate.now())) {
      errors.add("documentIssueDate: must not be in the future");
    }
    if (expiry != null && !expiry.isAfter(LocalDate.now())) {
      errors.add("documentExpiryDate: document has expired; provide a valid document");
    }
    if (issue != null && expiry != null && !expiry.isAfter(issue)) {
      errors.add("documentExpiryDate: must be after the issue date");
    }

    address(errors, "", a.houseFlatNumber(), a.buildingStreet(), a.locality(), a.landmark(),
        a.city(), a.district(), a.state(), a.country(), a.pinCode());

    if (!Boolean.TRUE.equals(a.permanentSameAsCurrent())) {
      var p = a.permanentAddress();
      if (p == null) {
        errors.add("permanentAddress: is required when it differs from the current address");
      } else {
        address(errors, "permanentAddress.", p.houseFlatNumber(), p.buildingStreet(),
            p.locality(), p.landmark(), p.city(), p.district(), p.state(), p.country(),
            p.pinCode());
      }
    }

    optionalText(errors, "occupation", a.occupation(), 100);
    optionalText(errors, "employmentType", a.employmentType(), 60);
    String employment = blank(a.employmentType()) ? ""
        : a.employmentType().trim().toLowerCase(Locale.ROOT);
    if (Set.of("salaried", "self-employed", "self employed", "business", "business owner")
        .contains(employment) && blank(a.employerName())) {
      errors.add("employerName: is required for salaried / self-employed applicants");
    }
    optionalText(errors, "employerName", a.employerName(), 150);
    optionalText(errors, "designation", a.designation(), 100);
    optionalText(errors, "annualIncomeRange", a.annualIncomeRange(), 60);
    optionalText(errors, "sourceOfIncome", a.sourceOfIncome(), 100);
    optionalText(errors, "taxResidency", a.taxResidency(), 100);

    if (!Boolean.TRUE.equals(a.declarationAccepted())) {
      errors.add("declarationAccepted: you must accept the declaration");
    }
    if (!Boolean.TRUE.equals(a.consentAccepted())) {
      errors.add("consentAccepted: you must give consent for KYC verification");
    }
    if (!Boolean.TRUE.equals(a.privacyAccepted())) {
      errors.add("privacyAccepted: you must accept the privacy notice");
    }
    if (!hasSignatureFile && blank(a.signatureName())) {
      errors.add("signatureName: type your full name as signature or upload a signature image");
    }
    name(errors, "signatureName", a.signatureName(), false);
    optionalText(errors, "declarationPlace", a.declarationPlace(), 100);
    LocalDate declaration = parseDate(errors, "declarationDate", a.declarationDate());
    if (declaration != null && declaration.isAfter(LocalDate.now())) {
      errors.add("declarationDate: must not be in the future");
    }

    BigDecimal deposit = a.initialDeposit();
    if (deposit == null || deposit.signum() <= 0) {
      errors.add("initialDeposit: must be greater than 0");
    } else if (deposit.scale() > 2) {
      errors.add("initialDeposit: must have at most 2 decimal places");
    } else if (deposit.compareTo(new BigDecimal("10000000")) > 0) {
      errors.add("initialDeposit: must not exceed 10000000");
    }

    if (!errors.isEmpty()) throw ApiException.badRequest(String.join("; ", errors));
  }

  /** One-line address summary stored in the legacy {@code address} column. */
  static String addressSummary(String house, String building, String locality, String landmark,
      String city, String district, String state, String country, String pinCode) {
    var parts = new ArrayList<String>();
    for (String part : new String[] {house, building, locality, landmark, city, district, state,
        country, pinCode}) {
      if (!blank(part)) parts.add(part.trim());
    }
    String summary = String.join(", ", parts);
    return summary.length() <= 500 ? summary : summary.substring(0, 500);
  }
}
