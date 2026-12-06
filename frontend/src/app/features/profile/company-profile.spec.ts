import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { CompanyProfile, WebsiteSuggestions } from '../../core/models';
import { CompanyProfileComponent } from './company-profile.component';

type Internals = {
  form: CompanyProfileComponent['form'];
  services: () => string[];
  review: () => { field: string; value: string; selected: boolean; current: string | null }[];
  readWebsite(): void;
  toggle(row: unknown, selected: boolean): void;
  applySuggestions(): void;
};

const profile = (over: Partial<CompanyProfile> = {}): CompanyProfile => ({
  legalName: 'Kloofnek Works (Pty) Ltd', tradingName: null, vatNumber: null, website: 'kloofnek.test', city: 'Pretoria',
  industries: [], services: ['Road maintenance'], products: [], commodities: [], operatingRegions: [],
  certifications: [], registrations: [], capabilities: [], references: [], ...over,
} as unknown as CompanyProfile);

const suggestion = (field: string, value: string, source: 'WEBSITE' | 'AI' = 'WEBSITE') =>
  ({ field, value, evidence: `${field}: ${value}`, sourceUrl: 'https://kloofnek.test/', source });

describe('company profile: fill from website', () => {
  let http: HttpTestingController;

  async function setup() {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasPermission: () => true, user: () => null } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(CompanyProfileComponent);
    http.expectOne('/api/v1/companies/profile').flush(profile());
    await fixture.whenStable();
    return fixture.componentInstance as unknown as Internals;
  }

  it('pre-selects only what is missing, and applies the ticked values to the form without saving', async () => {
    const c = await setup();
    c.readWebsite();
    const req = http.expectOne('/api/v1/companies/profile/website-suggestions');
    expect(req.request.body).toEqual({ website: 'kloofnek.test' });
    req.flush({
      website: 'https://kloofnek.test/', pagesRead: ['https://kloofnek.test/'], aiUsed: true, notes: [],
      suggestions: [
        suggestion('vatNumber', '4123456789'),
        suggestion('legalName', 'Kloofnek Works (Pty) Ltd'),
        suggestion('city', 'Kloofnek'),
        suggestion('services', 'Road maintenance', 'AI'),
        suggestion('services', 'Software development', 'AI'),
        suggestion('certifications', 'ISO 9001'),
        suggestion('somethingUnknown', 'x'),
      ],
    } satisfies WebsiteSuggestions);

    const rows = c.review();
    const row = (field: string, value?: string) => rows.find((r) => r.field === field && (!value || r.value === value))!;
    expect(rows.map((r) => r.field)).not.toContain('somethingUnknown');
    expect(row('vatNumber').selected).toBe(true);                       // empty field
    expect(row('legalName')).toMatchObject({ selected: false, current: 'Already set' });
    expect(row('city')).toMatchObject({ selected: false, current: 'Pretoria' }); // never overwritten unless ticked
    expect(row('services', 'Road maintenance').selected).toBe(false);   // already listed
    expect(row('services', 'Software development').selected).toBe(true);

    c.toggle(row('certifications'), false);
    c.applySuggestions();

    expect(c.form.controls.vatNumber.value).toBe('4123456789');
    expect(c.form.controls.city.value).toBe('Pretoria');
    expect(c.services()).toEqual(['Road maintenance', 'Software development']);
    expect(c.form.controls.certifications.length).toBe(0);
    expect(c.form.dirty).toBe(true);
    http.expectNone((r) => r.method === 'PUT');
  });

  it('shows the server explanation when the website cannot be read', async () => {
    const c = await setup();
    c.readWebsite();
    http.expectOne('/api/v1/companies/profile/website-suggestions').flush(
      { detail: "The website's robots.txt asks automated readers not to read it, so it was not read." },
      { status: 422, statusText: 'Unprocessable Content' });
    expect((c as unknown as { websiteError: () => string }).websiteError()).toContain('robots.txt');
    expect(c.review()).toEqual([]);
  });
});
