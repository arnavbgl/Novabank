export interface Person { id: number; name: string; email: string; role: 'Customer' | 'Employee' | 'Admin'; }
export interface Account { id: number; kyc: 'Required' | 'Pending' | 'Verified'; frozen: boolean; }
export interface JournalEntry { ref: string; src: number; dst: number; amount: number; memo: string; created: string; }

/** Metadata for one uploaded KYC document, as returned for staff review. */
export interface KycDocumentMeta {
  type?: string; kind?: string; name?: string;
  fileName?: string; filename?: string; originalFilename?: string;
  contentType?: string; mimeType?: string;
  size?: number; sizeBytes?: number; uploadedAt?: string;
  [key: string]: unknown;
}
/** Free-form KYC application summary attached to a KYC request (server-masked). */
export type KycSummary = Record<string, unknown>;

export interface BankRequest {
  id: number; owner: number; kind: string; source: string; detail: string;
  amount: number; status: string; created: string;
  first_name?: string; last_name?: string;
  government_id_type?: string; government_id_number?: string; address?: string;
  // Full-KYC fields (camelCase or snake_case depending on the service).
  kycSummary?: KycSummary | string; kyc_summary?: KycSummary | string;
  // Flat KYC summary fields as returned by customer-service (masked server-side).
  middle_name?: string; date_of_birth?: string; gender?: string;
  father_or_spouse_name?: string; mother_name?: string; marital_status?: string;
  nationality?: string; residential_status?: string;
  mobile?: string; alternate_mobile?: string; email?: string;
  pan_number?: string; form60?: boolean | number;
  document_issue_date?: string; document_expiry_date?: string;
  city?: string; state?: string; pin_code?: string;
  permanent_same_as_current?: boolean | number; permanent_address?: string;
  occupation?: string; employment_type?: string; employer_name?: string;
  designation?: string; annual_income_range?: string; source_of_income?: string;
  tax_residency?: string; politically_exposed?: boolean | number;
  signature_name?: string; declaration_place?: string; declaration_date?: string;
  documents?: KycDocumentMeta[];
  kycDocuments?: KycDocumentMeta[]; kyc_documents?: KycDocumentMeta[];
}
export interface AuditEntry { id: number; actor: number; operation: string; target: number; outcome: string; detail: string; created: string; }
export interface BankState {
  me: Person; people: Person[]; selected: Person;
  account?: Account; balance?: number; history?: JournalEntry[];
  requests: BankRequest[]; queue?: BankRequest[]; audit?: AuditEntry[];
}
export interface ActionPayload {
  kind: string; id?: number; amount?: number; detail?: string; ref?: string;
  firstName?: string; lastName?: string; governmentIdType?: string;
  governmentIdNumber?: string; address?: string;
}

/** POST /api/kyc/otp response. demoCode is shown in the UI (simulator only). */
export interface KycOtpResponse {
  channel: string; destination: string; demoCode: string;
  expiresInSeconds: number; message: string;
}

export interface KycAddress {
  houseFlatNumber: string; buildingStreet: string; locality: string;
  landmark: string; city: string; district: string; state: string;
  country: string; pinCode: string;
}

/** "application" JSON part of POST /api/kyc (multipart/form-data). */
export interface KycApplication {
  firstName: string; middleName?: string; lastName: string;
  dateOfBirth: string; gender: string;
  fatherOrSpouseName?: string; motherName?: string; maritalStatus?: string;
  nationality: string; residentialStatus: string;
  mobile: string; alternateMobile?: string; email?: string;
  mobileOtp: string; emailOtp?: string;
  panNumber?: string; form60: boolean;
  identityDocumentType: string; identityDocumentNumber: string;
  documentIssueDate?: string; documentExpiryDate?: string;
  houseFlatNumber: string; buildingStreet?: string; locality?: string;
  landmark?: string; city: string; district?: string; state: string;
  country: string; pinCode: string;
  permanentSameAsCurrent: boolean; permanentAddress: KycAddress;
  occupation?: string; employmentType?: string; employerName?: string;
  designation?: string; annualIncomeRange?: string; sourceOfIncome?: string;
  taxResidency?: string; politicallyExposed: boolean;
  declarationAccepted: boolean; consentAccepted: boolean; privacyAccepted: boolean;
  signatureName?: string; declarationPlace?: string; declarationDate?: string;
  initialDeposit: number;
}
