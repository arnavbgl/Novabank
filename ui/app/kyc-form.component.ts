import { Component, ElementRef, OnDestroy, ViewChild, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankStateService } from './bank-state.service';
import { KycAddress, KycApplication } from './models';

type FileKey = 'photograph' | 'panCard' | 'identityProof' | 'addressProof' | 'signature' | 'selfie';

const MAX_FILE_BYTES = 5 * 1024 * 1024;
const DOC_EXTS = ['pdf', 'jpg', 'jpeg', 'png'];
const IMAGE_EXTS = ['jpg', 'jpeg', 'png'];

/**
 * Full KYC application: 7 sections, mobile/email OTP (simulator demo code),
 * document uploads and a live-selfie camera capture with upload fallback.
 * Posts multipart/form-data to /api/kyc: "application" JSON part plus file
 * parts photograph, panCard, identityProof, addressProof, signature, selfie.
 * Client validation mirrors the contract; the server validates again and its
 * error message is shown verbatim on failure.
 */
@Component({
  selector: 'kyc-form',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <p>Complete all seven sections. Use fictional information only in this simulator.
     Your initial deposit is credited after an employee or admin approves the application.</p>
  <div class="progress-wrap" role="progressbar" [attr.aria-valuenow]="progressPercent"
       aria-valuemin="0" aria-valuemax="100">
    <div class="progress-bar" [style.width.%]="progressPercent"></div>
  </div>
  <sub>{{completedSections}} of 7 sections complete</sub>
  <div class="section-nav">
    @for (name of sectionNames; track name; let i = $index) {
      <a [href]="'#kyc-section-' + (i + 1)" [class.done]="sectionComplete(i)"
         [class.active]="activeSection === i" (click)="goToSection(i, $event)">
        {{i + 1}}. {{name}}{{sectionComplete(i) ? ' ✓' : ''}}</a>}
  </div>

  <form class="kyc-form" (ngSubmit)="submit()" novalidate>

    <fieldset id="kyc-section-1"><legend>1. Personal details</legend>
      <div class="form-grid">
        <div><label>First name <span class="req">*</span>
          <input name="firstName" required maxlength="50" autocomplete="given-name"
            [(ngModel)]="kyc.firstName" (blur)="touch('firstName')"></label>
          @if (showError('firstName')) { <p class="field-error">{{errorText('firstName')}}</p> }</div>
        <div><label>Middle name
          <input name="middleName" maxlength="50" [(ngModel)]="kyc.middleName"
            (blur)="touch('middleName')"></label>
          @if (showError('middleName')) { <p class="field-error">{{errorText('middleName')}}</p> }</div>
        <div><label>Last name <span class="req">*</span>
          <input name="lastName" required maxlength="50" autocomplete="family-name"
            [(ngModel)]="kyc.lastName" (blur)="touch('lastName')"></label>
          @if (showError('lastName')) { <p class="field-error">{{errorText('lastName')}}</p> }</div>
        <div><label>Date of birth <span class="req">*</span>
          <input name="dateOfBirth" type="date" required [max]="maxDob"
            [(ngModel)]="kyc.dateOfBirth" (blur)="touch('dateOfBirth')"></label>
          <span class="hint">You must be 18 or older.</span>
          @if (showError('dateOfBirth')) { <p class="field-error">{{errorText('dateOfBirth')}}</p> }</div>
        <div class="wide"><label>Gender <span class="req">*</span></label>
          <div class="radio-row">
            @for (g of genders; track g) {
              <label><input type="radio" name="gender" [value]="g"
                [(ngModel)]="kyc.gender" (change)="touch('gender')">{{g}}</label>}
          </div>
          @if (showError('gender')) { <p class="field-error">{{errorText('gender')}}</p> }</div>
        <div><label>Father / spouse name
          <input name="fatherOrSpouseName" maxlength="80" [(ngModel)]="kyc.fatherOrSpouseName"
            (blur)="touch('fatherOrSpouseName')"></label>
          @if (showError('fatherOrSpouseName')) { <p class="field-error">{{errorText('fatherOrSpouseName')}}</p> }</div>
        <div><label>Mother name
          <input name="motherName" maxlength="80" [(ngModel)]="kyc.motherName"
            (blur)="touch('motherName')"></label>
          @if (showError('motherName')) { <p class="field-error">{{errorText('motherName')}}</p> }</div>
        <div><label>Marital status
          <select name="maritalStatus" [(ngModel)]="kyc.maritalStatus" (change)="touch('maritalStatus')">
            <option value="">Select…</option>
            @for (m of maritalStatuses; track m) { <option [value]="m">{{m}}</option> }
          </select></label></div>
        <div><label>Nationality <span class="req">*</span>
          <select name="nationality" required [(ngModel)]="kyc.nationality" (change)="touch('nationality')">
            <option value="" disabled>Select nationality</option>
            @for (n of nationalities; track n) { <option [value]="n">{{n}}</option> }
          </select></label>
          @if (showError('nationality')) { <p class="field-error">{{errorText('nationality')}}</p> }</div>
        <div><label>Residential status <span class="req">*</span>
          <select name="residentialStatus" required [(ngModel)]="kyc.residentialStatus"
            (change)="touch('residentialStatus')">
            <option value="" disabled>Select status</option>
            @for (r of residentialStatuses; track r) { <option [value]="r">{{r}}</option> }
          </select></label>
          @if (showError('residentialStatus')) { <p class="field-error">{{errorText('residentialStatus')}}</p> }</div>
        <div class="wide"><label>Photograph (JPG/PNG, max 5 MB)
          <input type="file" name="photograph" accept=".jpg,.jpeg,.png,image/jpeg,image/png"
            (change)="onFile('photograph', $event)"></label>
          @if (files.photograph) {
            <img class="preview" [src]="previews.photograph" alt="Photograph preview">
            <p class="file-meta">{{files.photograph.name}} · {{fileSize(files.photograph)}}
              <button type="button" class="soft" (click)="clearFile('photograph')">Remove</button></p>}
          @if (showError('file.photograph')) { <p class="field-error">{{errorText('file.photograph')}}</p> }</div>
      </div>
    </fieldset>

    <fieldset id="kyc-section-2"><legend>2. Contact details &amp; OTP verification</legend>
      <div class="form-grid">
        <div><label>Mobile number <span class="req">*</span>
          <input name="mobile" required maxlength="10" inputmode="numeric" autocomplete="tel"
            placeholder="10-digit mobile starting 6–9"
            [(ngModel)]="kyc.mobile" (blur)="touch('mobile')"></label>
          @if (showError('mobile')) { <p class="field-error">{{errorText('mobile')}}</p> }
          <button type="button" [disabled]="mobileOtpBusy" (click)="sendOtp('mobile')">
            {{mobileDemoCode ? 'Resend mobile OTP' : 'Send OTP'}}</button>
          @if (mobileDemoCode) {
            <p class="otp-demo">Simulator OTP (demo only): {{mobileDemoCode}}
              <span class="hint">Expires in {{mobileOtpExpiry}} seconds. No real SMS is sent.</span></p>}
          @if (otpErrors.mobile) { <p class="field-error">{{otpErrors.mobile}}</p> }</div>
        <div><label>Mobile OTP <span class="req">*</span>
          <input name="mobileOtp" required maxlength="6" inputmode="numeric" autocomplete="one-time-code"
            placeholder="Enter OTP" [(ngModel)]="kyc.mobileOtp" (blur)="touch('mobileOtp')"></label>
          @if (showError('mobileOtp')) { <p class="field-error">{{errorText('mobileOtp')}}</p> }</div>
        <div><label>Alternate mobile
          <input name="alternateMobile" maxlength="10" inputmode="numeric"
            [(ngModel)]="kyc.alternateMobile" (blur)="touch('alternateMobile')"></label>
          @if (showError('alternateMobile')) { <p class="field-error">{{errorText('alternateMobile')}}</p> }</div>
        <div><label>Email
          <input name="email" type="email" maxlength="120" autocomplete="email"
            [(ngModel)]="kyc.email" (blur)="touch('email')"></label>
          @if (showError('email')) { <p class="field-error">{{errorText('email')}}</p> }
          <button type="button" [disabled]="emailOtpBusy" (click)="sendOtp('email')">
            {{emailDemoCode ? 'Resend email OTP' : 'Send OTP'}}</button>
          @if (emailDemoCode) {
            <p class="otp-demo">Simulator OTP (demo only): {{emailDemoCode}}
              <span class="hint">Expires in {{emailOtpExpiry}} seconds. No real email is sent.</span></p>}
          @if (otpErrors.email) { <p class="field-error">{{otpErrors.email}}</p> }</div>
        <div><label>Email OTP (optional — verify your email)
          <input name="emailOtp" maxlength="6" inputmode="numeric" autocomplete="one-time-code"
            placeholder="Enter OTP" [(ngModel)]="kyc.emailOtp" (blur)="touch('emailOtp')"></label>
          @if (showError('emailOtp')) { <p class="field-error">{{errorText('emailOtp')}}</p> }</div>
      </div>
    </fieldset>

    <fieldset id="kyc-section-3"><legend>3. Identity details</legend>
      <div class="form-grid">
        <div><label>PAN number {{kyc.form60 ? '(optional with Form 60)' : '*'}}
          <input name="panNumber" maxlength="10" autocomplete="off" placeholder="ABCDE1234F"
            [ngModel]="kyc.panNumber" (ngModelChange)="kyc.panNumber = upper($event)"
            (blur)="touch('panNumber')"></label>
          <span class="hint">Format: 5 letters, 4 digits, 1 letter.</span>
          @if (showError('panNumber')) { <p class="field-error">{{errorText('panNumber')}}</p> }</div>
        <div class="check-row"><label>
          <input type="checkbox" name="form60" [(ngModel)]="kyc.form60" (change)="touch('panNumber')">
          I do not have a PAN — submitting Form 60 declaration instead</label></div>
        <div><label>Identity document type <span class="req">*</span>
          <select name="identityDocumentType" required [(ngModel)]="kyc.identityDocumentType"
            (change)="touch('identityDocumentType'); touch('identityDocumentNumber')">
            <option value="" disabled>Select document</option>
            @for (d of identityDocumentTypes; track d) { <option [value]="d">{{d}}</option> }
          </select></label>
          @if (showError('identityDocumentType')) { <p class="field-error">{{errorText('identityDocumentType')}}</p> }</div>
        <div><label>Identity document number <span class="req">*</span>
          <input name="identityDocumentNumber" required maxlength="30" autocomplete="off"
            [placeholder]="identityHint"
            [ngModel]="kyc.identityDocumentNumber"
            (ngModelChange)="kyc.identityDocumentNumber = upper($event)"
            (blur)="touch('identityDocumentNumber')"></label>
          <span class="hint">{{identityHint}}</span>
          @if (showError('identityDocumentNumber')) { <p class="field-error">{{errorText('identityDocumentNumber')}}</p> }</div>
        <div><label>Document issue date
          <input name="documentIssueDate" type="date" [max]="today"
            [(ngModel)]="kyc.documentIssueDate" (blur)="touch('documentIssueDate')"></label>
          @if (showError('documentIssueDate')) { <p class="field-error">{{errorText('documentIssueDate')}}</p> }</div>
        <div><label>Document expiry date
          <input name="documentExpiryDate" type="date" [min]="today"
            [(ngModel)]="kyc.documentExpiryDate" (blur)="touch('documentExpiryDate')"></label>
          @if (showError('documentExpiryDate')) { <p class="field-error">{{errorText('documentExpiryDate')}}</p> }</div>
        <div class="wide"><label>Identity proof upload <span class="req">*</span> (PDF/JPG/PNG, max 5 MB)
          <input type="file" name="identityProof" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
            (change)="onFile('identityProof', $event)"></label>
          @if (files.identityProof) {
            <p class="file-meta">{{files.identityProof.name}} · {{fileSize(files.identityProof)}}
              <button type="button" class="soft" (click)="clearFile('identityProof')">Remove</button></p>}
          @if (showError('file.identityProof')) { <p class="field-error">{{errorText('file.identityProof')}}</p> }</div>
      </div>
    </fieldset>

    <fieldset id="kyc-section-4"><legend>4. Address details</legend>
      <div class="form-grid">
        <div><label>House / flat number <span class="req">*</span>
          <input name="houseFlatNumber" required maxlength="60" autocomplete="address-line1"
            [(ngModel)]="kyc.houseFlatNumber" (blur)="touch('houseFlatNumber')"></label>
          @if (showError('houseFlatNumber')) { <p class="field-error">{{errorText('houseFlatNumber')}}</p> }</div>
        <div><label>Building / street
          <input name="buildingStreet" maxlength="120" autocomplete="address-line2"
            [(ngModel)]="kyc.buildingStreet" (blur)="touch('buildingStreet')"></label></div>
        <div><label>Locality / area
          <input name="locality" maxlength="80" [(ngModel)]="kyc.locality"
            (blur)="touch('locality')"></label></div>
        <div><label>Landmark
          <input name="landmark" maxlength="80" [(ngModel)]="kyc.landmark"
            (blur)="touch('landmark')"></label></div>
        <div><label>City <span class="req">*</span>
          <input name="city" required maxlength="60" autocomplete="address-level2"
            [(ngModel)]="kyc.city" (blur)="touch('city')"></label>
          @if (showError('city')) { <p class="field-error">{{errorText('city')}}</p> }</div>
        <div><label>District
          <input name="district" maxlength="60" [(ngModel)]="kyc.district"
            (blur)="touch('district')"></label></div>
        <div><label>State / UT <span class="req">*</span>
          <select name="state" required [(ngModel)]="kyc.state" (change)="touch('state')">
            <option value="" disabled>Select state / UT</option>
            @for (s of states; track s) { <option [value]="s">{{s}}</option> }
          </select></label>
          @if (showError('state')) { <p class="field-error">{{errorText('state')}}</p> }</div>
        <div><label>Country <span class="req">*</span>
          <select name="country" required [(ngModel)]="kyc.country" (change)="touch('country')">
            @for (c of countries; track c) { <option [value]="c">{{c}}</option> }
          </select></label>
          @if (showError('country')) { <p class="field-error">{{errorText('country')}}</p> }</div>
        <div><label>PIN code <span class="req">*</span>
          <input name="pinCode" required maxlength="6" inputmode="numeric" autocomplete="postal-code"
            placeholder="6-digit PIN" [(ngModel)]="kyc.pinCode" (blur)="touch('pinCode')"></label>
          @if (showError('pinCode')) { <p class="field-error">{{errorText('pinCode')}}</p> }</div>
        <div class="wide"><label>Address proof upload (PDF/JPG/PNG, max 5 MB)
          <input type="file" name="addressProof" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
            (change)="onFile('addressProof', $event)"></label>
          @if (files.addressProof) {
            <p class="file-meta">{{files.addressProof.name}} · {{fileSize(files.addressProof)}}
              <button type="button" class="soft" (click)="clearFile('addressProof')">Remove</button></p>}
          @if (showError('file.addressProof')) { <p class="field-error">{{errorText('file.addressProof')}}</p> }</div>
        <div class="wide check-row"><label>
          <input type="checkbox" name="permanentSameAsCurrent"
            [(ngModel)]="kyc.permanentSameAsCurrent">
          Permanent address is the same as current address</label></div>
      </div>
      @if (!kyc.permanentSameAsCurrent) {
        <h3>Permanent address</h3>
        <div class="form-grid">
          <div><label>House / flat number <span class="req">*</span>
            <input name="permHouseFlatNumber" required maxlength="60"
              [(ngModel)]="perm.houseFlatNumber" (blur)="touch('perm.houseFlatNumber')"></label>
            @if (showError('perm.houseFlatNumber')) { <p class="field-error">{{errorText('perm.houseFlatNumber')}}</p> }</div>
          <div><label>Building / street
            <input name="permBuildingStreet" maxlength="120" [(ngModel)]="perm.buildingStreet"></label></div>
          <div><label>Locality / area
            <input name="permLocality" maxlength="80" [(ngModel)]="perm.locality"></label></div>
          <div><label>Landmark
            <input name="permLandmark" maxlength="80" [(ngModel)]="perm.landmark"></label></div>
          <div><label>City <span class="req">*</span>
            <input name="permCity" required maxlength="60"
              [(ngModel)]="perm.city" (blur)="touch('perm.city')"></label>
            @if (showError('perm.city')) { <p class="field-error">{{errorText('perm.city')}}</p> }</div>
          <div><label>District
            <input name="permDistrict" maxlength="60" [(ngModel)]="perm.district"></label></div>
          <div><label>State / UT <span class="req">*</span>
            <select name="permState" required [(ngModel)]="perm.state" (change)="touch('perm.state')">
              <option value="" disabled>Select state / UT</option>
              @for (s of states; track s) { <option [value]="s">{{s}}</option> }
            </select></label>
            @if (showError('perm.state')) { <p class="field-error">{{errorText('perm.state')}}</p> }</div>
          <div><label>Country <span class="req">*</span>
            <select name="permCountry" required [(ngModel)]="perm.country" (change)="touch('perm.country')">
              @for (c of countries; track c) { <option [value]="c">{{c}}</option> }
            </select></label>
            @if (showError('perm.country')) { <p class="field-error">{{errorText('perm.country')}}</p> }</div>
          <div><label>PIN code <span class="req">*</span>
            <input name="permPinCode" required maxlength="6" inputmode="numeric"
              placeholder="6-digit PIN" [(ngModel)]="perm.pinCode" (blur)="touch('perm.pinCode')"></label>
            @if (showError('perm.pinCode')) { <p class="field-error">{{errorText('perm.pinCode')}}</p> }</div>
        </div>
      }
    </fieldset>

    <fieldset id="kyc-section-5"><legend>5. Professional &amp; financial details</legend>
      <div class="form-grid">
        <div><label>Occupation
          <select name="occupation" [(ngModel)]="kyc.occupation" (change)="touch('occupation')">
            <option value="">Select…</option>
            @for (o of occupations; track o) { <option [value]="o">{{o}}</option> }
          </select></label></div>
        <div><label>Employment type
          <select name="employmentType" [(ngModel)]="kyc.employmentType" (change)="touch('employmentType')">
            <option value="">Select…</option>
            @for (e of employmentTypes; track e) { <option [value]="e">{{e}}</option> }
          </select></label></div>
        @if (employerRelevant) {
          <div><label>Employer name <span class="req">*</span>
            <input name="employerName" required maxlength="120"
              [(ngModel)]="kyc.employerName" (blur)="touch('employerName')"></label>
            @if (showError('employerName')) { <p class="field-error">{{errorText('employerName')}}</p> }</div>
          <div><label>Designation
            <input name="designation" maxlength="80" [(ngModel)]="kyc.designation"
              (blur)="touch('designation')"></label></div>
        }
        <div><label>Annual income range
          <select name="annualIncomeRange" [(ngModel)]="kyc.annualIncomeRange">
            <option value="">Select…</option>
            @for (r of incomeRanges; track r) { <option [value]="r">{{r}}</option> }
          </select></label></div>
        <div><label>Source of income
          <select name="sourceOfIncome" [(ngModel)]="kyc.sourceOfIncome">
            <option value="">Select…</option>
            @for (s of incomeSources; track s) { <option [value]="s">{{s}}</option> }
          </select></label></div>
        <div><label>Tax residency
          <select name="taxResidency" [(ngModel)]="kyc.taxResidency">
            <option value="">Select…</option>
            @for (t of taxResidencies; track t) { <option [value]="t">{{t}}</option> }
          </select></label></div>
        <div class="wide"><label>Are you a politically exposed person (PEP)? <span class="req">*</span></label>
          <div class="radio-row">
            <label><input type="radio" name="politicallyExposed" [value]="true"
              [(ngModel)]="kyc.politicallyExposed" (change)="touch('politicallyExposed')">Yes</label>
            <label><input type="radio" name="politicallyExposed" [value]="false"
              [(ngModel)]="kyc.politicallyExposed" (change)="touch('politicallyExposed')">No</label>
          </div>
          @if (showError('politicallyExposed')) { <p class="field-error">{{errorText('politicallyExposed')}}</p> }</div>
      </div>
    </fieldset>

    <fieldset id="kyc-section-6"><legend>6. Document uploads</legend>
      <p class="hint">Photograph, identity proof and address proof are uploaded in
         sections 1, 3 and 4. Checklist:</p>
      <ul class="doc-check">
        @for (doc of docChecklist; track doc.key) {
          <li>{{doc.file ? '✓' : '○'}} {{doc.label}}{{doc.required ? ' *' : ''}}
            @if (doc.file) { — {{doc.file.name}} · {{fileSize(doc.file)}} }
            @else { — not uploaded yet }</li>}
      </ul>
      <div class="form-grid">
        <div><label>PAN card {{kyc.form60 ? '(not needed with Form 60)' : ''}} (PDF/JPG/PNG, max 5 MB)
          <input type="file" name="panCard" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
            (change)="onFile('panCard', $event)"></label>
          @if (files.panCard) {
            <p class="file-meta">{{files.panCard.name}} · {{fileSize(files.panCard)}}
              <button type="button" class="soft" (click)="clearFile('panCard')">Remove</button></p>}
          @if (showError('file.panCard')) { <p class="field-error">{{errorText('file.panCard')}}</p> }</div>
        <div><label>Signature (JPG/PNG, max 5 MB)
          <input type="file" name="signature" accept=".jpg,.jpeg,.png,image/jpeg,image/png"
            (change)="onFile('signature', $event)"></label>
          @if (files.signature) {
            <img class="preview" [src]="previews.signature" alt="Signature preview">
            <p class="file-meta">{{files.signature.name}} · {{fileSize(files.signature)}}
              <button type="button" class="soft" (click)="clearFile('signature')">Remove</button></p>}
          @if (showError('file.signature')) { <p class="field-error">{{errorText('file.signature')}}</p> }</div>
        <div class="wide"><label>Live selfie</label>
          <p class="hint">Take a selfie with your camera, or upload one instead (JPG/PNG, max 5 MB).</p>
          @if (!cameraOn) {
            <button type="button" class="soft" (click)="startCamera()">Start camera</button>
          } @else {
            <video #selfieVideo class="preview" autoplay playsinline muted></video>
            <button type="button" (click)="captureSelfie()">Capture selfie</button>
            <button type="button" class="soft" (click)="stopCamera()">Cancel camera</button>
          }
          @if (cameraError) { <p class="field-error">{{cameraError}}</p> }
          <label>…or upload a selfie
            <input type="file" name="selfie" accept=".jpg,.jpeg,.png,image/jpeg,image/png"
              (change)="onFile('selfie', $event)"></label>
          @if (files.selfie) {
            <img class="preview" [src]="previews.selfie" alt="Selfie preview">
            <p class="file-meta">{{files.selfie.name}} · {{fileSize(files.selfie)}}
              <button type="button" class="soft" (click)="clearFile('selfie')">Remove</button></p>}
          @if (showError('file.selfie')) { <p class="field-error">{{errorText('file.selfie')}}</p> }</div>
      </div>
    </fieldset>

    <fieldset id="kyc-section-7"><legend>7. Declaration &amp; consent</legend>
      <div class="check-row"><label>
        <input type="checkbox" name="declarationAccepted" required
          [(ngModel)]="kyc.declarationAccepted" (change)="touch('declarationAccepted')">
        I declare that the information provided is true and correct, and I understand
        that a false declaration may lead to rejection of this application. <span class="req">*</span></label></div>
      @if (showError('declarationAccepted')) { <p class="field-error">{{errorText('declarationAccepted')}}</p> }
      <div class="check-row"><label>
        <input type="checkbox" name="consentAccepted" required
          [(ngModel)]="kyc.consentAccepted" (change)="touch('consentAccepted')">
        I consent to NovaBank verifying my identity documents and contacting me about
        this application. <span class="req">*</span></label></div>
      @if (showError('consentAccepted')) { <p class="field-error">{{errorText('consentAccepted')}}</p> }
      <div class="check-row"><label>
        <input type="checkbox" name="privacyAccepted" required
          [(ngModel)]="kyc.privacyAccepted" (change)="touch('privacyAccepted')">
        I accept the privacy notice for processing my personal data for account opening. <span class="req">*</span></label></div>
      @if (showError('privacyAccepted')) { <p class="field-error">{{errorText('privacyAccepted')}}</p> }
      <div class="form-grid">
        <div><label>Typed signature (full name — or upload signature in section 6)
          <input name="signatureName" maxlength="80" placeholder="Type your full name"
            [(ngModel)]="kyc.signatureName" (blur)="touch('signatureName')"></label>
          @if (showError('signatureName')) { <p class="field-error">{{errorText('signatureName')}}</p> }</div>
        <div><label>Declaration place
          <input name="declarationPlace" maxlength="60" [(ngModel)]="kyc.declarationPlace"
            (blur)="touch('declarationPlace')"></label></div>
        <div><label>Declaration date
          <input name="declarationDate" type="date" [max]="today"
            [(ngModel)]="kyc.declarationDate" (blur)="touch('declarationDate')"></label>
          @if (showError('declarationDate')) { <p class="field-error">{{errorText('declarationDate')}}</p> }</div>
        <div><label>Initial deposit (₹) <span class="req">*</span>
          <input name="initialDeposit" type="number" required min="0.01" max="10000000" step="0.01"
            [(ngModel)]="kyc.initialDeposit" (blur)="touch('initialDeposit')"></label>
          <span class="hint">Credited to your account after approval.</span>
          @if (showError('initialDeposit')) { <p class="field-error">{{errorText('initialDeposit')}}</p> }</div>
      </div>
    </fieldset>

    @if (submitError) { <p class="alert" role="alert">{{submitError}}</p> }
    @if (!isValid) {
      <p class="hint">Still to complete: {{incompleteSections}}. The submit button
         enables once every required field and document is valid.</p>}
    <button [disabled]="bank.busy || !isValid">
      {{bank.busy ? 'Submitting…' : 'Submit KYC for review'}}</button>
  </form>
`,
})
export class KycFormComponent implements OnDestroy {
  sectionNames = ['Personal', 'Contact & OTP', 'Identity', 'Address',
    'Professional & financial', 'Documents', 'Declaration & consent'];
  genders = ['Male', 'Female', 'Other'];
  maritalStatuses = ['Single', 'Married', 'Divorced', 'Widowed', 'Separated'];
  nationalities = ['Indian', 'American', 'British', 'Canadian', 'Australian',
    'Emirati', 'Singaporean', 'German', 'French', 'Japanese', 'Other'];
  residentialStatuses = ['Resident', 'NRI', 'PIO', 'OCI', 'Foreign National'];
  identityDocumentTypes = ['Aadhaar', 'Passport', 'Voter ID', 'Driving Licence',
    'NREGA Job Card', 'National Population Register Letter'];
  states = ['Andhra Pradesh', 'Arunachal Pradesh', 'Assam', 'Bihar', 'Chhattisgarh',
    'Goa', 'Gujarat', 'Haryana', 'Himachal Pradesh', 'Jharkhand', 'Karnataka',
    'Kerala', 'Madhya Pradesh', 'Maharashtra', 'Manipur', 'Meghalaya', 'Mizoram',
    'Nagaland', 'Odisha', 'Punjab', 'Rajasthan', 'Sikkim', 'Tamil Nadu', 'Telangana',
    'Tripura', 'Uttar Pradesh', 'Uttarakhand', 'West Bengal',
    'Andaman and Nicobar Islands', 'Chandigarh',
    'Dadra and Nagar Haveli and Daman and Diu', 'Delhi', 'Jammu and Kashmir',
    'Ladakh', 'Lakshadweep', 'Puducherry'];
  countries = ['India', 'United States', 'United Kingdom', 'Canada', 'Australia',
    'United Arab Emirates', 'Singapore', 'Germany', 'France', 'Japan', 'Other'];
  occupations = ['Salaried', 'Self-employed', 'Business owner', 'Professional',
    'Student', 'Homemaker', 'Retired', 'Farmer', 'Unemployed', 'Other'];
  employmentTypes = ['Full-time', 'Part-time', 'Contract', 'Self-employed',
    'Not employed', 'Other'];
  incomeRanges = ['Below ₹2.5 lakh', '₹2.5–5 lakh', '₹5–10 lakh', '₹10–25 lakh',
    '₹25–50 lakh', 'Above ₹50 lakh'];
  incomeSources = ['Salary', 'Business income', 'Professional fees', 'Agriculture',
    'Rental income', 'Investments', 'Pension', 'Other'];
  taxResidencies = ['India only', 'India and another country', 'Another country only'];

  today = isoDate(new Date());
  maxDob = isoDate(new Date(new Date().getFullYear() - 18,
    new Date().getMonth(), new Date().getDate()));

  kyc = {
    firstName: '', middleName: '', lastName: '', dateOfBirth: '', gender: '',
    fatherOrSpouseName: '', motherName: '', maritalStatus: '',
    nationality: 'Indian', residentialStatus: 'Resident',
    mobile: '', alternateMobile: '', email: '', mobileOtp: '', emailOtp: '',
    panNumber: '', form60: false,
    identityDocumentType: '', identityDocumentNumber: '',
    documentIssueDate: '', documentExpiryDate: '',
    houseFlatNumber: '', buildingStreet: '', locality: '', landmark: '',
    city: '', district: '', state: '', country: 'India', pinCode: '',
    permanentSameAsCurrent: true,
    occupation: '', employmentType: '', employerName: '', designation: '',
    annualIncomeRange: '', sourceOfIncome: '', taxResidency: '',
    politicallyExposed: null as boolean | null,
    declarationAccepted: false, consentAccepted: false, privacyAccepted: false,
    signatureName: '', declarationPlace: '', declarationDate: this.today,
    initialDeposit: null as number | null,
  };
  perm: KycAddress = {
    houseFlatNumber: '', buildingStreet: '', locality: '', landmark: '',
    city: '', district: '', state: '', country: 'India', pinCode: '',
  };
  files: Record<FileKey, File | null> = {
    photograph: null, panCard: null, identityProof: null,
    addressProof: null, signature: null, selfie: null,
  };
  previews: Partial<Record<FileKey, string>> = {};
  private fileErrors: Partial<Record<FileKey, string>> = {};
  private touched = new Set<string>();
  submitAttempted = false;
  submitError = '';

  mobileOtpBusy = false; emailOtpBusy = false;
  mobileDemoCode = ''; emailDemoCode = '';
  mobileOtpExpiry = 0; emailOtpExpiry = 0;
  otpErrors: { mobile: string; email: string } = { mobile: '', email: '' };

  cameraOn = false;
  cameraError = '';
  private stream: MediaStream | null = null;
  @ViewChild('selfieVideo') selfieVideo?: ElementRef<HTMLVideoElement>;

  bank = inject(BankStateService);

  constructor() {
    const me = this.bank.state?.me;
    if (me) {
      const parts = me.name.trim().split(/\s+/);
      this.kyc.firstName = parts[0] ?? '';
      this.kyc.lastName = parts.slice(1).join(' ');
      this.kyc.email = me.email;
    }
  }

  // ---- validation -------------------------------------------------------

  private static readonly NAME = /^[A-Za-z][A-Za-z .'-]{0,79}$/;
  private static readonly MOBILE = /^[6-9][0-9]{9}$/;
  private static readonly EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
  private static readonly PAN = /^[A-Z]{5}[0-9]{4}[A-Z]$/;
  private static readonly PIN = /^[1-9][0-9]{5}$/;
  private static readonly OTP = /^[0-9]{6}$/;
  private static readonly ID_PATTERNS: Record<string, { pattern: RegExp; hint: string }> = {
    Aadhaar: { pattern: /^[0-9]{12}$/, hint: '12 digits, no spaces (e.g. 234567890123)' },
    Passport: { pattern: /^[A-Z][0-9]{7}$/, hint: '1 letter followed by 7 digits (e.g. A1234567)' },
    'Voter ID': { pattern: /^[A-Z]{3}[0-9]{7}$/, hint: '3 letters followed by 7 digits (e.g. ABC1234567)' },
    'Driving Licence': { pattern: /^[A-Z0-9/-]{8,20}$/, hint: 'Licence number as printed, 8–20 characters' },
    'NREGA Job Card': { pattern: /^[A-Z0-9/-]{6,20}$/, hint: 'Job card number as printed (6–20 characters)' },
    'National Population Register Letter': { pattern: /^[A-Z0-9/-]{6,20}$/, hint: 'Letter reference number as printed (6–20 characters)' },
  };
  private static readonly SECTION_KEYS: string[][] = [
    ['firstName', 'middleName', 'lastName', 'dateOfBirth', 'gender',
      'fatherOrSpouseName', 'motherName', 'maritalStatus', 'nationality',
      'residentialStatus', 'file.photograph'],
    ['mobile', 'alternateMobile', 'email', 'mobileOtp', 'emailOtp'],
    ['panNumber', 'identityDocumentType', 'identityDocumentNumber',
      'documentIssueDate', 'documentExpiryDate', 'file.identityProof'],
    ['houseFlatNumber', 'city', 'state', 'country', 'pinCode',
      'perm.houseFlatNumber', 'perm.city', 'perm.state', 'perm.country',
      'perm.pinCode', 'file.addressProof'],
    ['occupation', 'employmentType', 'employerName', 'politicallyExposed'],
    ['file.panCard', 'file.signature', 'file.selfie'],
    ['declarationAccepted', 'consentAccepted', 'privacyAccepted',
      'signatureName', 'declarationDate', 'initialDeposit'],
  ];

  get identityHint(): string {
    return KycFormComponent.ID_PATTERNS[this.kyc.identityDocumentType]?.hint
      ?? 'Select a document type first';
  }

  get employerRelevant(): boolean {
    return this.kyc.occupation === 'Salaried'
      || ['Full-time', 'Part-time', 'Contract', 'Self-employed']
        .includes(this.kyc.employmentType);
  }

  get errors(): Record<string, string> {
    const k = this.kyc;
    const e: Record<string, string> = {};
    const name = (key: string, value: string, label: string, required: boolean) => {
      if (!value.trim()) { if (required) e[key] = `${label} is required.`; }
      else if (!KycFormComponent.NAME.test(value.trim())) {
        e[key] = `${label} may contain letters, spaces, dots, hyphens and apostrophes only.`;
      }
    };
    name('firstName', k.firstName, 'First name', true);
    name('middleName', k.middleName, 'Middle name', false);
    name('lastName', k.lastName, 'Last name', true);
    name('fatherOrSpouseName', k.fatherOrSpouseName, 'Father / spouse name', false);
    name('motherName', k.motherName, 'Mother name', false);
    name('signatureName', k.signatureName, 'Typed signature', false);

    if (!k.dateOfBirth) e['dateOfBirth'] = 'Date of birth is required.';
    else if (k.dateOfBirth > this.today) e['dateOfBirth'] = 'Date of birth cannot be in the future.';
    else if (k.dateOfBirth > this.maxDob) e['dateOfBirth'] = 'You must be 18 or older to open an account.';
    if (!k.gender) e['gender'] = 'Please select your gender.';
    if (!k.nationality) e['nationality'] = 'Nationality is required.';
    if (!k.residentialStatus) e['residentialStatus'] = 'Residential status is required.';

    if (!KycFormComponent.MOBILE.test(k.mobile.trim())) {
      e['mobile'] = 'Enter a 10-digit mobile number starting with 6, 7, 8 or 9.';
    }
    if (k.alternateMobile.trim()) {
      if (!KycFormComponent.MOBILE.test(k.alternateMobile.trim())) {
        e['alternateMobile'] = 'Enter a valid 10-digit mobile number.';
      } else if (k.alternateMobile.trim() === k.mobile.trim()) {
        e['alternateMobile'] = 'Alternate mobile must differ from your mobile number.';
      }
    }
    if (k.email.trim() && !KycFormComponent.EMAIL.test(k.email.trim())) {
      e['email'] = 'Enter a valid email address.';
    }
    if (!KycFormComponent.OTP.test(k.mobileOtp.trim())) {
      e['mobileOtp'] = 'Enter the 6-digit OTP sent to your mobile (use “Send OTP” above).';
    }
    if (k.emailOtp.trim() && !KycFormComponent.OTP.test(k.emailOtp.trim())) {
      e['emailOtp'] = 'Email OTP must be the 6-digit code sent to your email.';
    }

    if (!k.form60 && !k.panNumber.trim()) {
      e['panNumber'] = 'PAN number is required, or tick the Form 60 declaration.';
    } else if (k.panNumber.trim() && !KycFormComponent.PAN.test(k.panNumber.trim())) {
      e['panNumber'] = 'PAN must look like ABCDE1234F (5 letters, 4 digits, 1 letter).';
    }
    if (!k.identityDocumentType) {
      e['identityDocumentType'] = 'Select an identity document type.';
    }
    const idRule = KycFormComponent.ID_PATTERNS[k.identityDocumentType];
    if (!k.identityDocumentNumber.trim()) {
      e['identityDocumentNumber'] = 'Identity document number is required.';
    } else if (idRule && !idRule.pattern.test(k.identityDocumentNumber.trim())) {
      e['identityDocumentNumber'] = `Invalid ${k.identityDocumentType} number — ${idRule.hint}.`;
    }
    if (k.documentIssueDate && k.documentIssueDate > this.today) {
      e['documentIssueDate'] = 'Issue date cannot be in the future.';
    }
    if (k.documentExpiryDate && k.documentExpiryDate <= this.today) {
      e['documentExpiryDate'] = 'This document has expired; use a valid document.';
    }
    if (k.documentIssueDate && k.documentExpiryDate
        && k.documentExpiryDate <= k.documentIssueDate) {
      e['documentExpiryDate'] = 'Expiry date must be after the issue date.';
    }

    const address = (prefix: string, a: KycAddress) => {
      if (!a.houseFlatNumber.trim()) e[prefix + 'houseFlatNumber'] = 'House / flat number is required.';
      if (!a.city.trim()) e[prefix + 'city'] = 'City is required.';
      if (!a.state) e[prefix + 'state'] = 'State / UT is required.';
      if (!a.country) e[prefix + 'country'] = 'Country is required.';
      if (!KycFormComponent.PIN.test(a.pinCode.trim())) {
        e[prefix + 'pinCode'] = 'PIN code must be 6 digits and not start with 0.';
      }
    };
    address('', k);
    if (!k.permanentSameAsCurrent) address('perm.', this.perm);

    if (this.employerRelevant && !k.employerName.trim()) {
      e['employerName'] = 'Employer name is required for salaried applicants.';
    }
    if (k.politicallyExposed === null) {
      e['politicallyExposed'] = 'Please answer the politically exposed person question.';
    }
    if (!this.files.signature && !k.signatureName.trim()) {
      e['signatureName'] = 'Type your full name as signature, or upload a signature image in section 6.';
    }
    if (!k.declarationAccepted) e['declarationAccepted'] = 'Please accept the declaration.';
    if (!k.consentAccepted) e['consentAccepted'] = 'Please give your consent to verification.';
    if (!k.privacyAccepted) e['privacyAccepted'] = 'Please accept the privacy notice.';
    if (k.declarationDate && k.declarationDate > this.today) {
      e['declarationDate'] = 'Declaration date cannot be in the future.';
    }
    if (k.initialDeposit === null || !(k.initialDeposit > 0)) {
      e['initialDeposit'] = 'Initial deposit must be more than ₹0.';
    } else if (k.initialDeposit > 10000000) {
      e['initialDeposit'] = 'Initial deposit cannot exceed ₹1,00,00,000 in this simulator.';
    }

    // Only the identity-proof file is required; photograph/PAN card/address
    // proof/signature/selfie are optional uploads. Plus type/size errors.
    const requiredFiles: [FileKey, string][] = [['identityProof', 'Identity proof']];
    for (const [key, label] of requiredFiles) {
      if (!this.files[key] && !this.fileErrors[key]) {
        e['file.' + key] = `${label} upload is required.`;
      }
    }
    for (const [key, message] of Object.entries(this.fileErrors)) {
      if (message) e['file.' + key] = message;
    }
    return e;
  }

  get isValid(): boolean { return Object.keys(this.errors).length === 0; }

  activeSection = 0;

  goToSection(index: number, event: Event): void {
    event.preventDefault();
    this.activeSection = index;
    document.getElementById('kyc-section-' + (index + 1))
      ?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  sectionComplete(index: number): boolean {
    const e = this.errors;
    return KycFormComponent.SECTION_KEYS[index].every(key => !e[key]);
  }
  get completedSections(): number {
    return this.sectionNames.filter((_, i) => this.sectionComplete(i)).length;
  }
  get progressPercent(): number {
    return Math.round((this.completedSections / 7) * 100);
  }
  get incompleteSections(): string {
    return this.sectionNames
      .filter((_, i) => !this.sectionComplete(i))
      .map(name => `${this.sectionNames.indexOf(name) + 1}. ${name}`)
      .join(', ');
  }

  touch(key: string): void { this.touched.add(key); }
  showError(key: string): boolean {
    return (this.submitAttempted || this.touched.has(key)) && !!this.errors[key];
  }
  errorText(key: string): string { return this.errors[key] ?? ''; }
  upper(value: string): string { return (value ?? '').toUpperCase().replace(/\s+/g, ''); }

  // ---- OTP ---------------------------------------------------------------

  async sendOtp(channel: 'mobile' | 'email'): Promise<void> {
    const destination = channel === 'mobile' ? this.kyc.mobile.trim() : this.kyc.email.trim();
    this.touch(channel);
    const valid = channel === 'mobile'
      ? KycFormComponent.MOBILE.test(destination)
      : KycFormComponent.EMAIL.test(destination);
    if (!valid) {
      this.otpErrors[channel] = channel === 'mobile'
        ? 'Enter a valid 10-digit mobile number before requesting an OTP.'
        : 'Enter a valid email address before requesting an OTP.';
      return;
    }
    this.otpErrors[channel] = '';
    if (channel === 'mobile') this.mobileOtpBusy = true; else this.emailOtpBusy = true;
    try {
      const result = await this.bank.requestKycOtp(channel, destination);
      if (channel === 'mobile') {
        this.mobileDemoCode = result.demoCode;
        this.mobileOtpExpiry = result.expiresInSeconds;
      } else {
        this.emailDemoCode = result.demoCode;
        this.emailOtpExpiry = result.expiresInSeconds;
      }
    } catch (err) {
      this.otpErrors[channel] = (err as Error).message;
    } finally {
      if (channel === 'mobile') this.mobileOtpBusy = false; else this.emailOtpBusy = false;
    }
  }

  // ---- files & selfie -----------------------------------------------------

  get docChecklist(): { key: FileKey; label: string; required: boolean; file: File | null }[] {
    return [
      { key: 'photograph', label: 'Photograph (section 1)', required: false, file: this.files.photograph },
      { key: 'panCard', label: 'PAN card', required: false, file: this.files.panCard },
      { key: 'identityProof', label: 'Identity proof (section 3)', required: true, file: this.files.identityProof },
      { key: 'addressProof', label: 'Address proof (section 4)', required: false, file: this.files.addressProof },
      { key: 'signature', label: 'Signature', required: false, file: this.files.signature },
      { key: 'selfie', label: 'Live selfie', required: false, file: this.files.selfie },
    ];
  }

  fileSize(file: File): string {
    return file.size < 1024 * 1024
      ? `${Math.max(1, Math.round(file.size / 1024))} KB`
      : `${(file.size / (1024 * 1024)).toFixed(1)} MB`;
  }

  onFile(key: FileKey, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    this.touch('file.' + key);
    if (!file) return;
    const imageOnly = key === 'photograph' || key === 'signature' || key === 'selfie';
    const allowed = imageOnly ? IMAGE_EXTS : DOC_EXTS;
    const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!allowed.includes(ext)) {
      this.fileErrors[key] = `“${file.name}” is not allowed — upload ${imageOnly ? 'JPG or PNG' : 'PDF, JPG or PNG'} only.`;
      input.value = '';
      return;
    }
    if (file.size > MAX_FILE_BYTES) {
      this.fileErrors[key] = `“${file.name}” is ${this.fileSize(file)} — maximum size is 5 MB.`;
      input.value = '';
      return;
    }
    if (file.size === 0) {
      this.fileErrors[key] = `“${file.name}” is empty — choose a valid file.`;
      input.value = '';
      return;
    }
    delete this.fileErrors[key];
    this.setFile(key, file);
  }

  private setFile(key: FileKey, file: File): void {
    this.files[key] = file;
    if (this.previews[key]) URL.revokeObjectURL(this.previews[key]!);
    this.previews[key] = file.type.startsWith('image/')
      ? URL.createObjectURL(file) : undefined;
  }

  clearFile(key: FileKey): void {
    this.files[key] = null;
    delete this.fileErrors[key];
    if (this.previews[key]) URL.revokeObjectURL(this.previews[key]!);
    delete this.previews[key];
    this.touch('file.' + key);
  }

  async startCamera(): Promise<void> {
    this.cameraError = '';
    if (!navigator.mediaDevices?.getUserMedia) {
      this.cameraError = 'Camera is not available in this browser — upload a selfie instead.';
      return;
    }
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'user' }, audio: false,
      });
      this.cameraOn = true;
      // The <video> element renders after cameraOn flips; attach next frame.
      requestAnimationFrame(() => {
        if (this.selfieVideo && this.stream) {
          this.selfieVideo.nativeElement.srcObject = this.stream;
        }
      });
    } catch {
      this.cameraError = 'Could not access the camera (permission denied or no camera) — upload a selfie instead.';
    }
  }

  captureSelfie(): void {
    const video = this.selfieVideo?.nativeElement;
    if (!video || !video.videoWidth) {
      this.cameraError = 'Camera is still starting — wait a moment and capture again.';
      return;
    }
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    canvas.getContext('2d')?.drawImage(video, 0, 0);
    canvas.toBlob(blob => {
      if (!blob) {
        this.cameraError = 'Selfie capture failed — try again or upload a selfie.';
        return;
      }
      delete this.fileErrors.selfie;
      this.setFile('selfie', new File([blob], 'selfie.jpg', { type: 'image/jpeg' }));
      this.touch('file.selfie');
      this.stopCamera();
    }, 'image/jpeg', 0.9);
  }

  stopCamera(): void {
    this.stream?.getTracks().forEach(track => track.stop());
    this.stream = null;
    this.cameraOn = false;
  }

  // ---- submit --------------------------------------------------------------

  private application(): KycApplication {
    const k = this.kyc;
    const t = (v: string) => v.trim();
    const current: KycAddress = {
      houseFlatNumber: t(k.houseFlatNumber), buildingStreet: t(k.buildingStreet),
      locality: t(k.locality), landmark: t(k.landmark), city: t(k.city),
      district: t(k.district), state: k.state, country: k.country,
      pinCode: t(k.pinCode),
    };
    const permanent: KycAddress = k.permanentSameAsCurrent ? { ...current } : {
      houseFlatNumber: t(this.perm.houseFlatNumber),
      buildingStreet: t(this.perm.buildingStreet), locality: t(this.perm.locality),
      landmark: t(this.perm.landmark), city: t(this.perm.city),
      district: t(this.perm.district), state: this.perm.state,
      country: this.perm.country, pinCode: t(this.perm.pinCode),
    };
    const app: KycApplication = {
      firstName: t(k.firstName), middleName: t(k.middleName), lastName: t(k.lastName),
      dateOfBirth: k.dateOfBirth, gender: k.gender,
      fatherOrSpouseName: t(k.fatherOrSpouseName), motherName: t(k.motherName),
      maritalStatus: k.maritalStatus, nationality: k.nationality,
      residentialStatus: k.residentialStatus,
      mobile: t(k.mobile), alternateMobile: t(k.alternateMobile), email: t(k.email),
      mobileOtp: t(k.mobileOtp), emailOtp: t(k.emailOtp),
      panNumber: t(k.panNumber), form60: k.form60,
      identityDocumentType: k.identityDocumentType,
      identityDocumentNumber: t(k.identityDocumentNumber),
      documentIssueDate: k.documentIssueDate, documentExpiryDate: k.documentExpiryDate,
      houseFlatNumber: current.houseFlatNumber, buildingStreet: current.buildingStreet,
      locality: current.locality, landmark: current.landmark, city: current.city,
      district: current.district, state: current.state, country: current.country,
      pinCode: current.pinCode,
      permanentSameAsCurrent: k.permanentSameAsCurrent, permanentAddress: permanent,
      occupation: k.occupation, employmentType: k.employmentType,
      employerName: this.employerRelevant ? t(k.employerName) : '',
      designation: this.employerRelevant ? t(k.designation) : '',
      annualIncomeRange: k.annualIncomeRange, sourceOfIncome: k.sourceOfIncome,
      taxResidency: k.taxResidency, politicallyExposed: k.politicallyExposed === true,
      declarationAccepted: k.declarationAccepted, consentAccepted: k.consentAccepted,
      privacyAccepted: k.privacyAccepted, signatureName: t(k.signatureName),
      declarationPlace: t(k.declarationPlace), declarationDate: k.declarationDate,
      initialDeposit: k.initialDeposit ?? 0,
    };
    // Omit blank optional fields so the server sees them as absent, not "".
    const record = app as unknown as Record<string, unknown>;
    for (const key of Object.keys(record)) {
      if (record[key] === '') delete record[key];
    }
    return app;
  }

  async submit(): Promise<void> {
    this.submitAttempted = true;
    this.submitError = '';
    if (!this.isValid || this.bank.busy) {
      document.querySelector('.kyc-form .field-error')
        ?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return;
    }
    const form = new FormData();
    form.append('application', JSON.stringify(this.application()));
    for (const key of Object.keys(this.files) as FileKey[]) {
      const file = this.files[key];
      if (file) form.append(key, file, file.name);
    }
    this.bank.busy = true;
    this.bank.notice = '';
    try {
      const result = await this.bank.submitKyc(form);
      this.stopCamera();
      await this.bank.load();
      this.bank.page = 'KYC Verification';
      this.bank.notice = result?.message
        || 'KYC request submitted. An employee or admin must approve it before banking is enabled.';
    } catch (err) {
      // Server validation message, shown next to the submit button and on top.
      this.submitError = (err as Error).message;
      this.bank.notice = this.submitError;
    } finally {
      this.bank.busy = false;
    }
  }

  ngOnDestroy(): void {
    this.stopCamera();
    for (const url of Object.values(this.previews)) {
      if (url) URL.revokeObjectURL(url);
    }
  }
}

function isoDate(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
