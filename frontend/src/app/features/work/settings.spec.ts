import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../core/auth.service';
import { SettingsComponent } from './settings.component';

describe('settings page', () => {
  it('renders saved province and sector filters and settles (no endless change detection)', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasPermission: () => true, user: () => null } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(SettingsComponent);
    fixture.detectChanges();
    http.expectOne((r) => r.url.includes('notification')).flush({
      inAppEnabled: true, emailEnabled: true, emailFrequency: 'DAILY_DIGEST', urgentAlerts: true,
      minMatchScore: 60, closingReminderDays: 3, provinces: 'GAUTENG,LIMPOPO', sectors: 'MINING',
    });
    http.expectOne((r) => r.url.includes('match')).flush({
      weightServices: 30, weightIndustry: 15, weightCapability: 20, weightGeography: 15, weightRegistrations: 10, weightOther: 10,
      strongThreshold: 75, possibleThreshold: 50,
    });

    // Before the fix this never resolved: each pass produced a "new" selection and scheduled another.
    await Promise.race([
      fixture.whenStable(),
      new Promise((_, reject) => setTimeout(() => reject(new Error('change detection did not settle')), 2000)),
    ]);
    const c = fixture.componentInstance as unknown as { provinceSel: string[]; sectorSel: string[] };
    expect(c.provinceSel).toEqual(['GAUTENG', 'LIMPOPO']);
    expect(c.sectorSel).toEqual(['MINING']);
    expect(fixture.nativeElement.textContent).toContain('Gauteng');
  });
});
