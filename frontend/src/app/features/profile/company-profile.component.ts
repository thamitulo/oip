import { Component, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { ActivatedRoute } from '@angular/router';
import { ApiService, errorMessage } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { LabelPipe } from '../../core/format';
import { CompanyProfile, PROVINCES, WebsiteSuggestion, WebsiteSuggestions } from '../../core/models';
import { ChipListInputComponent } from '../../shared/chip-list-input.component';
import { CompanyDocumentsComponent } from './company-documents.component';
import { DirectorsComponent } from './directors.component';

@Component({
  selector: 'app-company-profile',
  imports: [ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule,
    MatCheckboxModule, MatProgressBarModule, MatSnackBarModule, ChipListInputComponent, LabelPipe, CompanyDocumentsComponent, DirectorsComponent],
  templateUrl: './company-profile.component.html',
  styles: `
    .fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 0 16px; }
    .sub { border: 1px solid var(--oip-border); border-radius: 8px; padding: 12px 12px 0; margin-bottom: 10px; }
    .website-row { display: flex; gap: 12px; align-items: flex-start; flex-wrap: wrap; }
    .website-field { flex: 1 1 320px; }
    .website-row button { margin-top: 10px; }
    .suggestions { border: 1px solid var(--oip-border); border-radius: 8px; padding: 12px; margin-top: 8px; }
    .suggestion-list { list-style: none; padding: 0; margin: 0; display: grid; gap: 6px; }
    .s-field { font-weight: 500; margin-right: 8px; }
    .s-evidence { margin: 0 0 4px 40px; overflow-wrap: anywhere; }
    .s-current { color: var(--oip-warn, #b45309); }
    .chip-ai { margin-left: 8px; font-size: 11px; padding: 1px 6px; border-radius: 8px; border: 1px solid currentColor; }
    .row-actions { display: flex; gap: 8px; justify-content: flex-end; margin-top: 8px; }
    .actions { position: sticky; bottom: 0; background: var(--oip-bg); padding: 12px 0; display: flex; gap: 8px; justify-content: flex-end; }
  `,
})
export class CompanyProfileComponent {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly snack = inject(MatSnackBar);
  protected readonly canEdit = inject(AuthService).hasPermission('COMPANY_PROFILE_EDIT');
  protected readonly welcome = inject(ActivatedRoute).snapshot.queryParamMap.has('welcome');
  protected readonly provinces = PROVINCES;
  protected readonly regionOptions = [{ code: 'NATIONAL', label: 'National (all provinces)' }, ...PROVINCES];
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  // Suggestions read from the company's website, reviewed before they are put in the form.
  protected readonly reading = signal(false);
  protected readonly websiteError = signal<string | null>(null);
  protected readonly website = signal<WebsiteSuggestions | null>(null);
  protected readonly review = signal<ReviewRow[]>([]);
  protected readonly fieldLabels = FIELD_LABELS;

  // Simple lists edited as chips
  protected readonly industries = signal<string[]>([]);
  protected readonly services = signal<string[]>([]);
  protected readonly products = signal<string[]>([]);
  protected readonly commodities = signal<string[]>([]);

  protected readonly form = this.fb.group({
    legalName: ['', [Validators.required, Validators.maxLength(300)]],
    tradingName: [''],
    registrationNumber: ['', Validators.pattern(/^((CK ?)?\d{4}\/\d{6}\/\d{2})?$/)],
    vatNumber: ['', Validators.pattern(/^(4\d{9})?$/)],
    // Details asked for on tender forms (SBD 1, SBD 4, SBD 6.1, MBD); used to pre-fill them.
    csdSupplierNumber: ['', Validators.pattern(/^(MAAA\d{7})?$/)],
    incomeTaxNumber: ['', Validators.pattern(/^(\d{10})?$/)],
    uifReferenceNumber: ['', [Validators.maxLength(30), Validators.pattern(REFERENCE)]],
    compensationFundNumber: ['', [Validators.maxLength(30), Validators.pattern(REFERENCE)]],
    cidbCrsNumber: ['', [Validators.maxLength(30), Validators.pattern(REFERENCE)]],
    physicalAddress: ['', Validators.maxLength(500)], postalAddress: ['', Validators.maxLength(500)],
    bbbeeCertificateNumber: ['', Validators.maxLength(100)], bbbeeCertificateExpiry: [null as string | null],
    bbbeeVerificationAgency: ['', Validators.maxLength(200)],
    website: ['', Validators.pattern(/^(https?:\/\/.+)?$/)],
    description: [''], province: [null as string | null], city: [''],
    businessSize: [null as string | null], annualTurnoverBand: [''], bbbeeLevel: [null as string | null],
    blackOwnershipPercentage: [null as number | null, [Validators.min(0), Validators.max(100)]],
    enterpriseClassification: [null as string | null], cidbGrading: [''],
    miningSectorExperience: [''], governmentSectorExperience: [''],
    contactName: [''], contactEmail: ['', Validators.email], contactPhone: [''],
    operatingRegions: [[] as string[]],
    certifications: this.fb.array<FormGroup>([]),
    registrations: this.fb.array<FormGroup>([]),
    capabilities: this.fb.array<FormGroup>([]),
    references: this.fb.array<FormGroup>([]),
  });

  protected get certifications(): FormArray<FormGroup> { return this.form.controls.certifications; }
  protected get registrations(): FormArray<FormGroup> { return this.form.controls.registrations; }
  protected get capabilities(): FormArray<FormGroup> { return this.form.controls.capabilities; }
  protected get references(): FormArray<FormGroup> { return this.form.controls.references; }

  constructor() {
    this.api.profile().subscribe({
      next: (p) => { this.load(p); this.loading.set(false); },
      error: (e) => { this.error.set(errorMessage(e)); this.loading.set(false); },
    });
  }

  protected addCertification(v: Partial<CompanyProfile['certifications'][number]> = {}): void {
    this.certifications.push(this.fb.group({
      name: [v.name ?? '', Validators.required], issuingBody: [v.issuingBody ?? ''], certificateNumber: [v.certificateNumber ?? ''],
      validUntil: [v.validUntil ?? null], verificationStatus: [v.verificationStatus ?? 'SELF_DECLARED'],
    }));
  }
  protected addRegistration(v: Partial<CompanyProfile['registrations'][number]> = {}): void {
    this.registrations.push(this.fb.group({
      registrationType: [v.registrationType ?? 'CSD', Validators.required], registrationBody: [v.registrationBody ?? '', Validators.required],
      registrationNumber: [v.registrationNumber ?? ''], validUntil: [v.validUntil ?? null], verificationStatus: [v.verificationStatus ?? 'SELF_DECLARED'],
    }));
  }
  protected addCapability(v: Partial<CompanyProfile['capabilities'][number]> = {}): void {
    this.capabilities.push(this.fb.group({
      name: [v.name ?? '', Validators.required], description: [v.description ?? ''],
      yearsExperience: [v.yearsExperience ?? null, [Validators.min(0), Validators.max(100)]],
    }));
  }
  protected addReference(v: Partial<CompanyProfile['references'][number]> = {}): void {
    this.references.push(this.fb.group({
      clientName: [v.clientName ?? '', Validators.required], projectTitle: [v.projectTitle ?? '', Validators.required],
      description: [v.description ?? ''], sector: [v.sector ?? null], contractValue: [v.contractValue ?? null, Validators.min(0)],
      yearCompleted: [v.yearCompleted ?? null, [Validators.min(1950), Validators.max(2100)]],
    }));
  }

  /** CIDB's public Register of Contractors, searched for the CRS number (the user reads the grading there). */
  protected cidbRegisterUrl(): string {
    const crs = (this.form.controls.cidbCrsNumber.value ?? '').trim();
    return `https://portal.cidb.org.za/RegisterOfContractors/?query=${encodeURIComponent(crs)}`;
  }

  protected readWebsite(): void {
    const address = (this.form.controls.website.value ?? '').trim();
    if (!address) {
      this.websiteError.set('Enter your website address first, e.g. www.example.co.za');
      return;
    }
    this.reading.set(true);
    this.websiteError.set(null);
    this.website.set(null);
    this.api.websiteSuggestions(address).subscribe({
      next: (w) => {
        this.website.set(w);
        this.review.set(w.suggestions.filter((x) => x.field in FIELD_LABELS).map((x) => this.reviewRow(x)));
        this.reading.set(false);
      },
      error: (e) => { this.websiteError.set(errorMessage(e)); this.reading.set(false); },
    });
  }

  /** Pre-selects a value when the field is empty or the list lacks it; shows what it would replace. */
  private reviewRow(x: WebsiteSuggestion): ReviewRow {
    const list = this.currentList(x.field);
    if (list) {
      const present = list.some((v) => v.toLowerCase() === x.value.toLowerCase());
      return { ...x, selected: !present, current: present ? 'Already listed' : null };
    }
    const current = (this.form.get(x.field)?.value ?? '') as string;
    const same = String(current).trim().toLowerCase() === x.value.trim().toLowerCase();
    return { ...x, selected: !current, current: current && !same ? String(current) : same ? 'Already set' : null };
  }

  private currentList(field: string): string[] | null {
    switch (field) {
      case 'industries': return this.industries();
      case 'services': return this.services();
      case 'products': return this.products();
      case 'operatingRegions': return this.form.controls.operatingRegions.value ?? [];
      case 'certifications': return this.certifications.getRawValue().map((c) => String(c['name'] ?? ''));
      default: return null;
    }
  }

  protected toggle(row: ReviewRow, selected: boolean): void {
    this.review.update((rows) => rows.map((r) => (r === row ? { ...r, selected } : r)));
  }

  protected selectedCount(): number {
    return this.review().filter((r) => r.selected).length;
  }

  /** Puts the selected values in the form. They are saved only when the user saves the profile. */
  protected applySuggestions(): void {
    const rows = this.review().filter((r) => r.selected);
    for (const r of rows) {
      switch (r.field) {
        case 'industries': this.industries.update((l) => addUnique(l, r.value)); break;
        case 'services': this.services.update((l) => addUnique(l, r.value)); break;
        case 'products': this.products.update((l) => addUnique(l, r.value)); break;
        case 'operatingRegions':
          this.form.controls.operatingRegions.setValue(addUnique(this.form.controls.operatingRegions.value ?? [], r.value));
          break;
        case 'certifications':
          if (!this.currentList('certifications')!.some((n) => n.toLowerCase() === r.value.toLowerCase())) this.addCertification({ name: r.value });
          break;
        default: this.form.get(r.field)?.setValue(r.value);
      }
    }
    this.form.markAsDirty();
    this.form.markAllAsTouched();
    this.dismissSuggestions();
    this.snack.open(`${rows.length} value${rows.length === 1 ? '' : 's'} added from your website. Check them, then save.`, 'OK', { duration: 6000 });
  }

  protected dismissSuggestions(): void {
    this.website.set(null);
    this.review.set([]);
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Please correct the highlighted fields.');
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    const v = this.form.getRawValue();
    const body = {
      ...emptyToNull(v),
      industries: this.industries(), services: this.services(), products: this.products(), commodities: this.commodities(),
      operatingRegions: v.operatingRegions ?? [],
      certifications: v.certifications.map(emptyToNull), registrations: v.registrations.map(emptyToNull),
      capabilities: v.capabilities.map(emptyToNull), references: v.references.map(emptyToNull),
    } as unknown as CompanyProfile;
    this.api.saveProfile(body).subscribe({
      next: (p) => {
        this.load(p);
        this.saving.set(false);
        this.snack.open('Company profile saved', 'OK', { duration: 3000 });
      },
      error: (e) => { this.error.set(errorMessage(e)); this.saving.set(false); },
    });
  }

  private load(p: CompanyProfile): void {
    this.form.patchValue({ ...p, operatingRegions: p.operatingRegions } as never);
    this.industries.set(p.industries); this.services.set(p.services); this.products.set(p.products); this.commodities.set(p.commodities);
    for (const arr of [this.certifications, this.registrations, this.capabilities, this.references]) arr.clear();
    p.certifications.forEach((c) => this.addCertification(c));
    p.registrations.forEach((r) => this.addRegistration(r));
    p.capabilities.forEach((c) => this.addCapability(c));
    p.references.forEach((r) => this.addReference(r));
    if (!this.canEdit) this.form.disable();
    this.form.markAsPristine();
  }
}

type ReviewRow = WebsiteSuggestion & { selected: boolean; current: string | null };

/** Profile fields a website suggestion can fill, with the label shown in the review list. */
const FIELD_LABELS: Record<string, string> = {
  legalName: 'Legal name', tradingName: 'Trading name', registrationNumber: 'Registration number', vatNumber: 'VAT number',
  description: 'Description', province: 'Province', city: 'City', physicalAddress: 'Physical address',
  postalAddress: 'Postal address', contactName: 'Contact name', contactEmail: 'Contact e-mail', contactPhone: 'Contact phone',
  csdSupplierNumber: 'CSD supplier number', bbbeeLevel: 'B-BBEE level', cidbGrading: 'CIDB grading',
  industries: 'Industry', services: 'Service', products: 'Product', operatingRegions: 'Operating region',
  certifications: 'Certification',
};

function addUnique(list: string[], value: string): string[] {
  return list.some((v) => v.toLowerCase() === value.toLowerCase()) ? list : [...list, value];
}

/** UIF, Compensation Fund and CRS numbers: letters, digits, spaces, '/' and '-'. */
const REFERENCE = /^[A-Za-z0-9/ -]*$/;

function emptyToNull<T extends object>(o: T): T {
  return Object.fromEntries(Object.entries(o).map(([k, v]) => [k, v === '' ? null : v])) as T;
}
